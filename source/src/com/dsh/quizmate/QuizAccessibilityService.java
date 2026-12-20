package com.dsh.quizmate;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Path;
import android.graphics.Rect;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

/**
 * 读屏与操作的总入口。
 * v1.9 重点：fillBlock() 能把答案真正写进输入框（ACTION_SET_TEXT 为主，聚焦/粘贴为兜底）。
 */
public class QuizAccessibilityService extends AccessibilityService {

    public interface ScreenListener {
        void onScreenSettled();
    }

    private static volatile QuizAccessibilityService instance;
    private volatile ScreenListener screenListener;
    private volatile long lastEventAt;
    private volatile String lastEventKey = "";

    public static QuizAccessibilityService getInstance() { return instance; }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        QuizEngine.get().setAccessibilityReady(true);
    }

    @Override
    public void onDestroy() {
        instance = null;
        QuizEngine.get().setAccessibilityReady(false);
        super.onDestroy();
    }

    @Override
    public void onInterrupt() { }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        int type = event.getEventType();
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && type != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                && type != AccessibilityEvent.TYPE_VIEW_SCROLLED) return;
        CharSequence pkg = event.getPackageName();
        if (pkg == null) return;
        if (getPackageName().contentEquals(pkg)) return;
        lastEventAt = System.currentTimeMillis();
        lastEventKey = pkg.toString() + "#" + type;
        ScreenListener l = screenListener;
        if (l != null) l.onScreenSettled();
    }

    public void setScreenListener(ScreenListener l) { this.screenListener = l; }

    public long lastEventAt() { return lastEventAt; }

    public String lastEventKey() { return lastEventKey; }

    /** 通知栏展开 / 收起动画期间，active root 可能暂时是 SystemUI；此时取题要稍等它退回桌面。 */
    public boolean isSystemUiActive() {
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) return false;
            CharSequence pkg = root.getPackageName();
            return pkg != null && "com.android.systemui".contentEquals(pkg);
        } catch (Throwable t) {
            return false;
        }
    }

    /** 诊断用：当前 active root 的包名。 */
    public String activeRootPackage() {
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) return "";
            CharSequence pkg = root.getPackageName();
            return pkg == null ? "" : pkg.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    /** 通知栏按钮触发后由无障碍服务主动收起通知栏，避免把通知栏当题目读。 */
    public boolean dismissNotificationShade() {
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                // AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE
                return performGlobalAction(15);
            }
            // Android 8~11 没有专门的收起动作；只在 SystemUI 确实占据 active root 时按返回收起。
            return performGlobalAction(GLOBAL_ACTION_BACK);
        } catch (Throwable t) {
            return false;
        }
    }

    // ------------------------------------------------------------------ 采集

    public ScreenReader.Snapshot snapshot() {
        long t0 = System.currentTimeMillis();
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || isSelfRoot(root)) {
            // 个别系统在输入法 / 自己的悬浮窗获得焦点时会把 active root 指到别处，退回到目标应用窗口。
            List<RootEntry> roots = pageRoots();
            if (!roots.isEmpty()) root = roots.get(0).root;
        }
        long t1 = System.currentTimeMillis();
        ScreenReader.Snapshot s = ScreenReader.collect(root, getPackageName());
        long t2 = System.currentTimeMillis();
        android.util.Log.i("QuizMate", "snapshot root=" + (t1 - t0) + "ms collect=" + (t2 - t1)
                + "ms n=" + (s == null ? -1 : s.blocks.size()));
        return s;
    }

    /** 找到 scrollable 的节点（用于翻页采集）。 */
    private AccessibilityNodeInfo scrollableNode() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return null;
        List<AccessibilityNodeInfo> queue = new ArrayList<>();
        queue.add(root);
        int guard = 0;
        while (!queue.isEmpty() && guard++ < 2000) {
            AccessibilityNodeInfo n = queue.remove(0);
            if (n == null) continue;
            if (n.isScrollable()) return n;
            int c = n.getChildCount();
            for (int i = 0; i < c; i++) {
                AccessibilityNodeInfo ch = n.getChild(i);
                if (ch != null) queue.add(ch);
            }
        }
        return null;
    }

    public boolean canScroll() { return scrollableNode() != null; }

    public boolean scrollStep(boolean forward) {
        AccessibilityNodeInfo n = scrollableNode();
        if (n == null) return false;
        return n.performAction(forward
                ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
    }

    public void scrollToTop() {
        for (int i = 0; i < 12; i++) {
            if (!scrollStep(false)) break;
            sleep(60);
        }
    }

    /** 向上滚到顶后逐屏下滚，合并文本（只用于让模型看全题干）。 */
    public List<ScreenBlock> collectWholePage() {
        List<ScreenBlock> merged = new ArrayList<>();
        HashSet<String> seen = new HashSet<>();
        scrollToTop();
        sleep(120);
        for (int page = 0; page < 6; page++) {
            ScreenReader.Snapshot snap = snapshot();
            boolean added = false;
            for (ScreenBlock b : snap.blocks) {
                String key = b.text;
                if (key == null || key.trim().isEmpty()) continue;
                if (seen.add(key)) {
                    merged.add(b);
                    added = true;
                }
            }
            if (!canScroll()) break;
            if (!added && page > 0) break;
            if (!scrollStep(true)) break;
            sleep(260);
        }
        scrollToTop();
        return merged;
    }

    // ------------------------------------------------------------------ 点击

    public boolean tapCenter(Rect rect) {
        return tapCenterSync(rect, 900);
    }

    /** 同步等待手势派发结果：true 表示系统确认手势已执行（不代表目标页面一定响应）。 */
    public boolean tapCenterSync(Rect rect, long timeoutMs) {
        if (rect == null) return false;
        DisplayMetrics dm = getResources().getDisplayMetrics();
        float x = Math.max(1f, Math.min(dm.widthPixels - 1f, rect.exactCenterX()));
        float y = Math.max(1f, Math.min(dm.heightPixels - 1f, rect.exactCenterY()));
        Path p = new Path();
        p.moveTo(x, y);
        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(p, 0, 60);
        GestureDescription gd = new GestureDescription.Builder().addStroke(stroke).build();
        final CountDownLatch latch = new CountDownLatch(1);
        final boolean[] ok = new boolean[]{false};
        GestureResultCallback cb = new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription gestureDescription) {
                ok[0] = true;
                latch.countDown();
            }

            @Override
            public void onCancelled(GestureDescription gestureDescription) {
                ok[0] = false;
                latch.countDown();
            }
        };
        try {
            if (!dispatchGesture(gd, cb, null)) return false;
            return latch.await(Math.max(200L, timeoutMs), TimeUnit.MILLISECONDS) && ok[0];
        } catch (Throwable t) {
            return false;
        }
    }

    /** 点击某一块：优先 ACTION_CLICK（含祖先可点），否则手势点中心。 */
    public boolean clickBlock(ScreenBlock b) {
        if (b == null) return false;
        android.util.Log.i("QuizMate", "clickBlock enter text=" + (b.text == null ? "" : b.text));
        ScreenReader.Snapshot snap = snapshot();
        AccessibilityNodeInfo node = matchNode(snap, b);
        if (node != null) {
            AccessibilityNodeInfo clickable = node;
            int guard = 0;
            while (clickable != null && !clickable.isClickable() && guard++ < 8) {
                clickable = clickable.getParent();
            }
            if (clickable != null && clickable.isClickable()) {
                if (clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
            }
            Rect nr = new Rect();
            node.getBoundsInScreen(nr);
            if (nr.width() > 0 && nr.height() > 0) return tapCenter(nr);
        }
        return tapCenter(b.rect);
    }

    /** 节点上的可见文字（text + contentDescription）。 */
    private static String textOf(AccessibilityNodeInfo n) {
        CharSequence t = n.getText();
        String s = t == null ? "" : t.toString().trim();
        if (s.isEmpty()) {
            CharSequence d = n.getContentDescription();
            if (d != null) s = d.toString().trim();
        }
        return s;
    }

    /**
     * 按文本找节点并点它（例如「下一题」）。
     *
     * 不再依赖 findAccessibilityNodeInfosByText —— 它在 WebView 混合页面上经常漏，
     * 改成自己遍历整棵树比对 text/contentDescription，ACTION_CLICK 失败就用无障碍手势点中心。
     */
    public boolean clickByText(String keyword) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || keyword == null || keyword.isEmpty()) return false;
        java.util.ArrayDeque<AccessibilityNodeInfo> q = new java.util.ArrayDeque<>();
        q.addLast(root);
        Rect r = new Rect();
        int guard = 0;
        while (!q.isEmpty() && guard++ < 3000) {
            AccessibilityNodeInfo n = q.removeLast();
            if (n == null) continue;
            String s = textOf(n);
            if (!s.isEmpty() && s.contains(keyword)) {
                AccessibilityNodeInfo c = n;
                int up = 0;
                while (c != null && !c.isClickable() && up++ < 8) c = c.getParent();
                if (c != null && c.isClickable()
                        && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    android.util.Log.i("QuizMate", "clickByText hit(click) " + keyword + " -> " + s);
                    return true;
                }
                n.getBoundsInScreen(r);
                if (r.width() > 0 && r.height() > 0) {
                    android.util.Log.i("QuizMate", "clickByText hit(gesture) " + keyword
                            + " -> " + s + " @" + r);
                    if (tapCenter(r)) return true;
                }
            }
            int cnt = n.getChildCount();
            for (int i = 0; i < cnt; i++) {
                AccessibilityNodeInfo ch = n.getChild(i);
                if (ch != null) q.addLast(ch);
            }
        }
        android.util.Log.i("QuizMate", "clickByText miss " + keyword);
        return false;
    }

    // ------------------------------------------------------------------ 下一题（多窗口 + 评分 + 校验）

    public static final class NextTarget {
        public final NextButtonMatcher.Candidate candidate;
        public final AccessibilityNodeInfo clickNode;
        public final AccessibilityNodeInfo textNode;
        public final Rect clickRect;

        NextTarget(NextButtonMatcher.Candidate candidate, AccessibilityNodeInfo clickNode,
                   AccessibilityNodeInfo textNode, Rect clickRect) {
            this.candidate = candidate;
            this.clickNode = clickNode;
            this.textNode = textNode;
            this.clickRect = clickRect;
        }
    }

    private static final class RootEntry {
        final AccessibilityNodeInfo root;
        final int order;
        final boolean active;
        final boolean focused;

        RootEntry(AccessibilityNodeInfo root, int order, boolean active, boolean focused) {
            this.root = root;
            this.order = order;
            this.active = active;
            this.focused = focused;
        }
    }

    private static final class NodeRef {
        final AccessibilityNodeInfo clickNode;
        final AccessibilityNodeInfo textNode;
        final Rect clickRect;

        NodeRef(AccessibilityNodeInfo clickNode, AccessibilityNodeInfo textNode, Rect clickRect) {
            this.clickNode = clickNode;
            this.textNode = textNode;
            this.clickRect = clickRect;
        }
    }

    private boolean isSelfRoot(AccessibilityNodeInfo root) {
        if (root == null) return false;
        CharSequence pkg = root.getPackageName();
        return pkg != null && getPackageName().contentEquals(pkg);
    }

    private boolean isSystemUiRoot(AccessibilityNodeInfo root) {
        if (root == null) return false;
        CharSequence pkg = root.getPackageName();
        return pkg != null && "com.android.systemui".contentEquals(pkg);
    }

    /**
     * 收集当前屏幕上属于目标应用的窗口根节点。按 active/focused 优先，自己的悬浮窗与输入法排除。
     * 比只看 getRootInActiveWindow() 更抗 OEM 在焦点切换时把 active root 指向系统窗口。
     */
    private List<RootEntry> pageRoots() {
        List<RootEntry> raw = new ArrayList<>();
        HashSet<Integer> seenWindows = new HashSet<>();
        try {
            List<AccessibilityWindowInfo> wins = getWindows();
            if (wins != null) {
                int order = 0;
                for (AccessibilityWindowInfo w : wins) {
                    if (w == null) continue;
                    if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                    if (!seenWindows.add(w.getId())) continue;
                    AccessibilityNodeInfo r = null;
                    try { r = w.getRoot(); } catch (Throwable ignore) { }
                    if (r == null || isSelfRoot(r) || isSystemUiRoot(r)) continue;
                    raw.add(new RootEntry(r, order++, w.isActive(), w.isFocused()));
                }
            }
        } catch (Throwable ignore) { }
        if (raw.isEmpty()) {
            try {
                AccessibilityNodeInfo r = getRootInActiveWindow();
                if (r != null && !isSelfRoot(r) && !isSystemUiRoot(r)) raw.add(new RootEntry(r, 0, true, true));
            } catch (Throwable ignore) { }
        }
        Collections.sort(raw, new Comparator<RootEntry>() {
            @Override
            public int compare(RootEntry a, RootEntry b) {
                if (a.active != b.active) return a.active ? -1 : 1;
                if (a.focused != b.focused) return a.focused ? -1 : 1;
                return Integer.compare(a.order, b.order);
            }
        });
        return raw;
    }

    /** 当前题面文本的轻量指纹，用于确认「下一题」点击后页面真的发生了变化。 */
    public int pageSignature() {
        int h = 17;
        int total = 0;
        for (RootEntry re : pageRoots()) {
            ScreenReader.Snapshot snap = ScreenReader.collect(re.root, getPackageName());
            for (ScreenBlock b : snap.blocks) {
                String t = b.editable ? "[输入框]" + (b.text == null ? "" : b.text) : (b.text == null ? "" : b.text);
                t = t.trim();
                if (t.isEmpty()) continue;
                for (int i = 0; i < t.length(); i++) h = 31 * h + t.charAt(i);
                total++;
                if (total >= 160) break;
            }
            if (total >= 160) break;
        }
        return h * 31 + total;
    }

    /** 某个可点控件（或其容器）的全部文字，处理「下一」「题」被拆成两个子控件的情况。 */
    private String subtreeText(AccessibilityNodeInfo node, int maxChars) {
        if (node == null) return "";
        StringBuilder sb = new StringBuilder();
        ArrayList<AccessibilityNodeInfo> stack = new ArrayList<>();
        stack.add(node);
        int guard = 0;
        while (!stack.isEmpty() && guard++ < 40 && sb.length() < maxChars) {
            AccessibilityNodeInfo n = stack.remove(stack.size() - 1);
            if (n == null) continue;
            CharSequence t = n.getText();
            if (t != null) sb.append(t.toString().trim());
            CharSequence d = n.getContentDescription();
            if (d != null) sb.append(d.toString().trim());
            int cc = n.getChildCount();
            for (int i = cc - 1; i >= 0 && i < 24; i--) {
                AccessibilityNodeInfo ch = n.getChild(i);
                if (ch != null) stack.add(ch);
            }
        }
        return sb.length() > maxChars ? sb.substring(0, maxChars) : sb.toString();
    }

    /** 遍历所有应用窗口，按评分返回可尝试的下一题按钮（已过滤 disabled、过大容器和上一题）。 */
    public List<NextTarget> findNextTargets() {
        List<NextButtonMatcher.Candidate> metas = new ArrayList<>();
        List<NodeRef> refs = new ArrayList<>();
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int sw = dm.widthPixels;
        int sh = dm.heightPixels;
        for (RootEntry re : pageRoots()) {
            ArrayList<AccessibilityNodeInfo> stack = new ArrayList<>();
            stack.add(re.root);
            int visited = 0;
            int nodeIndex = 0;
            while (!stack.isEmpty() && visited++ < 3500) {
                AccessibilityNodeInfo node = stack.remove(stack.size() - 1);
                if (node == null) continue;
                int ni = nodeIndex++;
                String text = textOf(node);
                String desc = "";
                try {
                    CharSequence d = node.getContentDescription();
                    desc = d == null ? "" : d.toString().trim();
                } catch (Throwable ignore) { }
                String vid = "";
                try { vid = node.getViewIdResourceName(); } catch (Throwable ignore) { }
                if (vid == null) vid = "";
                String cls = "";
                try {
                    CharSequence c = node.getClassName();
                    cls = c == null ? "" : c.toString();
                } catch (Throwable ignore) { }

                boolean quick = NextButtonMatcher.mightBeNext(text, desc, vid);
                if (!quick) {
                    int cc = node.getChildCount();
                    if (cc > 0 && cc < 24 && (node.isClickable()
                            || cls.toLowerCase(Locale.ROOT).contains("button"))) {
                        String agg = subtreeText(node, 72);
                        if (NextButtonMatcher.mightBeNext(agg, desc, vid)) {
                            text = agg;
                            quick = true;
                        }
                    }
                }

                if (quick) {
                    try {
                        AccessibilityNodeInfo clickNode = null;
                        AccessibilityNodeInfo cur = node;
                        int up = 0;
                        while (cur != null && up++ < 8) {
                            if (cur.isClickable()) {
                                clickNode = cur;
                                break;
                            }
                            AccessibilityNodeInfo p = cur.getParent();
                            if (p == null) break;
                            cur = p;
                        }
                        boolean realClickable = clickNode != null;
                        if (clickNode == null && cls.toLowerCase(Locale.ROOT).contains("button")) {
                            clickNode = node;
                        }
                        boolean enabled = node.isEnabled() && (clickNode == null || clickNode.isEnabled());
                        Rect nr = new Rect();
                        node.getBoundsInScreen(nr);
                        Rect cr = new Rect();
                        if (clickNode != null) clickNode.getBoundsInScreen(cr);
                        else cr.set(nr);

                        String idChain = vid;
                        if (clickNode != null && clickNode != node) {
                            String cid = "";
                            try { cid = clickNode.getViewIdResourceName(); } catch (Throwable ignore) { }
                            if (cid != null && !cid.isEmpty() && !cid.equals(vid)) {
                                idChain = vid.isEmpty() ? cid : vid + " " + cid;
                            }
                        }
                        NextButtonMatcher.Candidate cand = new NextButtonMatcher.Candidate(
                                text, desc, idChain, cls,
                                node.isClickable(), realClickable && clickNode != node, enabled,
                                re.active, re.focused,
                                nr.left, nr.top, nr.right, nr.bottom,
                                cr.left, cr.top, cr.right, cr.bottom,
                                sw, sh, re.order, ni);
                        metas.add(cand);
                        refs.add(new NodeRef(clickNode, node, new Rect(cr)));
                    } catch (Throwable ignore) { }
                }

                int cnt = 0;
                try { cnt = node.getChildCount(); } catch (Throwable ignore) { }
                for (int i = cnt - 1; i >= 0 && i < 120; i--) {
                    try {
                        AccessibilityNodeInfo ch = node.getChild(i);
                        if (ch != null) stack.add(ch);
                    } catch (Throwable ignore) { }
                }
            }
        }

        List<NextButtonMatcher.Candidate> ranked = NextButtonMatcher.rank(metas);
        List<NextTarget> out = new ArrayList<>();
        for (NextButtonMatcher.Candidate c : ranked) {
            int idx = metas.indexOf(c);
            if (idx < 0 || idx >= refs.size()) continue;
            NodeRef ref = refs.get(idx);
            boolean dup = false;
            for (NextTarget t : out) {
                if (t.candidate.windowIndex == c.windowIndex
                        && Math.abs(t.clickRect.left - ref.clickRect.left) <= 12
                        && Math.abs(t.clickRect.top - ref.clickRect.top) <= 12
                        && Math.abs(t.clickRect.right - ref.clickRect.right) <= 12
                        && Math.abs(t.clickRect.bottom - ref.clickRect.bottom) <= 12) {
                    dup = true;
                    break;
                }
            }
            if (dup) continue;
            out.add(new NextTarget(c, ref.clickNode, ref.textNode, ref.clickRect));
            if (out.size() >= 5) break;
        }
        StringBuilder dbg = new StringBuilder("findNextTargets roots=").append(pageRoots().size())
                .append(" raw=").append(metas.size()).append(" usable=").append(out.size());
        for (NextTarget t : out) {
            dbg.append(" [").append(String.format(Locale.ROOT, "%.1f", t.candidate.score))
                    .append(" ").append(t.candidate.matchedKeyword).append(" '")
                    .append(t.candidate.text).append("' ").append(t.clickRect.toShortString()).append("]");
        }
        android.util.Log.i("QuizMate", dbg.toString());
        return out;
    }

    /** 优先走无障碍 ACTION_CLICK（不受悬浮窗遮挡影响）。 */
    public boolean performTargetClick(NextTarget target) {
        if (target == null || target.clickNode == null) return false;
        try {
            AccessibilityNodeInfo n = target.clickNode;
            if (n.isClickable() && n.isEnabled()) {
                return n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            }
        } catch (Throwable ignore) { }
        return false;
    }

    // ------------------------------------------------------------------ 填空

    /**
     * 把文本写进输入框。返回是否成功。
     * 顺序：直接 SET_TEXT → 聚焦后 SET_TEXT → 点一下再 SET_TEXT → 剪贴板粘贴。
     */
    public boolean fillBlock(ScreenBlock b, String value) {
        if (b == null || value == null) return false;
        String v = value.trim();
        if (v.isEmpty()) return false;

        ScreenReader.Snapshot snap = snapshot();
        AccessibilityNodeInfo node = matchNode(snap, b);

        if (node != null) {
            if (setText(node, v)) return true;
            node.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
            sleep(60);
            if (setText(node, v)) return true;
        }

        // 点一下让它真正获得焦点，再重新取节点
        Rect target = b.rect;
        if (node != null) {
            Rect nr = new Rect();
            node.getBoundsInScreen(nr);
            if (nr.width() > 0) target = nr;
        }
        tapCenter(target);
        sleep(280);

        ScreenReader.Snapshot snap2 = snapshot();
        AccessibilityNodeInfo node2 = matchNode(snap2, b);
        if (node2 == null) node2 = focusInSnap(snap2);
        if (node2 != null) {
            node2.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
            if (setText(node2, v)) return true;
            // 先清空再粘贴
            setText(node2, "");
            if (setClipboard(v) && node2.performAction(AccessibilityNodeInfo.ACTION_PASTE)) {
                sleep(60);
                return true;
            }
        }
        return false;
    }

    private boolean setText(AccessibilityNodeInfo node, String v) {
        if (node == null) return false;
        try {
            Bundle args = new Bundle();
            args.putCharSequence(
                    AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, v);
            return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
        } catch (Throwable t) {
            return false;
        }
    }

    private boolean setClipboard(String text) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null) return false;
            cm.setPrimaryClip(ClipData.newPlainText("quizmate", text));
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private AccessibilityNodeInfo matchNode(ScreenReader.Snapshot snap, ScreenBlock b) {
        if (snap == null) return null;
        // 先按可输入 + 矩形位置匹配
        for (int i = 0; i < snap.blocks.size(); i++) {
            ScreenBlock x = snap.blocks.get(i);
            if (!x.editable) continue;
            if (Math.abs(x.rect.left - b.rect.left) <= 10
                    && Math.abs(x.rect.top - b.rect.top) <= 10
                    && Math.abs(x.rect.right - b.rect.right) <= 10) {
                return snap.nodes.get(i);
            }
        }
        // 再按文本精确匹配
        for (int i = 0; i < snap.blocks.size(); i++) {
            ScreenBlock x = snap.blocks.get(i);
            if (b.editable && !x.editable) continue;
            if (x.text != null && x.text.equals(b.text)) return snap.nodes.get(i);
        }
        return null;
    }

    /** 当前获得焦点的输入框。 */
    private AccessibilityNodeInfo focusInSnap(ScreenReader.Snapshot snap) {
        if (snap == null) return null;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return null;
        AccessibilityNodeInfo focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (focused != null) return focused;
        for (int i = 0; i < snap.blocks.size(); i++) {
            if (snap.blocks.get(i).editable) return snap.nodes.get(i);
        }
        return null;
    }

    /** 当前屏幕上所有输入框，按从上到下排序。 */
    public List<ScreenBlock> editableBlocks() {
        return snapshot().editableBlocks();
    }

    // ------------------------------------------------------------------ 截图

    /** API 30+ 才有；失败返回 null。 */
    public Bitmap captureScreenshotSync() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null;
        final CountDownLatch latch = new CountDownLatch(1);
        final Bitmap[] holder = new Bitmap[1];
        try {
            Executor ex = getMainExecutor();
            takeScreenshot(Display.DEFAULT_DISPLAY, ex,
                    new TakeScreenshotCallback() {
                        @Override
                        public void onSuccess(ScreenshotResult result) {
                            try {
                                HardwareBuffer hb = result.getHardwareBuffer();
                                Bitmap hw = Bitmap.wrapHardwareBuffer(hb, result.getColorSpace());
                                if (hw != null) {
                                    holder[0] = hw.copy(Bitmap.Config.ARGB_8888, false);
                                }
                                if (hw != null) hw.recycle();
                                if (hb != null) hb.close();
                            } catch (Throwable t) {
                                holder[0] = null;
                            } finally {
                                latch.countDown();
                            }
                        }

                        @Override
                        public void onFailure(int errorCode) {
                            holder[0] = null;
                            latch.countDown();
                        }
                    });
            if (!latch.await(3, TimeUnit.SECONDS)) return null;
        } catch (Throwable t) {
            return null;
        }
        return holder[0];
    }

    /** 全屏截图后裁掉上下空白，缩小体积。 */
    public static Bitmap cropToContent(Bitmap src) {
        if (src == null) return null;
        int w = src.getWidth(), h = src.getHeight();
        if (w <= 0 || h <= 0) return null;
        int step = Math.max(1, h / 400);
        int top = -1, bottom = -1;
        // 找第一行和最后一行「不是纯色」的位置
        for (int y = 0; y < h; y += step) {
            if (!isBlankRow(src, y, step)) { top = y; break; }
        }
        for (int y = h - 1; y >= 0; y -= step) {
            if (!isBlankRow(src, y, step)) { bottom = y; break; }
        }
        if (top < 0 || bottom <= top) return src;
        top = Math.max(0, top - 12);
        bottom = Math.min(h - 1, bottom + 12);
        try {
            return Bitmap.createBitmap(src, 0, top, w, bottom - top + 1);
        } catch (Throwable t) {
            return src;
        }
    }

    private static boolean isBlankRow(Bitmap b, int y, int stepX) {
        int first = b.getPixel(0, y);
        int w = b.getWidth();
        for (int x = stepX; x < w; x += stepX) {
            if (b.getPixel(x, y) != first) return false;
        }
        return true;
    }

    private void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignore) { }
    }
}
