package com.dsh.quizmate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 纯逻辑的「下一题」候选评分器，不依赖 Android，方便做单元测试。
 *
 * 真机上下一题失败的原因往往不是手势本身，而是：按钮文字被拆成多个子节点、
 * 命中的是题干里的说明文字、按钮暂时 disabled、或者悬浮窗盖住了需要手势点击的位置。
 * 这里先按文本 / 无障碍描述 / resource-id / 可点击性 / 位置给候选打分，再由
 * 无障碍服务按顺序尝试点击并确认页面确实切换。
 */
public final class NextButtonMatcher {

    public static final class Candidate {
        public final String text;
        public final String desc;
        public final String viewId;
        public final String className;
        public final boolean clickable;
        public final boolean hasClickableAncestor;
        public final boolean enabled;
        public final boolean windowActive;
        public final boolean windowFocused;
        public final int left, top, right, bottom;
        public final int clickLeft, clickTop, clickRight, clickBottom;
        public final int screenW, screenH;
        /** 调用方自定义的顺序号，只用于稳定排序与定位。 */
        public final int windowIndex;
        public final int nodeIndex;

        public double score;
        public String matchedKeyword = "";

        public Candidate(String text, String desc, String viewId, String className,
                         boolean clickable, boolean hasClickableAncestor, boolean enabled,
                         boolean windowActive, boolean windowFocused,
                         int left, int top, int right, int bottom,
                         int clickLeft, int clickTop, int clickRight, int clickBottom,
                         int screenW, int screenH, int windowIndex, int nodeIndex) {
            this.text = text == null ? "" : text;
            this.desc = desc == null ? "" : desc;
            this.viewId = viewId == null ? "" : viewId;
            this.className = className == null ? "" : className;
            this.clickable = clickable;
            this.hasClickableAncestor = hasClickableAncestor;
            this.enabled = enabled;
            this.windowActive = windowActive;
            this.windowFocused = windowFocused;
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            this.clickLeft = clickLeft;
            this.clickTop = clickTop;
            this.clickRight = clickRight;
            this.clickBottom = clickBottom;
            this.screenW = Math.max(1, screenW);
            this.screenH = Math.max(1, screenH);
            this.windowIndex = windowIndex;
            this.nodeIndex = nodeIndex;
        }
    }

    /** 关键词 → 基础分。数字越大优先级越高。 */
    private static final Object[][] KEYWORDS = {
            {"下一道题", 102d},
            {"下一题", 100d},
            {"下一頁", 95d},
            {"下一页", 95d},
            {"下一道", 94d},
            {"下题", 91d},
            {"下一节", 82d},
            {"继续答题", 78d},
            {"继续做题", 76d},
            {"下一问", 72d},
            {"下一项", 68d},
            {"nextquestion", 98d},
            {"next", 86d},
            {"下一步", 55d},
            {"continue", 52d}
    };

    private static final String[] BLOCK_WORDS = {
            "上一题", "上一頁", "上一页", "前一题", "上一步", "上一节", "previous", "prev"
    };

    private NextButtonMatcher() { }

    /** 快速过滤：是否值得为该节点构造完整候选。 */
    public static boolean mightBeNext(String text, String desc, String viewId) {
        if (containsKeyword(text) || containsKeyword(desc)) return true;
        String id = normalizeId(viewId);
        return isNextStyleId(id);
    }

    public static List<Candidate> rank(List<Candidate> all) {
        List<Candidate> usable = new ArrayList<>();
        if (all == null) return usable;
        for (Candidate c : all) {
            if (score(c)) usable.add(c);
        }
        Collections.sort(usable, new Comparator<Candidate>() {
            @Override
            public int compare(Candidate a, Candidate b) {
                int s = Double.compare(b.score, a.score);
                if (s != 0) return s;
                // 同分时优先靠下的按钮（下一题通常在底部操作栏）
                int y = Integer.compare(b.clickTop + b.clickBottom, a.clickTop + a.clickBottom);
                if (y != 0) return y;
                int w = Integer.compare(a.windowIndex, b.windowIndex);
                if (w != 0) return w;
                return Integer.compare(a.nodeIndex, b.nodeIndex);
            }
        });
        return usable;
    }

