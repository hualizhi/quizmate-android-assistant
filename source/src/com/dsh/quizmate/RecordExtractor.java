package com.dsh.quizmate;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 解析「作业记录归档」模式返回的 {"records":[...]}。
 * 只接受页面已有参考答案的记录；不生成、不改写答案。
 */
public final class RecordExtractor {

    private static final int MAX_RECORDS_PER_SCREEN = 30;

    private RecordExtractor() { }

    public static List<QuestionRecord> parse(String raw) {
        if (raw == null) throw new IllegalArgumentException("模型没有返回内容");
        String s = raw.trim();
        int fence = s.indexOf("```");
        if (fence >= 0) {
            int nl = s.indexOf('\n', fence);
            int end = s.indexOf("```", fence + 3);
            if (nl > 0 && end > nl) s = s.substring(nl + 1, end).trim();
            if (s.startsWith("json")) s = s.substring(4).trim();
        }

        JSONArray arr = null;
        try {
            if (s.startsWith("[")) {
                int e = s.lastIndexOf(']');
                if (e > 0) arr = new JSONArray(s.substring(0, e + 1));
            } else {
                int b = s.indexOf('{');
                int e = s.lastIndexOf('}');
                if (b >= 0 && e > b) {
                    JSONObject root = new JSONObject(s.substring(b, e + 1));
                    arr = root.optJSONArray("records");
                    if (arr == null) arr = root.optJSONArray("questions");
                    if (arr == null) arr = root.optJSONArray("data");
                }
            }
        } catch (Throwable t) {
            throw new IllegalArgumentException("模型返回的作业记录不是合法 JSON：" + shorten(raw));
        }
        if (arr == null) {
            // 模型有时会直接返回单条记录对象
            try {
                int b = s.indexOf('{');
                int e = s.lastIndexOf('}');
                if (b >= 0 && e > b) {
                    JSONObject one = new JSONObject(s.substring(b, e + 1));
                    if (one.has("question") && (one.has("answer") || one.has("answers"))) {
                        arr = new JSONArray();
                        arr.put(one);
                    }
                }
            } catch (Throwable ignore) { }
        }
        if (arr == null) throw new IllegalArgumentException("模型没有返回 records 数组：" + shorten(raw));

        List<QuestionRecord> out = new ArrayList<>();
        for (int i = 0; i < arr.length() && out.size() < MAX_RECORDS_PER_SCREEN; i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            QuestionRecord r = fromJson(o);
            if (r != null) out.add(r);
        }
        return out;
    }

    private static QuestionRecord fromJson(JSONObject o) {
        QuestionRecord r = new QuestionRecord();
        r.question = trim(o.optString("question", ""));
        if (r.question.isEmpty()) return null;

        r.type = normalizeType(trim(o.optString("question_type", "record")));
        r.answer = trim(o.optString("answer", ""));
        r.answerText = trim(o.optString("answer_text", ""));
        r.explanation = trim(o.optString("explanation", ""));
        r.confidence = o.optDouble("confidence", 0d);

        JSONArray ans = o.optJSONArray("answers");
        if (ans != null) {
            for (int i = 0; i < ans.length(); i++) {
                String v = trim(ans.optString(i, ""));
                if (!v.isEmpty()) r.answers.add(v);
            }
        }
        if (r.answer.isEmpty() && !r.answers.isEmpty()) r.answer = join(r.answers);
        if ("fill".equals(r.type) && r.answers.isEmpty() && r.answer.contains("||")) {
            for (String p : r.answer.split("\\|\\|")) {
                String v = trim(p);
                if (!v.isEmpty()) r.answers.add(v);
            }
        }
        // 必须有页面明确给出的答案；只有解析没有答案不收录，避免让模型自行“补答案”。
        if (r.answer.isEmpty() && r.answers.isEmpty()) return null;
        if (r.answer.isEmpty() && !r.answers.isEmpty()) r.answer = join(r.answers);
        if (r.answerText.isEmpty() && !"fill".equals(r.type) && !r.answers.isEmpty()) {
            r.answerText = "";
        }

        JSONArray opts = o.optJSONArray("options");
        if (opts != null) {
            for (int i = 0; i < opts.length(); i++) {
                String v = trim(opts.optString(i, ""));
                if (!v.isEmpty()) r.options.add(v);
            }
        }
        return r;
    }

    private static String normalizeType(String raw) {
        String t = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if (t.equals("single") || t.equals("multi") || t.equals("judge") || t.equals("fill")) return t;
        if (t.equals("record") || t.equals("unknown") || t.isEmpty()) return "record";
        if (t.contains("多选") || t.contains("多项")) return "multi";
        if (t.contains("判断") || t.contains("对错") || t.contains("是非")) return "judge";
        if (t.contains("填空") || t.contains("简答") || t.contains("问答")) return "fill";
        if (t.contains("单选") || t.contains("单项") || t.contains("选择")) return "single";
        return "record";
    }

    private static String join(List<String> parts) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) sb.append("||");
            sb.append(parts.get(i));
        }
        return sb.toString();
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    private static String shorten(String s) {
        if (s == null) return "";
        String t = s.replace('\n', ' ').trim();
        return t.length() > 140 ? t.substring(0, 140) + "…" : t;
    }
}
