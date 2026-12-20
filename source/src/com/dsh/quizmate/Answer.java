package com.dsh.quizmate;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 一次作答结果。v1.9 增加 answers（填空题多空）与 reasoning（解题过程）。 */
public final class Answer {

    public String question = "";
    public String questionType = "single";
    public String answer = "";
    public String answerText = "";
    public String reasoning = "";
    public String explanation = "";
    public double confidence = 0d;
    public final List<String> answers = new ArrayList<>();
    public final List<Integer> targetIndices = new ArrayList<>();
    /** 本题在屏幕上识别到的选项行（A. … / ① …），随题目一起收进题库和 Word。 */
    public final List<String> options = new ArrayList<>();

    public boolean isFill() {
        return "fill".equals(questionType);
    }

    public boolean isMulti() { return "multi".equals(questionType); }

    public String typeLabel() {
        if (isFill()) return "填空题";
        if (isMulti()) return "多选题";
        if ("judge".equals(questionType)) return "判断题";
        return "单选题";
    }

    public String displayAnswer() {
        if (isFill()) {
            if (!answers.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < answers.size(); i++) {
                    if (i > 0) sb.append(" ｜ ");
                    sb.append(answers.get(i));
                }
                return sb.toString();
            }
            return answer.replace("||", " ｜ ");
        }
        return answer;
    }

    /** 用于悬浮窗里逐空展示。 */
    public List<String> fillList() {
        if (!answers.isEmpty()) return answers;
        List<String> out = new ArrayList<>();
        if (answer != null && answer.contains("||")) {
            for (String s : answer.split("\\|\\|")) {
                if (s != null && !s.trim().isEmpty()) out.add(s.trim());
            }
        }
        return out;
    }

    private static String str(JSONObject o, String k, String def) {
        String v = o.optString(k, def);
        return v == null ? def : v;
    }

    public static Answer parse(String raw) {
        String json = extractJson(raw);
        JSONObject o;
        try {
            o = new JSONObject(json);
        } catch (Exception e) {
            throw new IllegalArgumentException("模型没有返回合法 JSON：" + shorten(raw));
        }
        Answer a = new Answer();
        a.question = str(o, "question", "");
        a.questionType = str(o, "question_type", "single").trim().toLowerCase();
        a.answer = str(o, "answer", "").trim();
        a.answerText = str(o, "answer_text", "");
        a.reasoning = str(o, "reasoning", "");
        a.explanation = str(o, "explanation", "");
        try {
            a.confidence = o.optDouble("confidence", 0d);
        } catch (Exception ignore) { }

        JSONArray ans = o.optJSONArray("answers");
        if (ans != null) {
            for (int i = 0; i < ans.length(); i++) {
                String s = ans.optString(i, "");
                if (s != null) a.answers.add(s.trim());
            }
        }
        if (a.answers.isEmpty() && a.answer.contains("||")) {
            for (String s : a.answer.split("\\|\\|")) {
                if (!s.trim().isEmpty()) a.answers.add(s.trim());
            }
        }
        // 以前这行是「answers 非空就改判 fill」，于是多选题返回 answers:["A","B"]
        // 会被整成填空题。现在只认「answer 用 || 分成了多段」这个填空专属信号。
        if (!"fill".equals(a.questionType) && a.answer.contains("||") && a.answers.size() > 1) {
            a.questionType = "fill";
        }
        // 单选/多选/判断不需要 answers 数组，留着只会让后面误判成填空
        if ("single".equals(a.questionType) || "multi".equals(a.questionType)
                || "judge".equals(a.questionType)) {
            a.answers.clear();
        }

        JSONArray ti = o.optJSONArray("target_indices");
        if (ti == null) ti = o.optJSONArray("target_index_list");
        if (ti != null) {
            for (int i = 0; i < ti.length(); i++) {
                int v = ti.optInt(i, -1);
                if (v >= 0) a.targetIndices.add(v);
            }
        }
        int single = o.optInt("target_index", -1);
        if (single >= 0 && a.targetIndices.isEmpty()) a.targetIndices.add(single);

        if (a.answer.trim().isEmpty() && a.answers.isEmpty()) {
            throw new IllegalArgumentException("模型没有给出答案");
        }
        return a;
    }

    /** 从可能包着 ```json 或前后带话术的文本里抠出 JSON 对象。 */
    public static String extractJson(String raw) {
        if (raw == null) return "{}";
        String s = raw.trim();
        int fence = s.indexOf("```");
        if (fence >= 0) {
            int start = s.indexOf('\n', fence);
            int end = s.indexOf("```", fence + 3);
            if (start > 0 && end > start) s = s.substring(start + 1, end).trim();
            if (s.startsWith("json")) s = s.substring(4).trim();
        }
        int b = s.indexOf('{');
        int e = s.lastIndexOf('}');
        if (b >= 0 && e > b) s = s.substring(b, e + 1);
        return s;
    }

    private static String shorten(String s) {
        if (s == null) return "";
        String t = s.replace('\n', ' ').trim();
        return t.length() > 120 ? t.substring(0, 120) + "…" : t;
    }
}