    /** 给单个候选打分；不可用时分数为负且返回 false。 */
    public static boolean score(Candidate c) {
        c.score = -1000d;
        c.matchedKeyword = "";
        if (c == null || !c.enabled) return false;

        int clickW = c.clickRight - c.clickLeft;
        int clickH = c.clickBottom - c.clickTop;
        if (clickW < 12 || clickH < 10) return false;

        // 点击目标必须在屏幕可见范围内，且在屏幕内有实际可点的区域。
        int visL = Math.max(c.clickLeft, 0);
        int visT = Math.max(c.clickTop, 0);
        int visR = Math.min(c.clickRight, c.screenW);
        int visB = Math.min(c.clickBottom, c.screenH);
        if (visR - visL < 12 || visB - visT < 10) return false;

        // 整块列表 / 根容器可点不算，避免把列表项或页面当按钮点。
        boolean huge = clickH > c.screenH * 0.42f
                || (clickW > c.screenW * 0.96f && clickH > c.screenH * 0.24f);
        if (huge) return false;

        String text = compact(c.text);
        String desc = compact(c.desc);
        String combined = text + " " + desc;

        // 明确是「上一题 / 上一步 / 返回」之类的不点，哪怕它同时包含别的字。
        for (String bad : BLOCK_WORDS) {
            if (combined.contains(bad)) return false;
        }

        double base = 0d;
        String hit = "";
        boolean fromDesc = false;
        double bonus = 0d;

        if (!text.isEmpty()) {
            Match m = bestMatch(text);
            if (m != null) {
                base = m.base;
                hit = m.keyword;
                bonus = m.bonus;
            }
        }
        if (base <= 0d && !desc.isEmpty()) {
            Match m = bestMatch(desc);
            if (m != null) {
                base = m.base;
                hit = m.keyword;
                bonus = m.bonus;
                fromDesc = true;
            }
        }

        String id = normalizeId(c.viewId);
        boolean idNext = isNextStyleId(id);
        if (base <= 0d && idNext) {
            base = 80d;
            hit = "viewId:" + id;
            bonus = 0d;
        }
        if (base <= 0d) return false;

        String cls = c.className.toLowerCase(Locale.ROOT);
        boolean buttonClass = cls.contains("button");
        // 有些 WebView / 自定义画布按钮 AccessibilityNodeInfo 的 clickable=false，class 也只是 View，
        // 但文字就是「下一题」。这类节点值得作为手势兜底候选；普通题干里出现「下一题」三个字
        // （没有精确命中、也没有 id）仍会被拒绝，避免点正文。
        boolean strictNextLabel = false;
        Match tm = text.isEmpty() ? null : bestMatch(text);
        if (tm != null && tm.base >= 91d && tm.bonus >= 12d) strictNextLabel = true;
        if (!strictNextLabel && !desc.isEmpty()) {
            Match dm = bestMatch(desc);
            if (dm != null && dm.base >= 91d && dm.bonus >= 12d) strictNextLabel = true;
        }
        boolean gestureOnly = !c.clickable && !c.hasClickableAncestor && !buttonClass
                && (strictNextLabel || idNext);
        boolean reallyClickable = c.clickable || c.hasClickableAncestor || buttonClass || gestureOnly;
        if (!reallyClickable) return false;

        // 命中文字太长通常是题干/说明，不是按钮；id 命中时放宽。
        if (!idNext && text.length() > 42) return false;
        if (fromDesc && desc.length() > 48 && !idNext) return false;

        double s = base + bonus;
        if (fromDesc) s -= 4d;
        if (idNext) s += 24d;
        if (c.clickable) s += 8d;
        else if (c.hasClickableAncestor) s += 5d;
        if (cls.contains("button")) s += 7d;
        if (gestureOnly) s -= 12d;
        if (cls.contains("checkbox") || cls.contains("switch") || cls.contains("edittext")) s -= 50d;
        if (c.windowActive) s += 8d;
        else if (c.windowFocused) s += 4d;

        float cy = (c.clickTop + c.clickBottom) / 2f;
        float cx = (c.clickLeft + c.clickRight) / 2f;
        float yn = cy / c.screenH;
        float xn = cx / c.screenW;
        if (yn > 0.72f) s += 18d;
        else if (yn > 0.55f) s += 10d;
        else if (yn > 0.40f) s += 2d;
        else s -= 10d;
        if (xn > 0.55f) s += 6d;
        else if (xn < 0.25f) s -= 4d;

        // 常见按钮高度约 36~64dp；按屏幕比例给一点形状分，不硬性过滤。
        float hn = clickH / (float) c.screenH;
        if (hn >= 0.028f && hn <= 0.12f) s += 4d;
        // 极小的纯文字链接优先度略低
        if (clickH < c.screenH * 0.025f) s -= 6d;

        c.score = s;
        c.matchedKeyword = hit;
        return true;
    }

