import com.dsh.quizmate.NextButtonMatcher;
import com.dsh.quizmate.QuestionRecord;
import com.dsh.quizmate.RecordExtractor;
import com.dsh.quizmate.WordExporter;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/** Pure JVM smoke tests for NextButtonMatcher and WordExporter. No Android runtime needed. */
public final class CoreSmokeTest {

    private static int checks = 0;

    private static void check(boolean cond, String msg) {
        checks++;
        if (!cond) throw new AssertionError("FAILED: " + msg);
        System.out.println("  ok  " + msg);
    }

    private static NextButtonMatcher.Candidate cand(String text, String desc, String id, String cls,
                                                     boolean clickable, boolean ancestor, boolean enabled,
                                                     int l, int t, int r, int b) {
        return new NextButtonMatcher.Candidate(text, desc, id, cls, clickable, ancestor, enabled,
                true, true, l, t, r, b, l, t, r, b, 1080, 2400, 0, 1);
    }

    public static void main(String[] args) throws Exception {
        System.out.println("NextButtonMatcher");
        NextButtonMatcher.Candidate exact = cand("下一题", "", "com.homework:id/btn_next", "android.widget.TextView",
                true, false, true, 620, 2180, 930, 2300);
        NextButtonMatcher.Candidate exactNoId = cand("下一题", "", "", "android.widget.TextView",
                true, false, true, 620, 2180, 930, 2300);
        NextButtonMatcher.Candidate prev = cand("上一题", "", "", "android.widget.TextView",
                true, false, true, 120, 2180, 480, 2300);
        NextButtonMatcher.Candidate disabled = cand("下一题", "", "btn_next", "android.widget.Button",
                true, false, false, 620, 2180, 930, 2300);
        NextButtonMatcher.Candidate questionText = cand("下列关于下一题的说法，正确的是", "", "", "android.widget.TextView",
                false, false, true, 50, 300, 1000, 420);
        NextButtonMatcher.Candidate step = cand("下一步", "", "", "android.widget.Button",
                true, false, true, 620, 2180, 930, 2300);
        NextButtonMatcher.Candidate asciiFalse = cand("context flag", "", "", "android.widget.TextView",
                true, false, true, 620, 2180, 930, 2300);
        NextButtonMatcher.Candidate idOnly = cand("", "", "com.foo:id/iv_next", "android.widget.ImageView",
                true, false, true, 900, 80, 1040, 180);
        NextButtonMatcher.Candidate huge = cand("下一题", "", "", "android.view.ViewGroup",
                true, false, true, 0, 0, 1080, 1700);
        NextButtonMatcher.Candidate descOnly = cand("", "下一题按钮", "", "android.widget.TextView",
                true, false, true, 620, 2180, 930, 2300);
        NextButtonMatcher.Candidate split = cand("下一题", "", "", "android.widget.LinearLayout",
                false, true, true, 620, 2180, 930, 2300);
        NextButtonMatcher.Candidate upperLeft = cand("下一题", "", "", "android.widget.Button",
                true, false, true, 30, 100, 200, 170);
        NextButtonMatcher.Candidate gestureOnly = cand("", "下一题", "", "android.view.View",
                false, false, true, 47, 980, 1033, 1120);

        List<NextButtonMatcher.Candidate> all = new ArrayList<>();
        all.add(step); all.add(prev); all.add(disabled); all.add(questionText); all.add(asciiFalse);
        all.add(idOnly); all.add(huge); all.add(descOnly); all.add(split); all.add(exactNoId); all.add(exact); all.add(upperLeft);
        all.add(gestureOnly);
        List<NextButtonMatcher.Candidate> ranked = NextButtonMatcher.rank(all);
        check(!ranked.contains(prev), "上一题 is never selected");
        check(!ranked.contains(disabled), "disabled next button is skipped");
        check(!ranked.contains(questionText), "non-clickable question stem mentioning 下一题 is skipped");
        check(!ranked.contains(asciiFalse), "context does not match next");
        check(!ranked.contains(huge), "full-screen clickable container is rejected");
        check(ranked.contains(exact) && ranked.contains(exactNoId) && ranked.contains(split)
                && ranked.contains(descOnly) && ranked.contains(idOnly) && ranked.contains(step)
                && ranked.contains(upperLeft) && ranked.contains(gestureOnly), "valid next controls are retained");
        check(ranked.get(0) == exact, "text+id clickable bottom-right exact match ranks first");
        check(ranked.indexOf(exactNoId) < ranked.indexOf(step), "下一题 outranks 下一步");
        check(ranked.indexOf(exactNoId) < ranked.indexOf(idOnly), "visible 下一题 button outranks icon-only id fallback");
        check(ranked.indexOf(split) < ranked.indexOf(step), "split-text clickable parent outranks 下一步");
        check(gestureOnly.score > 0 && ranked.indexOf(gestureOnly) > ranked.indexOf(exactNoId),
                "gesture-only exact next label is a lower-priority fallback");
        check(exact.score > exactNoId.score && exactNoId.score > step.score, "scores ordered as expected");

        // A parent container with "下一" + "题" fragments would have been aggregated by accessibility service;
        // matcher also handles extra counters and punctuation.
        check(NextButtonMatcher.mightBeNext("下一题 (2/10)", null, null), "next with counter matches");
        check(NextButtonMatcher.mightBeNext("next_question", null, null), "next_question matches");
        check(!NextButtonMatcher.mightBeNext("上一题", null, null), "previous text does not quick-match");
        check(NextButtonMatcher.mightBeNext("", null, "com.x:id/next_btn"), "next resource id quick-matches");

        System.out.println("WordExporter");
        List<QuestionRecord> recs = new ArrayList<>();

        QuestionRecord a = new QuestionRecord();
        a.id = "q1"; a.createdAt = 1765800000000L; a.updatedAt = 1765800000000L;
        a.question = "下列哪一项属于可再生能源？<测试&\"引号\">";
        a.type = "single"; a.answer = "B"; a.answerText = "太阳能";
        a.explanation = "太阳能可以持续补充，属于可再生能源。";
        a.reasoning = "逐项判断：\nA 煤炭不可再生\nB 太阳能可再生\nC 石油不可再生\nD 天然气不可再生";
        a.confidence = 0.93; a.source = "auto";
        a.options.add("A. 煤炭"); a.options.add("B. 太阳能"); a.options.add("C. 石油"); a.options.add("D. 天然气");
        recs.add(a);

        QuestionRecord b = new QuestionRecord();
        b.id = "q2"; b.createdAt = 1765800100000L; b.updatedAt = 1765800100000L;
        b.question = "中法战争中，刘永福率领______、______、______等族人民组成的黑旗军与爱国清军互为声援。";
        b.type = "fill"; b.answer = "刘永福||黑旗军||越南"; b.explanation = "历史课本原文。";
        b.reasoning = "关键词回忆。"; b.confidence = 0.88; b.source = "manual";
        b.answers.add("刘永福"); b.answers.add("黑旗军"); b.answers.add("越南");
        recs.add(b);

        QuestionRecord c = new QuestionRecord();
        c.id = "q3"; c.createdAt = 1765800200000L; c.updatedAt = 1765800200000L;
        c.question = "以下哪些属于哺乳动物？"; c.type = "multi"; c.answer = "ABD"; c.answerText = "";
        c.explanation = "鲸、蝙蝠、海豚均为哺乳动物。"; c.reasoning = ""; c.confidence = 0.78; c.source = "auto";
        c.options.add("A. 鲸"); c.options.add("B. 蝙蝠"); c.options.add("C. 鲨鱼"); c.options.add("D. 海豚");
        recs.add(c);

        long now = 1765800300000L;
        byte[] withReasoning = WordExporter.buildDocx(recs, true, now);
        byte[] withoutReasoning = WordExporter.buildDocx(recs, false, now);
        check(withReasoning.length > 4000 && withoutReasoning.length > 3000, "docx outputs are non-trivial");
        check(withReasoning.length > withoutReasoning.length, "including reasoning grows the document");
        check(withReasoning[0] == 'P' && withReasoning[1] == 'K', "docx is a ZIP (PK header)");
        String name = WordExporter.suggestedFileName(now);
        check(name.startsWith("答题助手_题库_") && name.endsWith(".docx"), "filename pattern");
        String esc = WordExporter.xmlEscape("a<b&c>\"d\"'e'");
        check(esc.equals("a&lt;b&amp;c&gt;&quot;d&quot;&apos;e&apos;"), "xml escaping");
        check(WordExporter.xmlEscape("ok\u0001\u0008bad").equals("okbad"), "illegal control chars removed");

        System.out.println("RecordExtractor");
        String pageJson = "```json\n{\"records\":["
                + "{\"question\":\"1、下列说法正确的是？\",\"question_type\":\"single\",\"options\":[\"A. 甲\",\"B. 乙\"],\"answer\":\"B\",\"answers\":[],\"answer_text\":\"乙\",\"explanation\":\"乙符合题意。\"},"
                + "{\"question\":\"2、只有题干没有答案，不应收录。\",\"question_type\":\"single\",\"options\":[\"A. 甲\",\"B. 乙\"],\"answer\":\"\",\"answers\":[]},"
                + "{\"question\":\"3、刘永福率领____、____。\",\"question_type\":\"fill\",\"options\":[],\"answer\":\"\",\"answers\":[\"黑旗军\",\"越南\"],\"explanation\":\"\"},"
                + "{\"question\":\"4、简答：说明理由。\",\"question_type\":\"record\",\"options\":[],\"answer\":\"页面给出的参考答案\",\"explanation\":\"页面解析\"}"
                + "]}\n```";
        List<QuestionRecord> parsed = RecordExtractor.parse(pageJson);
        check(parsed.size() == 3, "record extractor accepts only records that have an explicit answer");
        check(parsed.get(0).answer.equals("B") && parsed.get(0).options.size() == 2
                && parsed.get(0).type.equals("single") && parsed.get(0).explanation.equals("乙符合题意。"),
                "single record fields are preserved from page JSON");
        check(parsed.get(1).isFill() && parsed.get(1).answers.size() == 2
                && parsed.get(1).answer.equals("黑旗军||越南"), "fill record answers join with ||");
        check(parsed.get(2).type.equals("record") && parsed.get(2).typeLabel().equals("题目")
                && parsed.get(2).answer.equals("页面给出的参考答案"), "opaque homework record keeps page answer verbatim");
        check(RecordExtractor.parse("{\"records\":[]}").isEmpty(), "empty records array is accepted");
        boolean badRejected = false;
        try { RecordExtractor.parse("not json at all"); } catch (IllegalArgumentException e) { badRejected = true; }
        check(badRejected, "malformed model output is rejected cleanly");
        QuestionRecord recorded = parsed.get(0);
        recorded.source = "record";
        recorded.confidence = 0d;
        List<QuestionRecord> recordOnly = new ArrayList<>();
        recordOnly.add(recorded);
        byte[] recDoc = WordExporter.buildDocx(recordOnly, true, now);
        check(recDoc.length > 1500, "docx with imported homework record is generated");

        File dir = args.length > 0 ? new File(args[0]) : new File("out");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IllegalStateException("cannot mkdir " + dir);
        write(new File(dir, "smoke-with-reasoning.docx"), withReasoning);
        write(new File(dir, "smoke-without-reasoning.docx"), withoutReasoning);
        write(new File(dir, "smoke-record-import.docx"), recDoc);
        System.out.println("ALL " + checks + " CHECKS PASSED");
    }

    private static void write(File f, byte[] data) throws Exception {
        FileOutputStream os = new FileOutputStream(f);
        try { os.write(data); } finally { os.close(); }
    }
}
