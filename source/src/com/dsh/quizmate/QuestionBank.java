package com.dsh.quizmate;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 本地题库：题目、选项、参考答案、解析和解题过程保存在应用私有目录的 JSON 中。
 * 不联网、不上传；导出 Word 完全在本机完成。
 */
public final class QuestionBank {

    private static final String TAG = "QuizMateBank";
    private static final int MAX_RECORDS = 5000;
    private static final Object INSTANCE_LOCK = new Object();
    private static volatile QuestionBank instance;

    private final Context app;
    private final File dir;
    private final File file;
    private final File tmp;
    private final Object lock = new Object();
    private final List<QuestionRecord> records = new ArrayList<>();
    private boolean loaded = false;

    private QuestionBank(Context ctx) {
        app = ctx.getApplicationContext();
        dir = new File(app.getFilesDir(), "bank");
        file = new File(dir, "questions.json");
        tmp = new File(dir, "questions.json.tmp");
    }

    public static QuestionBank get(Context ctx) {
        QuestionBank b = instance;
        if (b == null) {
            synchronized (INSTANCE_LOCK) {
                b = instance;
                if (b == null) {
                    b = new QuestionBank(ctx);
                    instance = b;
                }
            }
        }
        return b;
    }

    public static final class RecordResult {
        public final QuestionRecord record;
        public final boolean added;
        public final boolean updated;
        public final int total;

        RecordResult(QuestionRecord record, boolean added, boolean updated, int total) {
            this.record = record;
            this.added = added;
            this.updated = updated;
            this.total = total;
        }

        public String message() {
            if (added) return "已存入题库（共 " + total + " 题）";
            if (updated) return "题库中已有本题，已更新答案（共 " + total + " 题）";
            return "未存入题库";
        }
    }

