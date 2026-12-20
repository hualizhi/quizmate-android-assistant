package com.dsh.quizmate;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

/**
 * 与 OpenAI 兼容接口通信。
 *
 * v1.9 的核心改动：默认走 SSE 流式。只要服务端吐出一个 token，就立刻回调进度，
 * 悬浮窗会显示「已推理 N 字 / 已用 M 秒」，不会再出现界面长时间停在「模型思考中…」。
 * 若服务端不支持流式（忽略 stream 字段或直接 400），自动降级为非流式重试一次。
 */
public final class LlmClient {

    private static final Charset UTF8 = Charset.forName("UTF-8");
    /** 单次请求的总时长硬上限，防止极端情况下拖死。 */
    private static final long MAX_TOTAL_MS = 10 * 60 * 1000L;

    public interface Progress {
        /**
         * @param sofar         已累计的正文
         * @param chars         正文字数
         * @param reasoningChars 已累计的推理字数（思考型模型）
         * @param elapsedMs     本次请求已耗时
         */
        void onProgress(String sofar, int chars, int reasoningChars, long elapsedMs);
    }

    /** 可跨线程取消。 */
    public static final class Canceller {
        private volatile boolean cancelled;
        private volatile HttpURLConnection conn;

        public void cancel() {
            cancelled = true;
            HttpURLConnection c = conn;
            if (c != null) {
                try { c.disconnect(); } catch (Throwable ignore) { }
            }
        }

        public boolean isCancelled() { return cancelled; }

        void bind(HttpURLConnection c) { this.conn = c; }

        void check() throws InterruptedException {
            if (cancelled) throw new InterruptedException("已取消");
        }
    }

    public static final class LlmException extends Exception {
        public final int httpCode;

        public LlmException(String msg, int httpCode) {
            super(msg);
            this.httpCode = httpCode;
        }
    }

    private LlmClient() { }

    // ------------------------------------------------------------------ chat

    public static String chat(LlmConfig cfg, List<LlmMessage> messages, Progress progress, Canceller cancel)
            throws Exception {
        if (cfg.apiKey.trim().isEmpty()) throw new LlmException("尚未填写 API Key", -1);
        if (cfg.model.trim().isEmpty()) throw new LlmException("尚未填写模型名", -1);
        if (cancel == null) cancel = new Canceller();

        try {
            return doChat(cfg, messages, progress, cancel);
        } catch (LlmException e) {
            // 400/404/422 常见于「这个网关不认 stream」或「模型名不对」，降级再试一次
            boolean streamIssue = cfg.stream && (e.httpCode == 400 || e.httpCode == 404
                    || e.httpCode == 422 || e.httpCode == 501);
            if (!streamIssue) throw e;
            cancel.check();
            if (progress != null) {
                progress.onProgress("", 0, 0, 0L);
            }
            return doChat(cfg.withStream(false), messages, progress, cancel);
        }
    }

    private static String doChat(LlmConfig cfg, List<LlmMessage> messages, Progress progress, Canceller cancel)
            throws Exception {
        HttpURLConnection conn = null;
        long start = System.currentTimeMillis();
        try {
            String body = buildBody(cfg, messages).toString();
            URL url = new URL(cfg.endpoint());
            conn = (HttpURLConnection) url.openConnection();
            cancel.bind(conn);
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(cfg.timeoutMs);
            conn.setDoOutput(true);
            conn.setDoInput(true);
            conn.setUseCaches(false);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("Authorization", "Bearer " + cfg.apiKey.trim());
            conn.setRequestProperty("Accept", cfg.stream ? "text/event-stream" : "application/json");
            conn.setRequestProperty("Cache-Control", "no-cache");

            OutputStream os = conn.getOutputStream();
            try {
                os.write(body.getBytes(UTF8));
                os.flush();
            } finally {
                try { os.close(); } catch (Throwable ignore) { }
            }

            cancel.check();
            int code = conn.getResponseCode();
            String contentType = conn.getContentType();
            InputStream in;
            if (code >= 200 && code < 300) {
                in = conn.getInputStream();
            } else {
                in = conn.getErrorStream();
            }

            if (code < 200 || code >= 300) {
                String err = readAll(in, 8192);
                conn.disconnect();
                throw new LlmException(httpMessage(code, err), code);
            }

            boolean sse = contentType != null && contentType.toLowerCase().contains("text/event-stream");
            String result;
            if (sse || cfg.stream) {
                result = readStream(in, progress, cancel, start);
                if (result == null) {
                    // 服务端当成普通 JSON 回了一个完整对象
                    result = parseFull(readAll(in, 1 << 20));
                }
            } else {
                String text = readAll(in, 1 << 20);
                if (progress != null) {
                    progress.onProgress("", 0, 0, System.currentTimeMillis() - start);
                }
                result = parseFull(text);
            }
            return result;
        } finally {
            if (conn != null) {
                try { conn.disconnect(); } catch (Throwable ignore) { }
            }
        }
    }

