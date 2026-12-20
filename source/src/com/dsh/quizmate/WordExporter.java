package com.dsh.quizmate;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 零依赖的 .docx 生成器：按 Office Open XML 规范组装可编辑 Word 文档。
 * 不依赖第三方库，离线可用，导出的题目、答案、解析都是真正的 Word 段落。
 */
public final class WordExporter {

    public static final String MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final String NS_W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    private static final String NS_R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";

    private WordExporter() { }

    public static String suggestedFileName(long time) {
        SimpleDateFormat f = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA);
        return "答题助手_题库_" + f.format(new Date(time)) + ".docx";
    }

    public static byte[] buildDocx(List<QuestionRecord> records, boolean includeReasoning, long exportTime)
            throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(64 * 1024);
        ZipOutputStream zos = new ZipOutputStream(bos, StandardCharsets.UTF_8);
        put(zos, "[Content_Types].xml", contentTypes());
        put(zos, "_rels/.rels", rootRels());
        put(zos, "docProps/core.xml", coreProps(exportTime));
        put(zos, "docProps/app.xml", appProps());
        put(zos, "word/document.xml", documentXml(records, includeReasoning, exportTime));
        put(zos, "word/styles.xml", stylesXml());
        put(zos, "word/settings.xml", settingsXml());
        put(zos, "word/footer1.xml", footerXml());
        put(zos, "word/_rels/document.xml.rels", documentRels());
        zos.finish();
        zos.close();
        return bos.toByteArray();
    }

    private static void put(ZipOutputStream zos, String name, String xml) throws IOException {
        ZipEntry e = new ZipEntry(name);
        e.setTime(1700000000000L);
        zos.putNextEntry(e);
        zos.write(xml.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private static String contentTypes() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>"
                + "<Override PartName=\"/word/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/>"
                + "<Override PartName=\"/word/settings.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.settings+xml\"/>"
                + "<Override PartName=\"/word/footer1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml\"/>"
                + "<Override PartName=\"/docProps/core.xml\" ContentType=\"application/vnd.openxmlformats-package.core-properties+xml\"/>"
                + "<Override PartName=\"/docProps/app.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.extended-properties+xml\"/>"
                + "</Types>";
    }

    private static String rootRels() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>"
                + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties\" Target=\"docProps/core.xml\"/>"
                + "<Relationship Id=\"rId3\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/extended-properties\" Target=\"docProps/app.xml\"/>"
                + "</Relationships>";
    }

    private static String documentRels() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/footer\" Target=\"footer1.xml\"/>"
                + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>"
                + "<Relationship Id=\"rId3\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/settings\" Target=\"settings.xml\"/>"
                + "</Relationships>";
    }

    private static String coreProps(long exportTime) {
        SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        iso.setTimeZone(TimeZone.getTimeZone("UTC"));
        String d = iso.format(new Date(exportTime));
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<cp:coreProperties xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\" "
                + "xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:dcterms=\"http://purl.org/dc/terms/\" "
                + "xmlns:dcmitype=\"http://purl.org/dc/dcmitype/\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">"
                + "<dc:title>答题助手 · 题库笔记</dc:title>"
                + "<dc:subject>答题助手本地题库导出</dc:subject>"
                + "<dc:creator>答题助手 QuizMate</dc:creator>"
                + "<cp:lastModifiedBy>答题助手 QuizMate</cp:lastModifiedBy>"
                + "<dc:description>由答题助手 v2.0 在本地生成，题目与解析仅供学习复盘参考。</dc:description>"
                + "<dcterms:created xsi:type=\"dcterms:W3CDTF\">" + d + "</dcterms:created>"
                + "<dcterms:modified xsi:type=\"dcterms:W3CDTF\">" + d + "</dcterms:modified>"
                + "</cp:coreProperties>";
    }

    private static String appProps() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Properties xmlns=\"http://schemas.openxmlformats.org/officeDocument/2006/extended-properties\" "
                + "xmlns:vt=\"http://schemas.openxmlformats.org/officeDocument/2006/docPropsVTypes\">"
                + "<Application>QuizMate WordExporter 2.0</Application>"
                + "<DocSecurity>0</DocSecurity><ScaleCrop>false</ScaleCrop>"
                + "<Company>QuizMate</Company><LinksUpToDate>false</LinksUpToDate>"
                + "<SharedDoc>false</SharedDoc><HyperlinksChanged>false</HyperlinksChanged>"
                + "<AppVersion>2.0</AppVersion></Properties>";
    }

    private static String settingsXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<w:settings xmlns:w=\"" + NS_W + "\">"
                + "<w:zoom w:percent=\"100\"/>"
                + "<w:defaultTabStop w:val=\"420\"/>"
                + "<w:characterSpacingControl w:val=\"doNotCompress\"/>"
                + "<w:compat><w:compatSetting w:name=\"compatibilityMode\" w:uri=\"http://schemas.microsoft.com/office/word\" w:val=\"15\"/></w:compat>"
                + "</w:settings>";
    }

    private static String footerXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<w:ftr xmlns:w=\"" + NS_W + "\"><w:p><w:pPr><w:pStyle w:val=\"Footer\"/></w:pPr>"
                + "<w:r><w:t xml:space=\"preserve\">答题助手 · 题库导出　｜　第 </w:t></w:r>"
                + "<w:fldSimple w:instr=\" PAGE \"><w:r><w:t>1</w:t></w:r></w:fldSimple>"
                + "<w:r><w:t xml:space=\"preserve\"> 页</w:t></w:r></w:p></w:ftr>";
    }

    private static String stylesXml() {
        StringBuilder s = new StringBuilder(8192);
        s.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                .append("<w:styles xmlns:w=\"").append(NS_W).append("\">")
                .append("<w:docDefaults><w:rPrDefault><w:rPr>")
                .append("<w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\" w:eastAsia=\"Microsoft YaHei\" w:cs=\"Calibri\"/>")
                .append("<w:sz w:val=\"21\"/><w:szCs w:val=\"21\"/><w:lang w:val=\"en-US\" w:eastAsia=\"zh-CN\"/>")
                .append("</w:rPr></w:rPrDefault><w:pPrDefault><w:pPr><w:spacing w:after=\"0\" w:line=\"300\" w:lineRule=\"auto\"/></w:pPr></w:pPrDefault></w:docDefaults>")
                .append("<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/><w:qFormat/>")
                .append("<w:pPr><w:spacing w:after=\"80\" w:line=\"320\" w:lineRule=\"auto\"/></w:pPr>")
                .append("<w:rPr><w:rFonts w:eastAsia=\"Microsoft YaHei\"/><w:color w:val=\"334155\"/><w:sz w:val=\"21\"/></w:rPr></w:style>");

        style(s, "Title", "Title",
                "<w:spacing w:before=\"80\" w:after=\"60\" w:line=\"260\" w:lineRule=\"auto\"/><w:jc w:val=\"left\"/>",
                true, "0B1020", "44");
        style(s, "Subtitle", "Subtitle",
                "<w:spacing w:after=\"60\" w:line=\"300\" w:lineRule=\"auto\"/><w:jc w:val=\"left\"/>",
                false, "64748B", "19");
        style(s, "Heading1", "heading 1",
                "<w:keepNext/><w:pBdr><w:bottom w:val=\"single\" w:sz=\"4\" w:space=\"8\" w:color=\"CCFBF1\"/></w:pBdr>"
                        + "<w:spacing w:before=\"340\" w:after=\"120\"/><w:jc w:val=\"left\"/>",
                true, "0F766E", "32");
        style(s, "QuestionText", "Question Text",
                "<w:keepNext/><w:spacing w:before=\"40\" w:after=\"110\" w:line=\"360\" w:lineRule=\"auto\"/><w:jc w:val=\"left\"/>",
                false, "1F2937", "24");
        style(s, "OptionText", "Option Text",
                "<w:spacing w:before=\"0\" w:after=\"65\" w:line=\"330\" w:lineRule=\"auto\"/><w:ind w:left=\"300\"/><w:jc w:val=\"left\"/>",
                false, "334155", "21");
        style(s, "Label", "Label",
                "<w:keepNext/><w:spacing w:before=\"110\" w:after=\"30\"/><w:jc w:val=\"left\"/>",
                true, "0F766E", "19");
        style(s, "AnswerText", "Answer Text",
                "<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"F0FDFA\"/>"
                        + "<w:spacing w:before=\"20\" w:after=\"100\" w:line=\"360\" w:lineRule=\"auto\"/><w:jc w:val=\"left\"/>",
                true, "0B1020", "24");
        style(s, "BodyText", "Body Text",
                "<w:spacing w:before=\"20\" w:after=\"80\" w:line=\"340\" w:lineRule=\"auto\"/><w:jc w:val=\"left\"/>",
                false, "334155", "21");
        style(s, "MetaText", "Meta Text",
                "<w:spacing w:before=\"60\" w:after=\"60\" w:line=\"280\" w:lineRule=\"auto\"/><w:jc w:val=\"left\"/>",
                false, "64748B", "18");
        style(s, "Footer", "footer",
                "<w:spacing w:after=\"0\"/><w:jc w:val=\"center\"/>",
                false, "94A3B8", "17");
        s.append("</w:styles>");
        return s.toString();
    }

    private static void style(StringBuilder s, String id, String name, String pPrInner,
                              boolean bold, String color, String halfPoints) {
        s.append("<w:style w:type=\"paragraph\" w:styleId=\"").append(id).append("\"><w:name w:val=\"").append(name).append("\"/>")
                .append("<w:qFormat/><w:pPr>").append(pPrInner).append("</w:pPr><w:rPr>")
                .append("<w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\" w:eastAsia=\"Microsoft YaHei\"/>");
        if (bold) s.append("<w:b/><w:bCs/>");
        s.append("<w:color w:val=\"").append(color).append("\"/><w:sz w:val=\"").append(halfPoints).append("\"/><w:szCs w:val=\"").append(halfPoints).append("\"/>")
                .append("</w:rPr></w:style>");
    }

    private static String documentXml(List<QuestionRecord> records, boolean includeReasoning, long exportTime) {
        SimpleDateFormat cn = new SimpleDateFormat("yyyy年M月d日 HH:mm", Locale.CHINA);
        int count = records == null ? 0 : records.size();
        StringBuilder b = new StringBuilder(64 * 1024);
        b.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                .append("<w:document xmlns:w=\"").append(NS_W).append("\" xmlns:r=\"").append(NS_R).append("\"><w:body>");

        b.append(para("Title", runs("答题助手 · 题库笔记", false, null, null)));
        b.append(para("Subtitle", runs("导出时间：" + cn.format(new Date(exportTime)) + "　·　共 " + count + " 题", false, null, null)));
        b.append(para("MetaText", runs("本册由答题助手整理，用于作业记录、错题整理与复习。题目与答案的来源见每题末尾标注（自动作答 / 手动存入 / 作业记录），请自行核对。", false, "64748B", null)));
        b.append(bottomBorder("CCFBF1"));

        if (count == 0) {
            b.append(para("BodyText", runs("题库里还没有题目。", false, null, null)));
        } else {
            for (int i = 0; i < count; i++) {
                QuestionRecord r = records.get(i);
                if (r == null) continue;
                String heading = String.format(Locale.ROOT, "%02d", i + 1) + "　" + r.typeLabel();
                b.append(para("Heading1", runs(heading, true, "0F766E", "32")));

                String q = safe(r.question).trim();
                b.append(paraWithBreaks("QuestionText", q.isEmpty() ? "（题干未识别）" : q, false, "1F2937", "24"));

                if (r.options != null) {
                    for (String opt : r.options) {
                        if (opt == null || opt.trim().isEmpty()) continue;
                        b.append(paraWithBreaks("OptionText", opt.trim(), false, "334155", "21"));
                    }
                }

                b.append(para("Label", runs("参考答案", true, "0F766E", null)));
                if (r.isFill()) {
                    StringBuilder ans = new StringBuilder();
                    List<String> fills = r.answers;
                    if (fills == null || fills.isEmpty()) fills = splitFill(r.answer);
                    for (int k = 0; k < fills.size(); k++) {
                        if (k > 0) ans.append('\n');
                        ans.append("第 ").append(k + 1).append(" 空　").append(safe(fills.get(k)).trim());
                    }
                    if (ans.length() == 0) ans.append(r.referenceAnswer());
                    b.append(paraWithBreaks("AnswerText", ans.toString(), true, "0B1020", "24"));
                } else {
                    b.append(paraWithBreaks("AnswerText", r.referenceAnswer(), true, "0B1020", "24"));
                }

                if (r.hasExplanation()) {
                    b.append(para("Label", runs("解析", true, "0F766E", null)));
                    b.append(paraWithBreaks("BodyText", r.explanation.trim(), false, "334155", "21"));
                }
                if (includeReasoning && r.hasReasoning()) {
                    b.append(para("Label", runs("解题过程", true, "0F766E", null)));
                    b.append(paraWithBreaks("BodyText", r.reasoning.trim(), false, "475569", "20"));
                }

                SimpleDateFormat stamp = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA);
                StringBuilder meta = new StringBuilder();
                meta.append("收录时间：").append(stamp.format(new Date(r.updatedAt > 0 ? r.updatedAt : (r.createdAt > 0 ? r.createdAt : exportTime))));
                meta.append("　·　来源：").append(sourceLabel(r.source));
                if (r.confidence > 0d) {
                    long pct = Math.max(0L, Math.min(100L, Math.round(r.confidence * 100d)));
                    meta.append("　·　模型置信度 ").append(pct).append("%");
                }
                b.append(para("MetaText", runs(meta.toString(), false, "64748B", "18")));
                b.append(bottomBorder("E2E8F0"));
            }
        }

        b.append("<w:sectPr>")
                .append("<w:footerReference w:type=\"default\" r:id=\"rId1\"/>")
                .append("<w:pgSz w:w=\"11906\" w:h=\"16838\"/>")
                .append("<w:pgMar w:top=\"1418\" w:right=\"1418\" w:bottom=\"1418\" w:left=\"1418\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/>")
                .append("<w:cols w:space=\"708\"/>")
                .append("<w:docGrid w:linePitch=\"312\"/>")
                .append("</w:sectPr></w:body></w:document>");
        return b.toString();
    }

    private static List<String> splitFill(String answer) {
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        if (answer != null) {
            for (String p : answer.split("\\|\\|")) {
                if (p != null && !p.trim().isEmpty()) out.add(p.trim());
            }
        }
        return out;
    }

    private static String sourceLabel(String source) {
        if ("manual".equals(source)) return "手动存入";
        if ("record".equals(source)) return "作业记录";
        return "自动收录";
    }

    /** 通用段落，runs 为已经拼好的 w:r 串。 */
    private static String para(String style, String runsXml) {
        return "<w:p><w:pPr><w:pStyle w:val=\"" + style + "\"/></w:pPr>" + runsXml + "</w:p>";
    }

    /** 一段简单 run。size 为半点值（如 24 = 12pt），null 时继承样式。 */
    private static String runs(String text, boolean bold, String color, String halfPoints) {
        StringBuilder r = new StringBuilder();
        r.append("<w:r><w:rPr>");
        if (bold) r.append("<w:b/><w:bCs/>");
        if (color != null) r.append("<w:color w:val=\"").append(color).append("\"/>");
        if (halfPoints != null) r.append("<w:sz w:val=\"").append(halfPoints).append("\"/><w:szCs w:val=\"").append(halfPoints).append("\"/>");
        r.append("</w:rPr><w:t xml:space=\"preserve\">").append(xmlEscape(text)).append("</w:t></w:r>");
        return r.toString();
    }

    /** 支持换行的段落：按行拆成多个 run，中间插 w:br。 */
    private static String paraWithBreaks(String style, String text, boolean bold, String color, String halfPoints) {
        String t = safe(text).replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = t.split("\n", -1);
        StringBuilder runs = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) runs.append("<w:r><w:br/></w:r>");
            if (!lines[i].isEmpty()) runs.append(runs(lines[i], bold, color, halfPoints));
        }
        return para(style, runs.toString());
    }

    private static String bottomBorder(String color) {
        return "<w:p><w:pPr><w:spacing w:before=\"20\" w:after=\"140\"/><w:pBdr><w:bottom w:val=\"single\" w:sz=\"4\" w:space=\"1\" w:color=\""
                + color + "\"/></w:pBdr></w:pPr></w:p>";
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    /** XML 1.0 转义，同时去掉非法控制字符，避免 Word 打开时报文档损坏。 */
    public static String xmlEscape(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == '&') out.append("&amp;");
            else if (cp == '<') out.append("&lt;");
            else if (cp == '>') out.append("&gt;");
            else if (cp == '"') out.append("&quot;");
            else if (cp == '\'') out.append("&apos;");
            else if (cp == 0x9 || cp == 0xA || cp == 0xD || (cp >= 0x20 && cp <= 0xD7FF)
                    || (cp >= 0xE000 && cp <= 0xFFFD) || (cp >= 0x10000 && cp <= 0x10FFFF)) {
                out.appendCodePoint(cp);
            }
        }
        return out.toString();
    }
}