    private static final class Match {
        final String keyword;
        final double base;
        final double bonus;

        Match(String keyword, double base, double bonus) {
            this.keyword = keyword;
            this.base = base;
            this.bonus = bonus;
        }
    }

    /** 在已经 compact（去空白、转小写）的文本里找最佳关键词。 */
    private static Match bestMatch(String compactText) {
        Match best = null;
        for (Object[] row : KEYWORDS) {
            String kw = (String) row[0];
            double base = (Double) row[1];
            if (!containsKeywordInCompact(compactText, kw)) continue;
            double bonus = 0d;
            if (compactText.equals(kw)) {
                bonus = 32d;
            } else if (compactText.startsWith(kw) || compactText.endsWith(kw)) {
                bonus = 12d;
            }
            if (best == null || base + bonus > best.base + best.bonus) {
                best = new Match(kw, base, bonus);
            }
        }
        return best;
    }

    private static boolean containsKeyword(String raw) {
        if (raw == null || raw.isEmpty()) return false;
        String c = compact(raw);
        return !c.isEmpty() && bestMatch(c) != null;
    }

    private static boolean containsKeywordInCompact(String c, String kw) {
        if (kw.equals("next")) {
            // 英文 next 要按单词边界，别把 context / nextgen 里的片段当按钮。
            return hasAsciiWord(c, "next");
        }
        if (kw.equals("nextquestion")) return c.contains("nextquestion");
        if (kw.equals("continue")) return hasAsciiWord(c, "continue");
        if (kw.equals("previous") || kw.equals("prev")) return hasAsciiWord(c, kw);
        return c.contains(kw);
    }

    private static boolean hasAsciiWord(String c, String word) {
        int from = 0;
        while (true) {
            int i = c.indexOf(word, from);
            if (i < 0) return false;
            boolean leftOk = i == 0 || !isAsciiLetter(c.charAt(i - 1));
            int end = i + word.length();
            boolean rightOk = end >= c.length() || !isAsciiLetter(c.charAt(end));
            if (leftOk && rightOk) return true;
            from = i + 1;
        }
    }

    private static boolean isAsciiLetter(char ch) {
        return (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z');
    }

    /** 去空白、全角转半角、英文转小写。中文和英文紧挨着时也能匹配。 */
    public static String compact(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\u3000' || Character.isWhitespace(ch) || ch == '\u200b' || ch == '\u200c'
                    || ch == '\u200d' || ch == '\ufeff') continue;
            if (ch >= 'Ａ' && ch <= 'Ｚ') ch = (char) (ch - 'Ａ' + 'a');
            else if (ch >= 'ａ' && ch <= 'ｚ') ch = (char) (ch - 'ａ' + 'a');
            else if (ch >= 'A' && ch <= 'Z') ch = (char) (ch - 'A' + 'a');
            // 常见分隔符统一成空格，便于英文单词边界判断
            if (ch == '_' || ch == '-' || ch == '/' || ch == ':' || ch == '：' || ch == '|'
                    || ch == '·' || ch == '（' || ch == '）' || ch == '(' || ch == ')'
                    || ch == '[' || ch == ']' || ch == '【' || ch == '】') {
                if (out.length() == 0 || out.charAt(out.length() - 1) != ' ') out.append(' ');
            } else {
                out.append(ch);
            }
        }
        return out.toString().trim();
    }

    private static String normalizeId(String id) {
        if (id == null) return "";
        int slash = id.lastIndexOf('/');
        String s = slash >= 0 ? id.substring(slash + 1) : id;
        return s.toLowerCase(Locale.ROOT).replace('-', '_');
    }

    private static boolean isNextStyleId(String id) {
        if (id.isEmpty()) return false;
        if (id.contains("prev") || id.contains("back") || id.contains("last")) return false;
        // 常见：next / next_question / btn_next / nextQuestion / iv_next_btn / nextpage
        if (id.equals("next") || id.equals("nextbtn") || id.equals("nextbutton")
                || id.equals("nextquestion") || id.equals("nextpage")) return true;
        String[] parts = id.split("[_\\s]+");
        for (String p : parts) {
            if (p.equals("next") || p.startsWith("next") || p.endsWith("next")) return true;
        }
        return id.contains("nextquestion") || id.contains("next_page") || id.contains("nextpage");
    }
}