    private static JSONObject buildBody(LlmConfig cfg, List<LlmMessage> messages) throws Exception {
        JSONArray arr = new JSONArray();
        for (LlmMessage m : messages) {
            JSONObject o = new JSONObject();
            o.put("role", m.role);
            if (m.images.isEmpty()) {
                o.put("content", m.text);
            } else {
                JSONArray parts = new JSONArray();
                JSONObject t = new JSONObject();
                t.put("type", "text");
                t.put("text", m.text);
                parts.put(t);
                for (String b64 : m.images) {
                    JSONObject img = new JSONObject();
                    img.put("type", "image_url");
                    JSONObject u = new JSONObject();
                    u.put("url", "data:image/jpeg;base64," + b64);
                    img.put("image_url", u);
                    parts.put(img);
                }
                o.put("content", parts);
            }
            arr.put(o);
        }
        JSONObject body = new JSONObject();
        body.put("model", cfg.model);
        body.put("messages", arr);
        body.put("temperature", (double) cfg.temperature);
        body.put("stream", cfg.stream);
        if (cfg.maxTokens != null && cfg.maxTokens > 0) {
            body.put("max_tokens", cfg.maxTokens.intValue());
        }
        String re = cfg.reasoningEffort;
        if (re != null && !re.trim().isEmpty()) {
            body.put("reasoning_effort", re.trim());
        }
        return body;
    }

    /** 读 SSE；若一个 data 行都没解析出来返回 null（交给调用方按普通 JSON 再解一次）。 */
    private static String readStream(InputStream in, Progress progress, Canceller cancel, long start)
            throws Exception {
        BufferedReader br = new BufferedReader(new InputStreamReader(in, UTF8));
        StringBuilder acc = new StringBuilder();
        StringBuilder reasoning = new StringBuilder();
        boolean sawData = false;
        long lastReport = 0L;
        String line;
        while ((line = br.readLine()) != null) {
            cancel.check();
            long now = System.currentTimeMillis();
            if (now - start > MAX_TOTAL_MS) {
                throw new LlmException("请求超时（超过 10 分钟）", -1);
            }
            String s = line.trim();
            if (s.isEmpty() || s.startsWith(":")) continue;
            if (s.startsWith("event:")) continue;
            if (!s.startsWith("data:")) {
                // 有些网关直接回 NDJSON
                if (s.startsWith("{")) {
                    sawData = true;
                    applyChunk(s, acc, reasoning);
                }
                continue;
            }
            String payload = s.substring(5).trim();
            if (payload.isEmpty()) continue;
            if (payload.equals("[DONE]")) break;
            sawData = true;
            applyChunk(payload, acc, reasoning);
            if (progress != null && now - lastReport > 200) {
                lastReport = now;
                progress.onProgress(acc.toString(), acc.length(), reasoning.length(), now - start);
            }
        }
        if (progress != null) {
            progress.onProgress(acc.toString(), acc.length(), reasoning.length(),
                    System.currentTimeMillis() - start);
        }
        if (!sawData) return null;
        String body = acc.toString();
        if (body.trim().isEmpty()) body = reasoning.toString();
        if (body.trim().isEmpty()) {
            throw new LlmException("模型返回为空（可能 max_tokens 太小，全用在思考上了）", -1);
        }
        return body;
    }

    private static void applyChunk(String json, StringBuilder acc, StringBuilder reasoning) throws Exception {
        JSONObject o;
        try {
            o = new JSONObject(json);
        } catch (Exception e) {
            return;
        }
        JSONObject err = o.optJSONObject("error");
        if (err != null) {
            throw new LlmException("模型报错：" + err.optString("message", err.toString()), -1);
        }
        JSONArray choices = o.optJSONArray("choices");
        if (choices == null || choices.length() == 0) return;
        JSONObject c0 = choices.optJSONObject(0);
        if (c0 == null) return;
        JSONObject delta = c0.optJSONObject("delta");
        if (delta != null) {
            String rc = delta.optString("reasoning_content", "");
            if (rc != null && !rc.isEmpty()) reasoning.append(rc);
            Object content = delta.opt("content");
            if (content instanceof String) {
                acc.append((String) content);
            } else if (content instanceof JSONArray) {
                JSONArray pa = (JSONArray) content;
                for (int i = 0; i < pa.length(); i++) {
                    JSONObject p = pa.optJSONObject(i);
                    if (p != null && "text".equals(p.optString("type"))) {
                        acc.append(p.optString("text", ""));
                    }
                }
            }
        } else {
            JSONObject msg = c0.optJSONObject("message");
            if (msg != null) {
                String rc = msg.optString("reasoning_content", "");
                if (rc != null && !rc.isEmpty()) reasoning.append(rc);
                String content = msg.optString("content", "");
                if (content != null && !content.isEmpty()) acc.append(content);
            }
        }
    }

