package com.dsh.quizmate;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * v2.2 统一设计系统「Porcelain & Vermilion」：暖白瓷纸底色 + 墨色文字 + 朱砂橙强调色。
 * 去掉此前的大面积青绿色，改用书页 / 索引卡般的暖色层次与细描边；所有页面、弹窗、悬浮窗共用。
 */
public final class Ui {

    public static final int BG = 0xFFF4EFE7;
    public static final int BG_BOTTOM = 0xFFEAE1D4;
    public static final int SURFACE = 0xFFFFFCF6;
    public static final int SURFACE_2 = 0xFFF8F1E7;
    public static final int SURFACE_3 = 0xFFEFE5D7;
    public static final int STROKE = 0xFFDDD0BF;
    public static final int STROKE_LIGHT = 0xFFC7B69E;
    public static final int TEXT = 0xFF1E1A17;
    public static final int DIM = 0xFF665C53;
    public static final int FAINT = 0xFF938676;
    public static final int ACCENT = 0xFFC94A2B;
    public static final int ACCENT_DEEP = 0xFF9A3412;
    public static final int ACCENT_INK = 0xFFFFF9F3;
    public static final int ACCENT_SOFT = 0xFFFBE5DC;
    public static final int GOLD = 0xFFB0731C;
    public static final int OK = 0xFF2563EB;
    public static final int BUSY = 0xFFB45309;
    public static final int ERR = 0xFFB42318;
    public static final int WHITE = 0xFFFFFFFF;
    public static final int INK = 0xFF1E1A17;

    public static final int W_REGULAR = 0;
    public static final int W_MEDIUM = 1;
    public static final int W_BOLD = 2;

    public static final int BTN_PRIMARY = 0;
    public static final int BTN_SECONDARY = 1;
    public static final int BTN_GHOST = 2;
    public static final int BTN_SOFT = 3;
    public static final int BTN_DANGER = 4;

    private Ui() { }

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    public static Typeface typeface(int weight) {
        if (weight == W_BOLD) return Typeface.create("sans-serif", Typeface.BOLD);
        if (weight == W_MEDIUM) return Typeface.create("sans-serif-medium", Typeface.NORMAL);
        return Typeface.create("sans-serif", Typeface.NORMAL);
    }

    public static GradientDrawable round(int color, Context c, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    public static GradientDrawable gradient(int[] colors, GradientDrawable.Orientation orientation,
                                            Context c, float radiusDp, float strokeDp, int strokeColor) {
        GradientDrawable g = new GradientDrawable(orientation, colors);
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(c, radiusDp));
        if (strokeDp > 0f) g.setStroke(dp(c, strokeDp), strokeColor);
        return g;
    }

    public static Drawable ripple(Drawable content, int color) {
        return new RippleDrawable(ColorStateList.valueOf(color), content, null);
    }

    public static Drawable cardBg(Context c) {
        return gradient(new int[]{0xFFFFFDF9, 0xFFF8F0E5}, GradientDrawable.Orientation.TL_BR,
                c, 22f, 1f, STROKE);
    }

    public static Drawable cardFlatBg(Context c) {
        GradientDrawable g = round(0xFFFFFCF7, c, 20f);
        g.setStroke(dp(c, 1f), STROKE);
        return g;
    }

    public static Drawable screenBg(Context c) {
        return gradient(new int[]{0xFFF8F3EC, 0xFFEDE4D6}, GradientDrawable.Orientation.TOP_BOTTOM, c, 0f, 0f, 0);
    }

    public static Drawable buttonBg(Context c, int style) {
        GradientDrawable g;
        int rippleColor;
        switch (style) {
            case BTN_PRIMARY:
                g = gradient(new int[]{0xFFE26A45, ACCENT}, GradientDrawable.Orientation.TL_BR,
                        c, 16f, 0f, 0);
                rippleColor = 0x44FFFFFF;
                break;
            case BTN_SOFT:
                g = round(0xFFFBE5DC, c, 14f);
                g.setStroke(dp(c, 1f), 0xFFE6B5A0);
                rippleColor = 0x33C94A2B;
                break;
            case BTN_DANGER:
                g = round(0xFFFCECE9, c, 14f);
                g.setStroke(dp(c, 1f), 0xFFE7AEA5);
                rippleColor = 0x33B42318;
                break;
            case BTN_GHOST:
                g = round(0x00000000, c, 14f);
                rippleColor = 0x221E1A17;
                break;
            case BTN_SECONDARY:
            default:
                g = round(0xFFF1E8DB, c, 14f);
                g.setStroke(dp(c, 1f), STROKE_LIGHT);
                rippleColor = 0x221E1A17;
                break;
        }
        return ripple(g, rippleColor);
    }

