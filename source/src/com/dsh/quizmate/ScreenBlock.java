package com.dsh.quizmate;

import android.graphics.Rect;

/**
 * 屏幕上的一块内容。v1.9 起区分可输入框，填空题靠它定位。
 */
public final class ScreenBlock {
    public final int index;
    public final String text;
    public final Rect rect;
    public final boolean clickable;
    public final boolean editable;
    public final String className;
    public final String viewId;

    public ScreenBlock(int index, String text, Rect rect, boolean clickable,
                       boolean editable, String className, String viewId) {
        this.index = index;
        this.text = text == null ? "" : text;
        this.rect = rect;
        this.clickable = clickable;
        this.editable = editable;
        this.className = className == null ? "" : className;
        this.viewId = viewId == null ? "" : viewId;
    }

    public Rect rect() { return rect; }
    public String text() { return text; }

    /** 给模型的紧凑表示：index|left,top|text（输入框带 [输入框] 标记） */
    public String toPromptLine() {
        String tag = editable ? "[输入框] " : "";
        String body = text;
        if (editable && (body == null || body.trim().isEmpty())) body = "(空)";
        return index + "|" + rect.left + "," + rect.top + "|" + tag + body;
    }

    public int centerX() { return (rect.left + rect.right) / 2; }
    public int centerY() { return (rect.top + rect.bottom) / 2; }
}