    /** 解析普通（非流式）响应体。 */
    public static String parseFull(String text) throws Exception {
        if (text == null || text.trim().isEmpty()) throw new LlmException("模型返回为空", -1);
        JSONObject o = new JSONObject(text);
        JSONObject err = o.optJSONObject("error");
        if (err != null) {
            throw new LlmException("模型报错：" + err.optString("message", err.toString()), -1);
        }
        JSONArray choices = o.optJSONArray("choices");
        if (choices == null) throw new LlmException("返回格式异常：缺少 choices", -1);
        if (choices.length() == 0) throw new LlmException("返回格式异常：choices 为空", -1);
        JSONObject c0 = choices.optJSONObject(0);
        if (c0 == null) throw new LlmException("返回格式异常：choices[0] 非法", -1);
        JSONObject msg = c0.optJSONObject("message");
        if (msg == null) throw new LlmException("返回格式异常：缺少 message", -1);
        Object content = msg.opt("content");
        String out = null;
        if (content instanceof String) {
            out = (String) content;
        } else if (content instanceof JSONArray) {
            StringBuilder sb = new StringBuilder();
            JSONArray pa = (JSONArray) content;
            for (int i = 0; i < pa.length(); i++) {
                JSONObject p = pa.optJSONObject(i);
                if (p != null && "text".equals(p.optString("type"))) sb.append(p.optString("text", ""));
            }
            out = sb.toString();
        } else if (content != null) {
            out = String.valueOf(content);
        }
        if (out == null || out.trim().isEmpty()) {
            String rc = msg.optString("reasoning_content", "");
            if (rc != null && !rc.trim().isEmpty()) out = rc;
        }
        if (out == null || out.trim().isEmpty()) {
            throw new LlmException("模型返回为空", -1);
        }
        return out;
    }

    // ------------------------------------------------------------- list model

    public static List<String> listModels(LlmConfig cfg, Canceller cancel) throws Exception {
        if (cfg.apiKey.trim().isEmpty()) throw new LlmException("尚未填写 API Key", -1);
        if (cancel == null) cancel = new Canceller();
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(cfg.modelsEndpoint()).openConnection();
            cancel.bind(conn);
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("Authorization", "Bearer " + cfg.apiKey.trim());
            conn.setRequestProperty("Accept", "application/json");
            int code = conn.getResponseCode();
            InputStream in = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
            String text = readAll(in, 1 << 20);
            if (code < 200 || code >= 300) throw new LlmException(httpMessage(code, text), code);
            JSONObject root = new JSONObject(text);
            JSONArray data = root.optJSONArray("data");
            if (data == null) throw new LlmException("返回格式异常：缺少 data 字段", -1);
            List<String> out = new ArrayList<>();
            for (int i = 0; i < data.length(); i++) {
                JSONObject it = data.optJSONObject(i);
                if (it == null) continue;
                String id = it.optString("id", "");
                if (id.isEmpty()) id = it.optString("name", "");
                if (!id.trim().isEmpty() && !out.contains(id)) out.add(id);
            }
            if (out.isEmpty()) throw new LlmException("该接口没有返回任何模型", -1);
            java.util.Collections.sort(out);
            return out;
        } finally {
            if (conn != null) {
                try { conn.disconnect(); } catch (Throwable ignore) { }
            }
        }
    }

    // ------------------------------------------------------------------ utils

    private static String readAll(InputStream in, int limit) throws IOException {
        if (in == null) return "";
        StringBuilder sb = new StringBuilder();
        BufferedReader br = new BufferedReader(new InputStreamReader(in, UTF8));
        try {
            char[] buf = new char[4096];
            int n;
            while ((n = br.read(buf)) > 0) {
                sb.append(buf, 0, n);
                if (sb.length() > limit) break;
            }
        } finally {
            try { br.close(); } catch (Throwable ignore) { }
        }
        return sb.toString();
    }

    private static String httpMessage(int code, String body) {
        String extra = body == null ? "" : body.trim();
        if (extra.length() > 400) extra = extra.substring(0, 400) + "…";
        String hint;
        switch (code) {
            case 400: hint = "请求被拒（参数/模型名可能不对）"; break;
            case 401: hint = "API Key 无效或已过期"; break;
            case 402: hint = "账户余额不足"; break;
            case 403: hint = "无权限访问该模型"; break;
            case 404: hint = "接口地址或模型不存在"; break;
            case 429: hint = "请求太频繁，被限流了"; break;
            case 500:
            case 502:
            case 503:
            case 504: hint = "服务端错误，等会儿再试"; break;
            default: hint = "请求失败";
        }
        return "HTTP " + code + " " + hint + (extra.isEmpty() ? "" : "：" + extra);
    }
}