    public static TextView text(Context c, CharSequence value, float sp, int color, int weight) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(typeface(weight));
        t.setIncludeFontPadding(false);
        return t;
    }

    public static TextView button(Context c, CharSequence label, int style) {
        TextView t = text(c, label, 14.5f, style == BTN_PRIMARY ? ACCENT_INK : (style == BTN_DANGER ? ERR : TEXT),
                style == BTN_PRIMARY ? W_BOLD : W_MEDIUM);
        t.setGravity(Gravity.CENTER);
        t.setBackground(buttonBg(c, style));
        t.setClickable(true);
        t.setFocusable(true);
        t.setMinHeight(dp(c, 48));
        t.setPadding(dp(c, 14), dp(c, 11), dp(c, 14), dp(c, 11));
        return t;
    }

    public static TextView pill(Context c, CharSequence label, int textColor, int bgColor) {
        TextView t = text(c, label, 10.5f, textColor, W_MEDIUM);
        t.setGravity(Gravity.CENTER);
        GradientDrawable g = round(bgColor, c, 999f);
        t.setBackground(g);
        t.setPadding(dp(c, 9), dp(c, 4), dp(c, 9), dp(c, 4));
        return t;
    }

    public static View divider(Context c, int color) {
        View v = new View(c);
        v.setBackgroundColor(color);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 1))));
        return v;
    }

    public static View space(Context c, float hDp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(c, hDp)));
        return v;
    }

    public static LinearLayout vertical(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout horizontal(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static LinearLayout.LayoutParams wrapWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static LinearLayout.LayoutParams weight(float w) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w);
    }

    public static LinearLayout.LayoutParams matchWeight(float w) {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, w);
    }

    public static void margins(View v, int left, int top, int right, int bottom) {
        ViewGroup.LayoutParams p = v.getLayoutParams();
        if (p instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) p;
            lp.leftMargin = left;
            lp.topMargin = top;
            lp.rightMargin = right;
            lp.bottomMargin = bottom;
            v.setLayoutParams(lp);
        } else if (p instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) p;
            lp.leftMargin = left;
            lp.topMargin = top;
            lp.rightMargin = right;
            lp.bottomMargin = bottom;
            v.setLayoutParams(lp);
        }
    }

    public static void marginsDp(Context c, View v, float l, float t, float r, float b) {
        margins(v, dp(c, l), dp(c, t), dp(c, r), dp(c, b));
    }

    public static void paddingDp(Context c, View v, float l, float t, float r, float b) {
        v.setPadding(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
    }

    public static int alpha(int color, int a) {
        return (color & 0x00FFFFFF) | ((Math.max(0, Math.min(255, a))) << 24);
    }

    public static String versionName(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "2.0.0";
        }
    }

    /** 顶部返回栏：左侧圆形返回键 + 标题 + 可选副标题。 */
    public static LinearLayout topBar(Context c, String title, String subtitle, Runnable onBack, TextView outTitle) {
        LinearLayout bar = horizontal(c);
        TextView back = text(c, "‹", 26f, TEXT, W_REGULAR);
        back.setGravity(Gravity.CENTER);
        back.setIncludeFontPadding(false);
        GradientDrawable backBg = round(0xFFEDE4D6, c, 999f);
        backBg.setStroke(dp(c, 1f), STROKE);
        back.setBackground(ripple(backBg, 0x221E1A17));
        back.setClickable(true);
        back.setFocusable(true);
        back.setContentDescription("返回");
        back.setOnClickListener(v -> { if (onBack != null) onBack.run(); });
        bar.addView(back, new LinearLayout.LayoutParams(dp(c, 42), dp(c, 42)));
        LinearLayout col = vertical(c);
        TextView t = text(c, title, 21f, TEXT, W_BOLD);
        col.addView(t);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView s = text(c, subtitle, 12f, FAINT, W_REGULAR);
            s.setPadding(0, dp(c, 5), 0, 0);
            col.addView(s);
        }
        if (outTitle != null) outTitle.setText(title);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = dp(c, 12);
        bar.addView(col, clp);
        return bar;
    }

    public static int colorWithAlpha(int color, float alpha) {
        return Color.argb(Math.round(alpha * 255f), Color.red(color), Color.green(color), Color.blue(color));
    }
}
