package com.dsh.quizmate;

import java.util.ArrayList;
import java.util.List;

/** 本地题库中的一道题。纯数据对象，不依赖 Android，方便测试和 Word 导出。 */
public final class QuestionRecord {

    public String id = "";
    public long createdAt = 0L;
    public long updatedAt = 0L;
    public String question = "";
    public String type = "single";
    public String answer = "";
    public String answerText = "";
    public String explanation = "";
    public String reasoning = "";
    public double confidence = 0d;
    public String source = "auto";
    public final List<String> answers = new ArrayList<>();
    public final List<String> options = new ArrayList<>();

    public boolean isFill() { return "fill".equalsIgnoreCase(type); }

    public String typeLabel() {
        if (isFill()) return "填空题";
        if ("multi".equalsIgnoreCase(type)) return "多选题";
        if ("judge".equalsIgnoreCase(type)) return "判断题";
        if ("single".equalsIgnoreCase(type)) return "单选题";
        return "题目";
    }

    /** 导出用的参考答案文字。 */
    public String referenceAnswer() {
        if (isFill()) {
            if (!answers.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < answers.size(); i++) {
                    if (i > 0) sb.append("　｜　");
                    sb.append(i + 1).append(". ").append(answers.get(i));
                }
                return sb.toString();
            }
            if (answer != null && answer.contains("||")) {
                String[] parts = answer.split("\\|\\|");
                StringBuilder sb = new StringBuilder();
                int n = 0;
                for (String p : parts) {
                    if (p == null || p.trim().isEmpty()) continue;
                    if (n > 0) sb.append("　｜　");
                    sb.append(++n).append(". ").append(p.trim());
                }
                return sb.toString();
            }
        }
        String a = answer == null ? "" : answer.trim();
        String at = answerText == null ? "" : answerText.trim();
        if (!at.isEmpty() && !at.equalsIgnoreCase(a)) {
            if (a.isEmpty()) return at;
            return a + "　" + at;
        }
        return a;
    }

    public boolean hasReasoning() {
        return reasoning != null && !reasoning.trim().isEmpty();
    }

    public boolean hasExplanation() {
        return explanation != null && !explanation.trim().isEmpty();
    }

    public boolean hasOptions() {
        return options != null && !options.isEmpty();
    }

    public QuestionRecord copy() {
        QuestionRecord r = new QuestionRecord();
        r.id = id;
        r.createdAt = createdAt;
        r.updatedAt = updatedAt;
        r.question = question;
        r.type = type;
        r.answer = answer;
        r.answerText = answerText;
        r.explanation = explanation;
        r.reasoning = reasoning;
        r.confidence = confidence;
        r.source = source;
        r.answers.addAll(answers);
        r.options.addAll(options);
        return r;
    }
}