    private void ensureLoadedLocked() {
        if (loaded) return;
        loaded = true;
        records.clear();
        if (!file.isFile()) return;
        FileInputStream in = null;
        try {
            in = new FileInputStream(file);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            JSONObject root = new JSONObject(new String(bos.toByteArray(), StandardCharsets.UTF_8));
            JSONArray arr = root.optJSONArray("records");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    QuestionRecord r = fromJson(o);
                    if (r != null) records.add(r);
                }
            }
        } catch (Throwable t) {
            Log.e(TAG, "读取本地题库失败，将保留损坏文件副本", t);
            try {
                File bad = new File(dir, "questions.corrupt-" + System.currentTimeMillis() + ".json");
                if (file.isFile()) copyFile(file, bad);
            } catch (Throwable ignore) { }
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ignore) { }
        }
        sortNewestFirstLocked();
    }

    private void sortNewestFirstLocked() {
        Collections.sort(records, new Comparator<QuestionRecord>() {
            @Override
            public int compare(QuestionRecord a, QuestionRecord b) {
                return Long.compare(b.updatedAt, a.updatedAt);
            }
        });
    }

    /** 按最近更新倒序返回副本。 */
    public List<QuestionRecord> all() {
        synchronized (lock) {
            ensureLoadedLocked();
            List<QuestionRecord> out = new ArrayList<>(records.size());
            for (QuestionRecord r : records) out.add(r.copy());
            return out;
        }
    }

    public int count() {
        synchronized (lock) {
            ensureLoadedLocked();
            return records.size();
        }
    }

    /** 从模型作答结果生成并保存题目。 */
    public RecordResult record(Answer a, List<ScreenBlock> blocks, String source) {
        if (a == null) throw new IllegalArgumentException("没有可保存的题目");
        QuestionRecord r = new QuestionRecord();
        r.question = limit(safe(a.question).trim(), 6000);
        if (r.question.isEmpty()) r.question = inferQuestion(blocks);
        r.type = safe(a.questionType).trim().toLowerCase(Locale.ROOT);
        if (r.type.isEmpty()) r.type = "single";
        r.answer = limit(safe(a.answer).trim(), 2000);
        r.answerText = limit(safe(a.answerText).trim(), 2000);
        r.explanation = limit(safe(a.explanation).trim(), 20000);
        r.reasoning = limit(safe(a.reasoning).trim(), 30000);
        r.confidence = Double.isNaN(a.confidence) || Double.isInfinite(a.confidence) ? 0d : a.confidence;
        if (!a.answers.isEmpty()) {
            for (String s : a.answers) if (s != null) r.answers.add(limit(s.trim(), 1000));
        } else if ("fill".equals(r.type) && a.answer != null) {
            for (String p : a.answer.split("\\|\\|")) if (p != null && !p.trim().isEmpty()) r.answers.add(limit(p.trim(), 1000));
        }
        if (!a.options.isEmpty()) {
            for (String s : a.options) if (s != null && !s.trim().isEmpty()) r.options.add(limit(s.trim(), 600));
        } else {
            r.options.addAll(extractOptions(blocks));
        }
        return record(r, source);
    }

    /** 保存一条记录；同一道题（题干 + 选项 + 题型相同）会更新而不是重复堆积。 */
    public RecordResult record(QuestionRecord input, String source) {
        if (input == null) throw new IllegalArgumentException("没有可保存的题目");
        QuestionRecord r = input.copy();
        String q = limit(safe(r.question).trim(), 6000);
        if (q.isEmpty()) throw new IllegalArgumentException("题干为空，暂时没有可保存的题目");
        r.question = q;
        if (r.type == null || r.type.trim().isEmpty()) r.type = "single";
        else r.type = r.type.trim().toLowerCase(Locale.ROOT);
        r.answer = limit(safe(r.answer).trim(), 2000);
        r.answerText = limit(safe(r.answerText).trim(), 2000);
        r.explanation = limit(safe(r.explanation).trim(), 20000);
        r.reasoning = limit(safe(r.reasoning).trim(), 30000);
        if ("manual".equals(source)) r.source = "manual";
        else if ("record".equals(source)) r.source = "record";
        else r.source = "auto";
        List<String> cleanOptions = new ArrayList<>();
        for (String s : r.options) if (s != null && !s.trim().isEmpty()) cleanOptions.add(limit(s.trim(), 600));
        r.options.clear();
        r.options.addAll(cleanOptions);
        List<String> cleanAnswers = new ArrayList<>();
        for (String s : r.answers) if (s != null && !s.trim().isEmpty()) cleanAnswers.add(limit(s.trim(), 1000));
        r.answers.clear();
        r.answers.addAll(cleanAnswers);

        long now = System.currentTimeMillis();
        synchronized (lock) {
            ensureLoadedLocked();
            String key = dedupeKey(r);
            QuestionRecord existing = null;
            for (QuestionRecord old : records) {
                if (dedupeKey(old).equals(key)) {
                    existing = old;
                    break;
                }
            }
            boolean added = false, updated = false;
            if (existing != null) {
                r.id = existing.id;
                r.createdAt = existing.createdAt;
                r.updatedAt = now;
                int idx = records.indexOf(existing);
                records.set(idx, r);
                updated = true;
            } else {
                r.id = "q_" + Long.toString(now, 36) + "_" + UUID.randomUUID().toString().substring(0, 8);
                r.createdAt = now;
                r.updatedAt = now;
                records.add(0, r);
                added = true;
                while (records.size() > MAX_RECORDS) records.remove(records.size() - 1);
            }
            sortNewestFirstLocked();
            saveLocked();
            return new RecordResult(r.copy(), added, updated, records.size());
        }
    }

    public boolean delete(String id) {
        if (id == null) return false;
        synchronized (lock) {
            ensureLoadedLocked();
            for (int i = 0; i < records.size(); i++) {
                if (id.equals(records.get(i).id)) {
                    records.remove(i);
                    saveLocked();
                    return true;
                }
            }
            return false;
        }
    }

    /** 清空题库，返回清掉的数量。 */
    public int clear() {
        synchronized (lock) {
            ensureLoadedLocked();
            int n = records.size();
            records.clear();
            if (n > 0) saveLocked();
            return n;
        }
    }

    public byte[] exportBytes(boolean includeReasoning) throws IOException {
        synchronized (lock) {
            ensureLoadedLocked();
            List<QuestionRecord> snap = new ArrayList<>(records.size());
            for (QuestionRecord r : records) snap.add(r.copy());
            return WordExporter.buildDocx(snap, includeReasoning, System.currentTimeMillis());
        }
    }

    public void exportToUri(Uri uri, boolean includeReasoning) throws IOException {
        if (uri == null) throw new IOException("没有选择保存位置");
        ContentResolver cr = app.getContentResolver();
        OutputStream os = cr.openOutputStream(uri);
        if (os == null) throw new IOException("系统没有返回可写入的位置");
        try {
            byte[] data = exportBytes(includeReasoning);
            os.write(data);
            os.flush();
        } finally {
            try { os.close(); } catch (Throwable ignore) { }
        }
    }

    /**
     * 悬浮窗一键导出到「下载/答题助手/」。Android 10+ 走 MediaStore，不需要存储权限；
     * 低版本尝试公共下载目录，没有权限时退回应用专属目录。
     *
     * @return 可直接展示给用户的保存位置
     */
    public String exportToDownloads(boolean includeReasoning) throws IOException {
        byte[] data = exportBytes(includeReasoning);
        String name = WordExporter.suggestedFileName(System.currentTimeMillis());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentResolver cr = app.getContentResolver();
            ContentValues v = new ContentValues();
            v.put(MediaStore.Downloads.DISPLAY_NAME, name);
            v.put(MediaStore.Downloads.MIME_TYPE, WordExporter.MIME);
            v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/答题助手");
            v.put(MediaStore.Downloads.IS_PENDING, 1);
            Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new IOException("系统媒体库拒绝创建下载文件");
            OutputStream os = null;
            try {
                os = cr.openOutputStream(uri);
                if (os == null) throw new IOException("无法打开下载文件");
                os.write(data);
                os.flush();
            } catch (IOException e) {
                try { cr.delete(uri, null, null); } catch (Throwable ignore) { }
                throw e;
            } finally {
                try { if (os != null) os.close(); } catch (Throwable ignore) { }
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.Downloads.IS_PENDING, 0);
            cr.update(uri, done, null, null);
            return "下载/答题助手/" + name;
        }
        // Android 8/9：没有存储权限时，放应用自己的外部下载目录，仍然可以通过文件管理器找到。
        try {
            File pub = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "答题助手");
            if (pub.isDirectory() || pub.mkdirs()) {
                File out = new File(pub, name);
                writeFile(out, data);
                return "下载/答题助手/" + name;
            }
        } catch (Throwable t) {
            Log.w(TAG, "公共下载目录不可写，退回应用专属目录", t);
        }
        File base = app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (base == null) base = new File(app.getFilesDir(), "exports");
        File outDir = new File(base, "答题助手");
        if (!outDir.isDirectory() && !outDir.mkdirs()) throw new IOException("无法创建导出目录");
        File out = new File(outDir, name);
        writeFile(out, data);
        return out.getAbsolutePath();
    }

    private static void writeFile(File f, byte[] data) throws IOException {
        FileOutputStream os = null;
        try {
            os = new FileOutputStream(f);
            os.write(data);
            os.flush();
            try { os.getFD().sync(); } catch (Throwable ignore) { }
        } finally {
            try { if (os != null) os.close(); } catch (Throwable ignore) { }
        }
    }

    // ------------------------------------------------------------- 选项 / 题干兜底

    /** 从当前屏幕块里挑出 A./B./①/(1) 这类选项行。 */
    public static List<String> extractOptions(List<ScreenBlock> blocks) {
        List<String> out = new ArrayList<>();
        if (blocks == null) return out;
        for (ScreenBlock b : blocks) {
            if (b == null || b.editable) continue;
            String t = safe(b.text).trim();
            if (t.isEmpty() || t.length() > 260) continue;
            String k = optionKey(t);
            if (!k.isEmpty() && !out.contains(k)) out.add(k);
            if (out.size() >= 12) break;
        }
        return out;
    }

    private static String optionKey(String t) {
        if (t.matches("^[（(]?[A-Ha-h][)）.、．:：]\\s*\\S.*") || t.matches("^[A-Ha-h]\\s+\\S.*")) {
            return t;
        }
        if (t.matches("^[①-⑳]\\s*\\S.*")) return t;
        if (t.matches("^[（(][1-9][)）]\\s*\\S.*")) return t;
        return "";
    }

    private static String inferQuestion(List<ScreenBlock> blocks) {
        if (blocks == null) return "";
        String best = "";
        for (ScreenBlock b : blocks) {
            if (b == null || b.editable) continue;
            String t = safe(b.text).trim();
            if (t.length() < 6 || t.length() > 1200) continue;
            if (!optionKey(t).isEmpty()) continue;
            // 跳过常见按钮和状态栏噪声
            String c = t.replaceAll("\\s+", "");
            if (c.matches("^(上一题|下一题|上一页|下一页|提交|交卷|返回|收藏|分享|举报|答题卡|草稿纸|确认|取消)$")) continue;
            if (t.length() > best.length()) best = t;
        }
        return limit(best, 6000);
    }

    // ------------------------------------------------------------- JSON / 文件

    private static String dedupeKey(QuestionRecord r) {
        String q = normalizeKey(r.question);
        StringBuilder opts = new StringBuilder();
        if (r.options != null) {
            for (String s : r.options) {
                opts.append(normalizeKey(s)).append('|');
            }
        }
        if (q.isEmpty()) {
            // 题干为空时不和别的题合并，只按答案归一化防同屏连点重复。
            return "empty|" + normalizeKey(r.type) + "|" + normalizeKey(r.answer) + "|" + normalizeKey(r.answerText);
        }
        return normalizeKey(r.type) + "|" + q + "|" + opts;
    }

    private static String normalizeKey(String s) {
        if (s == null) return "";
        String n = s.toLowerCase(Locale.ROOT).replaceAll("[\\s　]+", "");
        return n;
    }

    private static String safe(String s) { return s == null ? "" : s; }

    private static String limit(String s, int max) {
        if (s == null) return "";
        if (s.length() <= max) return s;
        int end = max;
        if (end > 0 && Character.isHighSurrogate(s.charAt(end - 1))) end--;
        return s.substring(0, end);
    }

    private static JSONObject toJson(QuestionRecord r) throws Exception {
        JSONObject o = new JSONObject();
        o.put("id", r.id);
        o.put("created_at", r.createdAt);
        o.put("updated_at", r.updatedAt);
        o.put("question", r.question);
        o.put("type", r.type);
        o.put("answer", r.answer);
        o.put("answer_text", r.answerText);
        o.put("explanation", r.explanation);
        o.put("reasoning", r.reasoning);
        o.put("confidence", r.confidence);
        o.put("source", r.source);
        JSONArray a = new JSONArray();
        for (String s : r.answers) a.put(s);
        o.put("answers", a);
        JSONArray opt = new JSONArray();
        for (String s : r.options) opt.put(s);
        o.put("options", opt);
        return o;
    }

    private static QuestionRecord fromJson(JSONObject o) {
        if (o == null) return null;
        QuestionRecord r = new QuestionRecord();
        r.id = o.optString("id", "");
        r.createdAt = o.optLong("created_at", 0L);
        r.updatedAt = o.optLong("updated_at", r.createdAt);
        r.question = o.optString("question", "");
        r.type = o.optString("type", "single");
        r.answer = o.optString("answer", "");
        r.answerText = o.optString("answer_text", "");
        r.explanation = o.optString("explanation", "");
        r.reasoning = o.optString("reasoning", "");
        r.confidence = o.optDouble("confidence", 0d);
        r.source = o.optString("source", "auto");
        JSONArray a = o.optJSONArray("answers");
        if (a != null) {
            for (int i = 0; i < a.length(); i++) {
                String s = a.optString(i, "");
                if (!s.trim().isEmpty()) r.answers.add(s);
            }
        }
        JSONArray opt = o.optJSONArray("options");
        if (opt != null) {
            for (int i = 0; i < opt.length(); i++) {
                String s = opt.optString(i, "");
                if (!s.trim().isEmpty()) r.options.add(s);
            }
        }
        if (r.id == null || r.id.isEmpty()) {
            r.id = "q_" + Long.toString(r.createdAt, 36) + "_" + UUID.randomUUID().toString().substring(0, 8);
        }
        return r;
    }

    private void saveLocked() {
        FileOutputStream os = null;
        try {
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("无法创建题库目录");
            JSONObject root = new JSONObject();
            root.put("version", 2);
            JSONArray arr = new JSONArray();
            for (QuestionRecord r : records) arr.put(toJson(r));
            root.put("records", arr);
            byte[] data = root.toString(2).getBytes(StandardCharsets.UTF_8);
            os = new FileOutputStream(tmp);
            os.write(data);
            os.flush();
            try { os.getFD().sync(); } catch (Throwable ignore) { }
            try { os.close(); } catch (Throwable ignore) { }
            os = null;
            if (file.exists() && !file.delete()) {
                // Windows 上不影响，Android 上同一目录 rename 可覆盖；这里退而求其次直接写。
                Log.w(TAG, "题库旧文件删除失败，尝试直接替换");
            }
            if (!tmp.renameTo(file)) {
                copyFile(tmp, file);
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        } catch (Throwable t) {
            Log.e(TAG, "保存题库失败", t);
        } finally {
            try { if (os != null) os.close(); } catch (Throwable ignore) { }
        }
    }

    private static void copyFile(File src, File dst) throws IOException {
        InputStream in = null;
        OutputStream out = null;
        try {
            in = new FileInputStream(src);
            out = new FileOutputStream(dst);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.flush();
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ignore) { }
            try { if (out != null) out.close(); } catch (Throwable ignore) { }
        }
    }
}
