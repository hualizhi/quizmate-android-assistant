package com.dsh.quizmate;

import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

/**
 * 从无障碍节点树里抽取「可读文本块」。
 * v1.9：同时标记可输入框（EditText / isEditable），填空题靠它定位。
 */
public final class ScreenReader {

    /** 一次采集的结果：块列表与对应节点严格同序，方便随后直接操作。 */
    public static final class Snapshot {
        public final List<ScreenBlock> blocks;
        public final List<AccessibilityNodeInfo> nodes;

        Snapshot(List<ScreenBlock> b, List<AccessibilityNodeInfo> n) {
            this.blocks = b;
            this.nodes = n;
        }

        public List<ScreenBlock> editableBlocks() {
            List<ScreenBlock> out = new ArrayList<>();
            for (ScreenBlock b : blocks) if (b.editable) out.add(b);
            return out;
        }

        public AccessibilityNodeInfo nodeOf(int index) {
            for (int i = 0; i < blocks.size(); i++) {
                if (blocks.get(i).index == index) return i < nodes.size() ? nodes.get(i) : null;
            }
            return null;
        }

        public ScreenBlock blockOf(int index) {
            for (ScreenBlock b : blocks) if (b.index == index) return b;
            return null;
        }
    }

    private ScreenReader() { }

    public static Snapshot collect(AccessibilityNodeInfo root, String selfPackage) {
        List<ScreenBlock> raw = new ArrayList<>(128);
        List<AccessibilityNodeInfo> rawNodes = new ArrayList<>(128);
        if (root == null) return new Snapshot(raw, rawNodes);

        ArrayDeque<AccessibilityNodeInfo> stack = new ArrayDeque<>();
        stack.addLast(root);
        Rect r = new Rect();
        HashSet<String> seen = new HashSet<>();
        int visited = 0;

        while (!stack.isEmpty() && visited < 3000) {
            AccessibilityNodeInfo node = stack.removeLast();
            visited++;
            if (node == null) continue;

            CharSequence pkg = node.getPackageName();
            // 跳过自己的悬浮窗，别把自己的界面喂给模型
            if (pkg != null && selfPackage != null && selfPackage.contentEquals(pkg)) continue;

            CharSequence text = node.getText();
            String t = text == null ? "" : text.toString().trim();
            if (t.isEmpty()) {
                CharSequence desc = node.getContentDescription();
                if (desc != null) t = desc.toString().trim();
            }

            boolean editable = node.isEditable();
            String cls = node.getClassName() == null ? "" : node.getClassName().toString();
            if (!editable && cls.contains("EditText")) editable = true;

            if (!t.isEmpty() || editable) {
                node.getBoundsInScreen(r);
                if (r.width() > 0 && r.height() > 0) {
                    String key = r.left + "," + r.top + "," + r.right + "," + r.bottom + "#" + t;
                    if (seen.add(key)) {
                        String vid = node.getViewIdResourceName();
                        raw.add(new ScreenBlock(raw.size(), t, new Rect(r),
                                node.isClickable(), editable, cls, vid == null ? "" : vid));
                        rawNodes.add(node);
                    }
                }
            }

            int n = node.getChildCount();
            for (int i = 0; i < n; i++) {
                AccessibilityNodeInfo c = node.getChild(i);
                if (c != null) stack.addLast(c);
            }
        }

        // 从上到下、从左到右，然后按顺序重排 index
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < raw.size(); i++) order.add(i);
        Collections.sort(order, new Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                ScreenBlock x = raw.get(a), y = raw.get(b);
                if (x.rect.top != y.rect.top) {
                    int d = x.rect.top - y.rect.top;
                    // 同一行容差 12px
                    if (Math.abs(d) > 12) return d;
                }
                return x.rect.left - y.rect.left;
            }
        });

        List<ScreenBlock> blocks = new ArrayList<>(raw.size());
        List<AccessibilityNodeInfo> nodes = new ArrayList<>(raw.size());
        for (int i = 0; i < order.size(); i++) {
            int src = order.get(i);
            ScreenBlock b = raw.get(src);
            blocks.add(new ScreenBlock(i, b.text, b.rect, b.clickable, b.editable, b.className, b.viewId));
            nodes.add(rawNodes.get(src));
        }
        return new Snapshot(blocks, nodes);
    }
}