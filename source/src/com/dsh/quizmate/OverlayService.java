package com.dsh.quizmate;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * v2.2 悬浮窗：「暖白索引卡 + 朱砂橙」编辑台风格；可整窗隐藏交给流体云 / 通知接管，
 * 「工具」托盘收纳难度、过程、存入题库、收录答案、导出 Word、清零计数和题库管理。
 */
public class OverlayService extends Service implements OverlayController {

    public static volatile boolean running = false;
    private static final String TAG = "QuizMate";
    private static final String ACTION_REFRESH_NOTIFICATION = "com.dsh.quizmate.action.REFRESH_LIVE_NOTIFICATION";
    /** 流体云 / 通知点击后直接控制悬浮窗，不经过主页。 */
    public static final String ACTION_SHOW_OVERLAY = "com.dsh.quizmate.action.SHOW_OVERLAY";
    public static final String ACTION_REMOTE_READ = "com.dsh.quizmate.action.REMOTE_READ";
    public static final String ACTION_REMOTE_SHOT = "com.dsh.quizmate.action.REMOTE_SHOT";
    public static final String ACTION_REMOTE_NEXT = "com.dsh.quizmate.action.REMOTE_NEXT";

    private WindowManager wm;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private FrameLayout container;
    private LinearLayout card, mini, header, toolsTray, answerCard, reasoningBox, fillBox;
    private View dot, dotMini, resizeHandle;
    private ScrollView bodyScroll;
    private WindowManager.LayoutParams lp;

    private TextView tvStatus, tvType, tvQuestion, tvAnswer, tvAnswerText,
            tvExplanation, tvExplanationLabel, tvReasoning, tvReasoningToggle, tvMeta,
            chipCount, tvMini, chipMiniCount;
    private TextView tvAnswerLabel, tvAnswerBadge;
    private TextView btnText, btnShot, btnHide, btnClick, btnCont, btnNext, btnMore;
    private TextView btnToolDiff, btnToolReason, btnSave, btnRecord, btnExport, btnReset, btnBank;

    private final List<View> highlightViews = new ArrayList<>();

    private int winW = 380;
    private int winH = 400;
    private boolean minimized = false;
    private boolean toolsExpanded = false;
    private boolean reasoningVisible = true;
    private boolean hiddenForCapture = false;
    private boolean foregroundStarted = false;
    private boolean recordBusy = false;
    private boolean windowHidden = false;
    private boolean attached = false;
    private boolean autoHideEvaluated = false;
    private Answer lastAnswer;

    private String flowShort = "待机";
    private String flowTitle = "待机";
    private String flowDetail = "等待取题";
    private String lastFlowKey = "";
    private long lastFlowNotifyAt = 0L;
    private long resetArmedAt = 0L;
    private final Runnable disarmReset = new Runnable() {
        @Override
        public void run() {
            resetArmedAt = 0L;
            if (btnReset != null) {
                btnReset.setText("清零已答");
                styleToolButton(btnReset, false);
            }
        }
    };

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        QuizEngine.get().attach(this);
        LiveUpdates.ensureChannel(this);
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        Prefs prefs = new Prefs(this);
        reasoningVisible = prefs.getShowReasoning();
        winW = prefs.getWinW();
        winH = prefs.getWinH();

        lp = new WindowManager.LayoutParams(
                calcWinWidthPx(), calcWinHeightPx(),
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = dp(10);
        lp.y = dp(72);

        container = new FrameLayout(this);
        container.setClipChildren(false);
        container.setClipToPadding(false);
        card = buildCard();
        mini = buildMini();
        container.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        container.addView(mini, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        resizeHandle = buildResizeHandle();
        FrameLayout.LayoutParams gripLp = new FrameLayout.LayoutParams(
                dp(30), dp(30), Gravity.BOTTOM | Gravity.END);
        container.addView(resizeHandle, gripLp);
        mini.setVisibility(View.GONE);

        try {
            wm.addView(container, lp);
            attached = true;
        } catch (Throwable t) {
            Toast.makeText(this, "悬浮窗创建失败：" + t.getMessage(), Toast.LENGTH_LONG).show();
            stopSelf();
            return;
        }
        running = true;
        QuizEngine.get().setOverlay(this);
        QuizEngine.get().startWatcherIfNeeded();
        refreshModeButtons();
        setStatus("待机 · 等待取题", Ui.FAINT);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForegroundCompat();
        if (!autoHideEvaluated) {
            autoHideEvaluated = true;
            ui.postDelayed(this::maybeAutoHideForCloud, 520L);
        }
        String action = intent == null ? null : intent.getAction();
        if (action == null) return START_STICKY;
        switch (action) {
            case ACTION_REFRESH_NOTIFICATION:
                publishFlow(flowShort, flowTitle, flowDetail, true);
                break;
            case ACTION_SHOW_OVERLAY:
                expandOverlayFromFlowCloud();
                break;
            case ACTION_REMOTE_READ: {
                if (!windowHidden) expandOverlayFromFlowCloud();
                new Prefs(this).setScreenshot(false);
                // 给通知栏收起动画一点时间，避免读屏读到 SystemUI 而不是下方作业页面。
                ui.postDelayed(() -> QuizEngine.get().solve(false), 650L);
                break;
            }
            case ACTION_REMOTE_SHOT: {
                if (!windowHidden) expandOverlayFromFlowCloud();
                new Prefs(this).setScreenshot(true);
                ui.postDelayed(() -> QuizEngine.get().solve(true), 700L);
                break;
            }
            case ACTION_REMOTE_NEXT:
                if (!windowHidden) expandOverlayFromFlowCloud();
                ui.postDelayed(() -> QuizEngine.get().goToNextQuestion(), 600L);
                break;
            default:
                break;
        }
        return START_STICKY;
    }

    /** 点按卡片 / 通知本体时恢复或展开悬浮窗并提到最上层。 */
    private void expandOverlayFromFlowCloud() {
        if (windowHidden) {
            showWindowFromHidden();
        } else {
            setMinimized(false);
            ui.postDelayed(this::bringOverlayToFront, 90L);
        }
    }

    /** 仅当用户设置「启动后自动隐藏」且流体云已确认可用时，启动后直接不进屏幕。 */
    private void maybeAutoHideForCloud() {
        if (windowHidden || container == null) return;
        Prefs p = new Prefs(this);
        if (p.getHideWhenCloudReady() && LiveUpdates.isFluidCloudConfirmed(this)) {
            hideWindowInternal(false);
        }
    }

    @Override
    public void hideOverlay() {
        ui.post(() -> hideWindowInternal(true));
    }

    private void hideWindowInternal(boolean userInitiated) {
        if (windowHidden || container == null) return;
        clearHighlightNow();
        windowHidden = true;
        hiddenForCapture = false;
        lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        try {
            if (attached && wm != null) {
                wm.removeViewImmediate(container);
                attached = false;
            }
        } catch (Throwable t) {
            Log.w(TAG, "hide overlay failed", t);
        }
        publishFlow("已隐藏", "悬浮窗已隐藏", "点卡片恢复悬浮窗；卡片按钮可直接读屏取题 / 截图取题 / 下一题", true);
        if (userInitiated) {
            Toast.makeText(getApplicationContext(), "悬浮窗已隐藏；点通知 / 流体云卡片可恢复", Toast.LENGTH_SHORT).show();
        }
    }

    private void showWindowFromHidden() {
        if (!windowHidden && attached) {
            setMinimized(false);
            ui.postDelayed(this::bringOverlayToFront, 60L);
            return;
        }
        if (container == null || wm == null) return;
        clearHighlightNow();
        try {
            lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            lp.width = calcWinWidthPx();
            lp.height = calcWinHeightPx();
            minimized = false;
            card.setVisibility(View.VISIBLE);
            mini.setVisibility(View.GONE);
            resizeHandle.setVisibility(View.VISIBLE);
            container.setVisibility(View.VISIBLE);
            if (!attached) {
                wm.addView(container, lp);
                attached = true;
            }
            windowHidden = false;
        } catch (Throwable t) {
            Log.w(TAG, "restore overlay failed", t);
            windowHidden = true;
            return;
        }
        ui.postDelayed(this::bringOverlayToFront, 70L);
        if (!QuizEngine.get().isBusy()) {
            if (lastAnswer != null) publishFlow("已完成", "悬浮窗已展开", "可查看完整答案；点「隐藏」可再次隐藏", true);
            else publishFlow("待机", "待机", "等待取题", true);
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        ui.removeCallbacks(disarmReset);
        QuizEngine.get().setOverlay(null);
        clearHighlightNow();
        try {
            if (container != null && wm != null && attached) wm.removeView(container);
        } catch (Throwable ignore) { }
        attached = false;
        try {
            if (foregroundStarted) stopForeground(STOP_FOREGROUND_REMOVE);
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(LiveUpdates.NOTIFICATION_ID);
        } catch (Throwable ignore) { }
        container = null;
        foregroundStarted = false;
        super.onDestroy();
    }

    // ------------------------------------------------------------- 通知 / 流体云

    private void startForegroundCompat() {
        LiveUpdates.ensureChannel(this);
        Prefs p = new Prefs(this);
        Notification n = LiveUpdates.buildStatus(this, flowShort, flowTitle, flowDetail,
                p.getFlowCloudEnabled());
        try {
            startForeground(LiveUpdates.NOTIFICATION_ID, n);
            foregroundStarted = true;
            lastFlowKey = flowKey(flowShort, flowTitle, flowDetail);
            lastFlowNotifyAt = System.currentTimeMillis();
        } catch (Throwable t) {
            Log.e(TAG, "startForeground failed", t);
        }
    }

    private String flowKey(String shortText, String title, String detail) {
        Prefs p = new Prefs(this);
        return shortText + "|" + title + "|" + detail + "|" + p.getFlowCloudEnabled()
                + "|" + p.getTotalAnswered() + "|" + QuestionBank.get(this).count();
    }

    private void publishFlow(String shortText, String title, String detail, boolean important) {
        flowShort = shortText == null ? "待机" : shortText;
        flowTitle = title == null ? "待机" : title;
        flowDetail = detail == null ? "" : detail;
        if (!foregroundStarted) return;
        String key = flowKey(flowShort, flowTitle, flowDetail);
        if (key.equals(lastFlowKey)) return;
        long now = System.currentTimeMillis();
        if (!important && now - lastFlowNotifyAt < 750L) return;
        try {
            Notification n = LiveUpdates.buildStatus(this, flowShort, flowTitle, flowDetail,
                    new Prefs(this).getFlowCloudEnabled());
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(LiveUpdates.NOTIFICATION_ID, n);
            lastFlowKey = key;
            lastFlowNotifyAt = now;
        } catch (Throwable t) {
            Log.w(TAG, "notify live status failed", t);
        }
    }

    @Override
    public void refreshFlowNotification() {
        publishFlow(flowShort, flowTitle, flowDetail, true);
    }

    // ------------------------------------------------------------- 窗口尺寸

    private int calcWinWidthPx() {
        int sw = getResources().getDisplayMetrics().widthPixels;
        return Math.min(dp(winW), (int) (sw * 0.94f));
    }

    private int calcWinHeightPx() {
        int sh = getResources().getDisplayMetrics().heightPixels;
        return Math.min(dp(winH), (int) (sh * 0.76f));
    }

    private int maxWDp() {
        float d = getResources().getDisplayMetrics().density;
        int sw = getResources().getDisplayMetrics().widthPixels;
        return Math.min(500, (int) (sw * 0.94f / d));
    }

    private int maxHDp() {
        float d = getResources().getDisplayMetrics().density;
        int sh = getResources().getDisplayMetrics().heightPixels;
        return Math.min(860, (int) (sh * 0.76f / d));
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }

    private int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private void applyLayout() {
        try {
            if (container != null && wm != null && attached && !windowHidden) wm.updateViewLayout(container, lp);
        } catch (Throwable ignore) { }
    }

    // ------------------------------------------------------------- 控件工厂

    private TextView smallAction(String label, float sp) {
        TextView t = Ui.text(this, label, sp, Ui.DIM, Ui.W_MEDIUM);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setClickable(true);
        t.setFocusable(true);
        t.setMinWidth(0);
        t.setMinimumWidth(0);
        t.setPadding(dp(5), 0, dp(5), 0);
        t.setMinHeight(dp(38));
        styleSmallButton(t, false);
        return t;
    }

    private void styleSmallButton(TextView t, boolean active) {
        if (t == null) return;
        GradientDrawable g;
        if (active) {
            g = new GradientDrawable();
            g.setColor(0xFFFBE5DC);
            g.setCornerRadius(dp(11));
            g.setStroke(dp(1), 0xFFE6B5A0);
            t.setTextColor(Ui.ACCENT);
        } else {
            g = new GradientDrawable();
            g.setColor(0xFFF5EDE1);
            g.setCornerRadius(dp(11));
            g.setStroke(dp(1), Ui.STROKE);
            t.setTextColor(Ui.TEXT);
        }
        t.setBackground(Ui.ripple(g, active ? 0x33C94A2B : 0x221E1A17));
    }

    private void styleToolButton(TextView t, boolean active) {
        if (t == null) return;
        GradientDrawable g = new GradientDrawable();
        g.setColor(active ? 0xFFFBE5DC : 0xFFFFFCF6);
        g.setCornerRadius(dp(10));
        g.setStroke(dp(1), active ? 0xFFE6B5A0 : Ui.STROKE);
        t.setBackground(Ui.ripple(g, active ? 0x33C94A2B : 0x221E1A17));
        t.setTextColor(active ? Ui.ACCENT : Ui.TEXT);
    }

    private TextView brandMark(int sizeDp) {
        TextView mark = Ui.text(this, "答", sizeDp >= 32 ? 15f : 12f, Ui.ACCENT_INK, Ui.W_BOLD);
        mark.setGravity(Gravity.CENTER);
        mark.setIncludeFontPadding(false);
        mark.setBackground(Ui.gradient(new int[]{0xFFE26A45, Ui.ACCENT},
                GradientDrawable.Orientation.TL_BR, this, sizeDp >= 32 ? 11f : 8f, 0f, 0));
        return mark;
    }

    private View circleDot(int color) {
        View v = new View(this);
        setDotColor(v, color);
        return v;
    }

    private void setDotColor(View dotView, int color) {
        if (dotView == null) return;
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        dotView.setBackground(g);
    }

    // ------------------------------------------------------------- 主卡片

    private LinearLayout buildCard() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.gradient(new int[]{0xFFFFFDF8, 0xFFF7EEE2}, GradientDrawable.Orientation.TL_BR,
                this, 25f, 1f, 0xFFD8C7B2));
        root.setElevation(dp(12));

        // ---- Header
        header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(13), dp(11), dp(11), dp(10));

        header.addView(brandMark(34), new LinearLayout.LayoutParams(dp(34), dp(34)));

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.text(this, "答题助手", 14f, Ui.TEXT, Ui.W_BOLD);
        titleCol.addView(title);
        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        dot = circleDot(Ui.FAINT);
        statusRow.addView(dot, new LinearLayout.LayoutParams(dp(6), dp(6)));
        tvStatus = Ui.text(this, "待机", 10.5f, Ui.DIM, Ui.W_REGULAR);
        tvStatus.setSingleLine(true);
        tvStatus.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        stlp.leftMargin = dp(6);
        statusRow.addView(tvStatus, stlp);
        LinearLayout.LayoutParams sclp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sclp.topMargin = dp(5);
        titleCol.addView(statusRow, sclp);
        LinearLayout.LayoutParams tclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tclp.leftMargin = dp(9);
        header.addView(titleCol, tclp);

        chipCount = Ui.pill(this, "已答 0", Ui.ACCENT, 0xFFFBE5DC);
        chipCount.setTextSize(10.5f);
        chipCount.setPadding(dp(10), dp(5), dp(10), dp(5));
        chipCount.setClickable(true);
        chipCount.setContentDescription("累计已答，点开工具可清零");
        chipCount.setOnClickListener(v -> setToolsExpanded(true));
        header.addView(chipCount, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        View line = new View(this);
        line.setBackgroundColor(0xFFE6DAC9);
        root.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));

        // ---- Scrollable body
        bodyScroll = new ScrollView(this);
        bodyScroll.setVerticalScrollBarEnabled(false);
        bodyScroll.setFillViewport(true);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(14), dp(11), dp(14), dp(10));

        tvType = Ui.text(this, "", 10.5f, Ui.ACCENT, Ui.W_MEDIUM);
        tvType.setGravity(Gravity.CENTER);
        tvType.setBackground(Ui.round(Ui.ACCENT_SOFT, this, 999f));
        tvType.setPadding(dp(9), dp(4), dp(9), dp(4));
        tvType.setVisibility(View.GONE);
        body.addView(tvType, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        tvQuestion = Ui.text(this, "", 14.5f, Ui.TEXT, Ui.W_REGULAR);
        tvQuestion.setLineSpacing(dp(4), 1f);
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qlp.topMargin = dp(2);
        body.addView(tvQuestion, qlp);

        // Answer card
        answerCard = new LinearLayout(this);
        answerCard.setOrientation(LinearLayout.VERTICAL);
        answerCard.setBackground(Ui.gradient(new int[]{0xFFFFF5EB, 0xFFFFECDD},
                GradientDrawable.Orientation.TL_BR, this, 18f, 1f, 0xFFE8BFA8));
        answerCard.setPadding(dp(14), dp(11), dp(14), dp(12));
        answerCard.setVisibility(View.GONE);
        LinearLayout.LayoutParams aclp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aclp.topMargin = dp(11);
        body.addView(answerCard, aclp);

        LinearLayout answerHead = new LinearLayout(this);
        answerHead.setOrientation(LinearLayout.HORIZONTAL);
        answerHead.setGravity(Gravity.CENTER_VERTICAL);
        tvAnswerLabel = Ui.text(this, "参考答案", 10f, Ui.DIM, Ui.W_MEDIUM);
        tvAnswerLabel.setLetterSpacing(0.12f);
        answerHead.addView(tvAnswerLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tvAnswerBadge = Ui.text(this, "AI 生成", 9.5f, Ui.FAINT, Ui.W_REGULAR);
        answerHead.addView(tvAnswerBadge);
        answerCard.addView(answerHead);

        tvAnswer = Ui.text(this, "", 27f, Ui.ACCENT_DEEP, Ui.W_BOLD);
        tvAnswer.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams avlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        avlp.topMargin = dp(4);
        answerCard.addView(tvAnswer, avlp);

        fillBox = new LinearLayout(this);
        fillBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams fblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fblp.topMargin = dp(5);
        answerCard.addView(fillBox, fblp);

        tvAnswerText = Ui.text(this, "", 12.5f, Ui.DIM, Ui.W_REGULAR);
        tvAnswerText.setLineSpacing(dp(3), 1f);
        tvAnswerText.setVisibility(View.GONE);
        LinearLayout.LayoutParams atlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        atlp.topMargin = dp(6);
        answerCard.addView(tvAnswerText, atlp);

        // Reasoning
        reasoningBox = new LinearLayout(this);
        reasoningBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rblp.topMargin = dp(10);
        body.addView(reasoningBox, rblp);

        tvReasoningToggle = Ui.text(this, "解题过程　▾", 11.5f, Ui.ACCENT, Ui.W_MEDIUM);
        tvReasoningToggle.setPadding(dp(2), dp(4), dp(2), dp(4));
        tvReasoningToggle.setClickable(true);
        tvReasoningToggle.setOnClickListener(v -> setReasoningVisible(!reasoningVisible));
        reasoningBox.addView(tvReasoningToggle);

        tvReasoning = Ui.text(this, "", 12.5f, Ui.DIM, Ui.W_REGULAR);
        tvReasoning.setLineSpacing(dp(3), 1f);
        tvReasoning.setPadding(dp(10), dp(2), 0, 0);
        tvReasoning.setVisibility(View.GONE);
        reasoningBox.addView(tvReasoning);

        // Explanation
        tvExplanationLabel = Ui.text(this, "解析", 10f, Ui.FAINT, Ui.W_MEDIUM);
        tvExplanationLabel.setLetterSpacing(0.12f);
        tvExplanationLabel.setVisibility(View.GONE);
        LinearLayout.LayoutParams ellp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ellp.topMargin = dp(10);
        body.addView(tvExplanationLabel, ellp);

        tvExplanation = Ui.text(this, "", 12.5f, Ui.DIM, Ui.W_REGULAR);
        tvExplanation.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = dp(4);
        tvExplanation.setVisibility(View.GONE);
        body.addView(tvExplanation, elp);

        tvMeta = Ui.text(this, "", 10f, Ui.FAINT, Ui.W_REGULAR);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = dp(8);
        body.addView(tvMeta, mlp);

        // Tools tray lives outside the ScrollView so it is always reachable, even with a long answer.
        toolsTray = buildToolsTray();
        toolsTray.setVisibility(View.GONE);

        bodyScroll.addView(body, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(bodyScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout.LayoutParams tblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tblp.leftMargin = dp(10);
        tblp.rightMargin = dp(10);
        tblp.bottomMargin = dp(1);
        root.addView(toolsTray, tblp);

        // ---- Row 1: primary actions
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setPadding(dp(10), dp(7), dp(10), dp(3));
        btnText = smallAction("读屏取题", 13f);
        btnText.setBackground(Ui.ripple(Ui.gradient(new int[]{0xFFE26A45, Ui.ACCENT},
                GradientDrawable.Orientation.TL_BR, this, 12f, 0f, 0), 0x44FFFFFF));
        btnText.setTextColor(Ui.ACCENT_INK);
        btnText.setTypeface(Ui.typeface(Ui.W_BOLD));
        btnText.setMinHeight(dp(40));
        btnShot = smallAction("截图取题", 12.5f);
        btnHide = smallAction("隐藏", 12f);
        btnHide.setTextColor(Ui.DIM);
        row1.addView(btnText, rowLp(dp(42), 1.5f, 0));
        row1.addView(btnShot, rowLp(dp(40), 1f, dp(6)));
        row1.addView(btnHide, rowLp(dp(40), 0.72f, dp(6)));
        root.addView(row1, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ---- Row 2: toggles
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setPadding(dp(10), dp(3), dp(30), dp(10));
        btnClick = smallAction("点击·开", 11.5f);
        btnCont = smallAction("连答·关", 11.5f);
        btnNext = smallAction("下题", 11.5f);
        btnMore = smallAction("工具 ▾", 11.5f);
        row2.addView(btnClick, rowLp(dp(38), 1f, 0));
        row2.addView(btnCont, rowLp(dp(38), 1f, dp(5)));
        row2.addView(btnNext, rowLp(dp(38), 0.85f, dp(5)));
        row2.addView(btnMore, rowLp(dp(38), 1.05f, dp(5)));
        root.addView(row2, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ---- Events
        btnText.setOnClickListener(v -> {
            setToolsExpanded(false);
            Prefs p = new Prefs(this);
            p.setScreenshot(false);
            QuizEngine.get().solve(false);
        });
        btnShot.setOnClickListener(v -> {
            setToolsExpanded(false);
            Prefs p = new Prefs(this);
            p.setScreenshot(true);
            QuizEngine.get().solve(true);
        });
        btnHide.setOnClickListener(v -> hideOverlay());
        btnClick.setOnClickListener(v -> {
            Prefs p = new Prefs(this);
            p.setAutoClick(!p.getAutoClick());
            refreshModeButtons();
            announce("自动点击已" + (p.getAutoClick() ? "开启" : "关闭"), Ui.FAINT);
        });
        btnCont.setOnClickListener(v -> QuizEngine.get().toggleContinuous());
        btnNext.setOnClickListener(v -> QuizEngine.get().goToNextQuestion());
        btnMore.setOnClickListener(v -> setToolsExpanded(!toolsExpanded));

        // Drag header; double tap cycles size
        View.OnTouchListener drag = new View.OnTouchListener() {
            float downX, downY;
            int startX, startY;
            boolean moved;
            long lastTap;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        downY = e.getRawY();
                        startX = lp.x;
                        startY = lp.y;
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        int dx = (int) (e.getRawX() - downX);
                        int dy = (int) (e.getRawY() - downY);
                        if (Math.abs(dx) > dp(5) || Math.abs(dy) > dp(5)) moved = true;
                        if (moved) {
                            lp.x = startX + dx;
                            lp.y = startY + dy;
                            applyLayout();
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                        if (!moved) {
                            long now = System.currentTimeMillis();
                            if (now - lastTap < 320) {
                                cycleSize();
                                lastTap = 0;
                            } else {
                                lastTap = now;
                            }
                        }
                        return true;
                    default:
                        return false;
                }
            }
        };
        header.setOnTouchListener(drag);
        return root;
    }

    private LinearLayout.LayoutParams rowLp(int heightPx, float weight, int leftMargin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, heightPx, weight);
        p.leftMargin = leftMargin;
        return p;
    }

    private LinearLayout buildToolsTray() {
        LinearLayout tray = new LinearLayout(this);
        tray.setOrientation(LinearLayout.VERTICAL);
        tray.setBackground(Ui.round(0xFFF2E9DC, this, 17f));
        tray.setPadding(dp(8), dp(8), dp(8), dp(8));

        LinearLayout rowA = new LinearLayout(this);
        rowA.setOrientation(LinearLayout.HORIZONTAL);
        btnToolDiff = toolButton("难度·普通");
        btnToolReason = toolButton("过程·开");
        btnSave = toolButton("存入题库");
        btnExport = toolButton("导出Word");
        rowA.addView(btnToolDiff, toolLp(0));
        rowA.addView(btnToolReason, toolLp(dp(5)));
        rowA.addView(btnSave, toolLp(dp(5)));
        rowA.addView(btnExport, toolLp(dp(5)));
        tray.addView(rowA);

        LinearLayout rowB = new LinearLayout(this);
        rowB.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(5);
        btnRecord = toolButton("收录答案");
        styleToolButton(btnRecord, true);
        btnReset = toolButton("清零已答");
        btnBank = toolButton("题库管理");
        TextView btnCloseTools = toolButton("收起工具");
        rowB.addView(btnRecord, toolLp(0));
        rowB.addView(btnReset, toolLp(dp(5)));
        rowB.addView(btnBank, toolLp(dp(5)));
        rowB.addView(btnCloseTools, toolLp(dp(5)));
        tray.addView(rowB, blp);

        btnToolDiff.setOnClickListener(v -> {
            Prefs p = new Prefs(this);
            p.setDifficulty((p.getDifficulty() + 1) % 3);
            refreshModeButtons();
            announce("难度已切换为「" + p.getDifficultyName() + "」", Ui.FAINT);
        });
        btnToolReason.setOnClickListener(v -> setReasoningVisible(!reasoningVisible));
        btnSave.setOnClickListener(v -> saveToBank());
        btnRecord.setOnClickListener(v -> {
            setToolsExpanded(false);
            QuizEngine.get().extractRecordsFromScreen();
        });
        btnExport.setOnClickListener(v -> exportWord());
        btnReset.setOnClickListener(v -> onResetTap());
        btnBank.setOnClickListener(v -> {
            try {
                Intent i = new Intent(this, QuestionBankActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Throwable t) {
                announce("打开题库失败：" + t.getMessage(), Ui.ERR);
            }
        });
        btnCloseTools.setOnClickListener(v -> setToolsExpanded(false));
        return tray;
    }

    private TextView toolButton(String label) {
        TextView t = Ui.text(this, label, 10.5f, Ui.TEXT, Ui.W_MEDIUM);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setClickable(true);
        t.setFocusable(true);
        t.setMinWidth(0);
        t.setMinimumWidth(0);
        t.setPadding(dp(2), 0, dp(2), 0);
        t.setMinHeight(dp(36));
        styleToolButton(t, false);
        return t;
    }

    private LinearLayout.LayoutParams toolLp(int leftMargin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(36), 1f);
        p.leftMargin = leftMargin;
        return p;
    }

    // ------------------------------------------------------------- 迷你模式 / 缩放手柄

    private LinearLayout buildMini() {
        LinearLayout m = new LinearLayout(this);
        m.setOrientation(LinearLayout.HORIZONTAL);
        m.setGravity(Gravity.CENTER_VERTICAL);
        m.setBackground(Ui.gradient(new int[]{0xFF2B2420, 0xFF1E1A17}, GradientDrawable.Orientation.TL_BR,
                this, 999f, 1f, 0x99C94A2B));
        m.setPadding(dp(9), dp(7), dp(12), dp(7));
        m.setElevation(dp(10));

        m.addView(brandMark(26), new LinearLayout.LayoutParams(dp(26), dp(26)));

        dotMini = circleDot(Ui.FAINT);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(6), dp(6));
        dlp.leftMargin = dp(9);
        m.addView(dotMini, dlp);

        tvMini = Ui.text(this, "待机", 12f, Ui.ACCENT_INK, Ui.W_MEDIUM);
        tvMini.setSingleLine(true);
        tvMini.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = dp(6);
        m.addView(tvMini, tlp);

        chipMiniCount = Ui.pill(this, "0", Ui.ACCENT, 0xFFFBE5DC);
        chipMiniCount.setTextSize(10.5f);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = dp(10);
        m.addView(chipMiniCount, clp);

        TextView chev = Ui.text(this, "›", 18f, Ui.ACCENT_INK, Ui.W_MEDIUM);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.leftMargin = dp(9);
        m.addView(chev, vlp);

        m.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            int startX, startY;
            boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        downY = e.getRawY();
                        startX = lp.x;
                        startY = lp.y;
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        int dx = (int) (e.getRawX() - downX);
                        int dy = (int) (e.getRawY() - downY);
                        if (Math.abs(dx) > dp(5) || Math.abs(dy) > dp(5)) moved = true;
                        if (moved) {
                            lp.x = startX + dx;
                            lp.y = startY + dy;
                            applyLayout();
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                        if (!moved) setMinimized(false);
                        return true;
                    default:
                        return false;
                }
            }
        });
        return m;
    }

    private View buildResizeHandle() {
        View h = new View(this) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override
            protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                paint.setColor(0x88938676);
                paint.setStrokeWidth(dp(1.6f));
                paint.setStrokeCap(Paint.Cap.ROUND);
                float w = getWidth(), hh = getHeight();
                float pad = dp(6);
                canvas.drawLine(w - pad, hh - dp(16), w - dp(16), hh - pad, paint);
                canvas.drawLine(w - pad, hh - dp(10), w - dp(10), hh - pad, paint);
                canvas.drawLine(w - dp(13), hh - pad, w - pad, hh - dp(13), paint);
            }
        };
        h.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            int startW, startH;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        downY = e.getRawY();
                        startW = winW;
                        startH = winH;
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        float d = getResources().getDisplayMetrics().density;
                        winW = clamp(startW + Math.round((e.getRawX() - downX) / d), 260, maxWDp());
                        winH = clamp(startH + Math.round((e.getRawY() - downY) / d), 260, maxHDp());
                        lp.width = calcWinWidthPx();
                        lp.height = calcWinHeightPx();
                        applyLayout();
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        new Prefs(OverlayService.this).setWinW(winW);
                        new Prefs(OverlayService.this).setWinH(winH);
                        return true;
                    default:
                        return false;
                }
            }
        });
        return h;
    }

    private void cycleSize() {
        if (winW <= 300) {
            winW = 390;
            winH = 470;
        } else if (winW <= 410) {
            winW = 440;
            winH = 650;
        } else {
            winW = 290;
            winH = 360;
        }
        winW = Math.min(winW, maxWDp());
        winH = Math.min(winH, maxHDp());
        lp.width = calcWinWidthPx();
        lp.height = calcWinHeightPx();
        applyLayout();
        Prefs p = new Prefs(this);
        p.setWinW(winW);
        p.setWinH(winH);
        announce("悬浮窗 " + winW + " × " + winH, Ui.FAINT);
    }

    // ------------------------------------------------------------- 工具动作

    private void setToolsExpanded(boolean expanded) {
        toolsExpanded = expanded;
        ui.post(() -> {
            if (toolsTray != null) toolsTray.setVisibility(expanded ? View.VISIBLE : View.GONE);
            styleSmallButton(btnMore, expanded);
            if (btnMore != null) btnMore.setText(expanded ? "工具 ▴" : "工具 ▾");
        });
    }

    private void saveToBank() {
        announce("正在存入题库…", Ui.BUSY);
        new Thread(() -> {
            String msg = QuizEngine.get().saveCurrentToBank();
            ui.post(() -> announce(msg, msg.startsWith("已存") || msg.startsWith("题库中") ? Ui.OK : Ui.BUSY));
        }, "bank-save").start();
    }

    private void exportWord() {
        Prefs p = new Prefs(this);
        if (QuestionBank.get(this).count() == 0) {
            announce("题库还是空的，先答一题或点「存入题库」", Ui.BUSY);
            return;
        }
        announce("正在导出 Word…", Ui.BUSY);
        final boolean includeReasoning = p.getExportReasoning();
        new Thread(() -> {
            try {
                String path = QuestionBank.get(this).exportToDownloads(includeReasoning);
                Log.i(TAG, "word exported: " + path);
                ui.post(() -> {
                    int cut = path.lastIndexOf('/');
                    String shown = cut >= 0 && cut + 1 < path.length() ? path.substring(cut + 1) : path;
                    announce("Word 已保存到「下载/答题助手」：" + shown, Ui.OK);
                    Toast.makeText(getApplicationContext(), "Word 已导出到 下载/答题助手", Toast.LENGTH_LONG).show();
                });
            } catch (Throwable t) {
                String m = t.getMessage();
                ui.post(() -> announce("导出失败：" + (m == null ? t.getClass().getSimpleName() : m), Ui.ERR));
            }
        }, "word-export").start();
    }

    private void onResetTap() {
        long now = System.currentTimeMillis();
        if (resetArmedAt != 0L && now - resetArmedAt <= 3500L) {
            ui.removeCallbacks(disarmReset);
            resetArmedAt = 0L;
            btnReset.setText("清零已答");
            styleToolButton(btnReset, false);
            QuizEngine.get().resetAnswerCounters();
            refreshModeButtons();
            announce("已答计数已清零", Ui.OK);
            return;
        }
        resetArmedAt = now;
        btnReset.setText("再点清零");
        styleToolButton(btnReset, true);
        btnReset.setTextColor(Ui.ERR);
        announce("再点一次「清零已答」确认", Ui.BUSY);
        ui.postDelayed(disarmReset, 3500L);
    }

    void debugResetCount() {
        QuizEngine.get().resetAnswerCounters();
        refreshModeButtons();
        announce("已答计数已清零", Ui.OK);
    }

    // ------------------------------------------------------------- 状态 / 答案更新

    @Override
    public void showBusy(final String text) {
        final String msg = text == null ? "" : text;
        ui.post(() -> {
            if (msg.contains("读屏") || msg.contains("截图") || msg.contains("识图")
                    || msg.contains("翻页") || msg.contains("收录") || msg.contains("整理")) {
                if (toolsExpanded) setToolsExpanded(false);
            }
            if (msg.contains("收录") || msg.contains("作业记录") || msg.contains("整理")) {
                recordBusy = true;
                setStatus(msg, Ui.BUSY);
                publishFlow("收录中", "正在收录答案", msg, true);
            } else if (msg.contains("截图")) {
                recordBusy = false;
                setStatus(msg, Ui.BUSY);
                publishFlow("截图中", "正在截图", msg, true);
            } else if (msg.contains("识图")) {
                recordBusy = false;
                setStatus(msg, Ui.BUSY);
                publishFlow("识图中", "正在识图", msg, true);
            } else if (msg.contains("读屏") || msg.contains("翻页") || msg.contains("翻到")) {
                recordBusy = false;
                setStatus(msg, Ui.BUSY);
                publishFlow("读取中", "正在取题", msg, true);
            } else {
                recordBusy = false;
                setStatus(msg, Ui.BUSY);
                publishFlow("作答中", "正在作答", msg, true);
            }
            if (tvMini != null) tvMini.setText("… " + shortText(msg, 9));
            setDotColor(dotMini, Ui.BUSY);
        });
    }

    @Override
    public void showProgress(final String text) {
        final String msg = text == null ? "" : text;
        ui.post(() -> {
            setStatus(msg, Ui.BUSY);
            boolean output = msg.contains("输出");
            if (recordBusy) {
                publishFlow("收录中", output ? "正在整理作业记录" : "正在读取作业记录", msg, false);
                if (tvMini != null) tvMini.setText("整理中 " + shortText(msg, 7));
            } else {
                publishFlow(output ? "输出中" : "思考中", output ? "模型正在输出" : "模型思考中", msg, false);
                if (tvMini != null) tvMini.setText((output ? "输出中 " : "思考中 ") + shortText(msg, 7));
            }
            setDotColor(dotMini, Ui.BUSY);
        });
    }

    @Override
    public void showError(final String msg) {
        final String m = msg == null ? "出错了" : msg;
        ui.post(() -> {
            recordBusy = false;
            setStatus("✕ " + m, Ui.ERR);
            if (tvMini != null) tvMini.setText("✕ " + shortText(m, 10));
            setDotColor(dotMini, Ui.ERR);
            if (tvMeta != null) {
                tvMeta.setText(m);
                tvMeta.setVisibility(View.VISIBLE);
            }
            publishFlow("出错了", "需要处理", m, true);
        });
    }

    @Override
    public void showNotice(final String msg) {
        final String m = msg == null ? "" : msg;
        ui.post(() -> {
            recordBusy = false;
            int color = m.startsWith("已") || m.startsWith("✓") ? Ui.OK : (m.startsWith("没找到") || m.startsWith("已点") ? Ui.BUSY : Ui.FAINT);
            setStatus(m, color);
            if (tvMini != null) tvMini.setText(shortText(m, 13));
            setDotColor(dotMini, color);
            publishFlow(shortForNotice(m), noticeTitle(m), m, true);
        });
    }

    private String shortForNotice(String m) {
        if (m.contains("导出")) return m.startsWith("正在") ? "导出中" : (m.contains("失败") ? "出错了" : "已导出");
        if (m.contains("Word") && m.contains("保存")) return "已导出";
        if (m.contains("参考答案") || m.contains("作业记录") || m.contains("收录") || m.contains("条记录")) {
            if (m.startsWith("已收录") || m.startsWith("已从")) return "已收录";
            if (m.startsWith("正在")) return "收录中";
            if (m.contains("没找到") || m.contains("没有") || m.contains("未保存") || m.contains("未收录")) return "无记录";
            return "提示";
        }
        if (m.contains("存入") || m.contains("入库")) return m.startsWith("正在") ? "归档中" : (m.startsWith("已存") || m.startsWith("题库中") ? "已存题" : "提示");
        if (m.contains("清零")) return m.startsWith("已") ? "已清零" : "确认中";
        if (m.contains("翻到下一题")) return "已翻页";
        if (m.contains("停止连答")) return "已停止";
        if (m.contains("暂停") || m.contains("没找到") || m.contains("没有切换")) return "已暂停";
        if (m.contains("连答")) return "提示";
        return "提示";
    }

    private String noticeTitle(String m) {
        if (m.contains("导出") && m.contains("失败")) return "导出失败";
        if (m.contains("导出")) return m.startsWith("正在") ? "正在导出" : "导出完成";
        if (m.contains("Word") && m.contains("保存")) return "导出完成";
        if (m.contains("参考答案") || m.contains("作业记录") || m.contains("收录") || m.contains("条记录")) {
            if (m.startsWith("已收录") || m.startsWith("已从")) return "收录完成";
            if (m.startsWith("正在")) return "正在收录";
            if (m.contains("没找到") || m.contains("没有") || m.contains("未保存") || m.contains("未收录")) return "未找到记录";
            return "提示";
        }
        if (m.contains("暂停") || m.contains("没找到") || m.contains("没有切换")) return "已暂停";
        if (m.contains("清零")) return m.startsWith("已") ? "计数已清零" : "确认清零";
        if (m.contains("已停止")) return "已停止";
        return "提示";
    }

    private void announce(String msg, int dotColor) {
        setStatus(msg, dotColor);
        publishFlow(shortForNotice(msg), noticeTitle(msg), msg, true);
    }

    @Override
    public void showClicked(final String optionText) {
        final String s = optionText == null ? "" : optionText.trim();
        ui.post(() -> {
            recordBusy = false;
            setStatus(s.isEmpty() ? "已完成" : s, Ui.OK);
            if (tvMini != null) tvMini.setText("✓ " + shortText(s.isEmpty() ? "已完成" : s, 10));
            setDotColor(dot, Ui.OK);
            setDotColor(dotMini, Ui.OK);
            if (windowHidden && lastAnswer != null) {
                publishHiddenAnswer(lastAnswer, s);
            } else {
                publishFlow("已完成", "已完成", s.isEmpty() ? "参考答案已生成" : s, true);
            }
        });
    }

    @Override
    public void showAnswer(final Answer a) {
        if (a == null) return;
        lastAnswer = a;
        ui.post(() -> {
            recordBusy = false;
            if (tvAnswerLabel != null) tvAnswerLabel.setText("参考答案");
            if (tvAnswerBadge != null) tvAnswerBadge.setText("AI 生成");
            if (tvType != null) {
                tvType.setVisibility(View.VISIBLE);
                tvType.setText(a.typeLabel());
            }
            if (answerCard != null) answerCard.setVisibility(View.VISIBLE);
            if (tvQuestion != null) {
                String q = a.question == null ? "" : a.question.trim();
                tvQuestion.setText(q.isEmpty() ? "（题干未识别）" : q);
                tvQuestion.setTextColor(Ui.TEXT);
                LinearLayout.LayoutParams lpQ = (LinearLayout.LayoutParams) tvQuestion.getLayoutParams();
                lpQ.topMargin = dp(9);
                tvQuestion.setLayoutParams(lpQ);
            }

            if (fillBox != null) fillBox.removeAllViews();
            if (a.isFill()) {
                List<String> parts = a.fillList();
                if (tvAnswer != null) {
                    tvAnswer.setVisibility(View.GONE);
                    tvAnswer.setText(a.displayAnswer());
                }
                if (fillBox != null) {
                    for (int i = 0; i < parts.size(); i++) {
                        LinearLayout rowI = new LinearLayout(this);
                        rowI.setOrientation(LinearLayout.HORIZONTAL);
                        rowI.setGravity(Gravity.CENTER_VERTICAL);
                        TextView idx = Ui.text(this, "空 " + (i + 1), 10.5f, Ui.ACCENT, Ui.W_MEDIUM);
                        idx.setGravity(Gravity.CENTER);
                        idx.setBackground(Ui.round(Ui.ACCENT_SOFT, this, 999f));
                        idx.setPadding(dp(8), dp(3), dp(8), dp(3));
                        rowI.addView(idx, new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                        TextView val = Ui.text(this, parts.get(i), 16.5f, Ui.TEXT, Ui.W_MEDIUM);
                        val.setLineSpacing(dp(2), 1f);
                        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                        vlp.leftMargin = dp(9);
                        rowI.addView(val, vlp);
                        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        rlp.topMargin = i == 0 ? dp(3) : dp(6);
                        fillBox.addView(rowI, rlp);
                    }
                }
            } else {
                if (tvAnswer != null) {
                    tvAnswer.setVisibility(View.VISIBLE);
                    tvAnswer.setText(a.answer);
                }
                if (fillBox != null) fillBox.removeAllViews();
            }

            if (tvAnswerText != null) {
                String t = a.answerText == null ? "" : a.answerText.trim();
                if (t.isEmpty() || t.equalsIgnoreCase(a.answer)) {
                    tvAnswerText.setVisibility(View.GONE);
                } else {
                    tvAnswerText.setVisibility(View.VISIBLE);
                    tvAnswerText.setText(t);
                }
            }

            if (reasoningBox != null && tvReasoning != null) {
                String r = a.reasoning == null ? "" : a.reasoning.trim();
                if (r.isEmpty()) {
                    reasoningBox.setVisibility(View.GONE);
                } else {
                    reasoningBox.setVisibility(View.VISIBLE);
                    tvReasoning.setText(r);
                    applyReasoningVisibility();
                }
            }

            if (tvExplanation != null) {
                String e = a.explanation == null ? "" : a.explanation.trim();
                tvExplanation.setText(e);
                tvExplanation.setVisibility(e.isEmpty() ? View.GONE : View.VISIBLE);
                if (tvExplanationLabel != null) tvExplanationLabel.setVisibility(e.isEmpty() ? View.GONE : View.VISIBLE);
            }

            if (tvMeta != null) {
                StringBuilder sb = new StringBuilder();
                if (a.confidence > 0) {
                    double conf = a.confidence > 1d ? 1d : a.confidence;
                    sb.append("模型置信度 ").append(Math.round(conf * 100)).append("%");
                }
                if (!a.options.isEmpty()) {
                    if (sb.length() > 0) sb.append("　·　");
                    sb.append("识别选项 ").append(a.options.size()).append(" 项");
                }
                tvMeta.setText(sb.toString());
                tvMeta.setVisibility(sb.length() == 0 ? View.GONE : View.VISIBLE);
            }

            setStatus("答案已生成", Ui.OK);
            if (tvMini != null) tvMini.setText("答案 " + shortText(a.displayAnswer(), 9));
            setDotColor(dot, Ui.OK);
            setDotColor(dotMini, Ui.OK);
            if (windowHidden) {
                publishHiddenAnswer(a, null);
            } else {
                publishFlow("已出答案", "答案已生成", "参考答案与解析已显示", true);
            }
            if (bodyScroll != null) bodyScroll.scrollTo(0, 0);
        });
    }

    /** 悬浮窗隐藏时，让流体云 / 通知卡片本身成为答案摘要：短文本只放精简结论，展开可看答案与解析。 */
    private void publishHiddenAnswer(Answer a, String clickNote) {
        if (a == null) return;
        String shortTxt;
        if (a.isFill()) {
            int n = a.fillList().size();
            shortTxt = n > 0 ? "已填" + n + "空" : "已出答案";
        } else {
            String ans = a.answer == null ? "" : a.answer.replaceAll("\\s+", "");
            shortTxt = (!ans.isEmpty() && ans.length() <= 4) ? "答案 " + ans : "已出答案";
        }
        String display = a.displayAnswer() == null ? "" : a.displayAnswer().trim();
        String title = "答案 · " + shortText(display, 18);
        StringBuilder detail = new StringBuilder();
        if (!display.isEmpty()) detail.append(display);
        String at = a.answerText == null ? "" : a.answerText.trim();
        if (!at.isEmpty() && !at.equalsIgnoreCase(display)) {
            if (detail.length() > 0) detail.append("\n");
            detail.append(at);
        }
        String ex = a.explanation == null ? "" : a.explanation.trim();
        if (!ex.isEmpty()) {
            if (detail.length() > 0) detail.append("\n");
            detail.append(shortText(ex, 90));
        }
        if (clickNote != null && !clickNote.trim().isEmpty()) {
            if (detail.length() > 0) detail.append("\n");
            detail.append(clickNote.trim());
        }
        if (detail.length() == 0) detail.append("点卡片展开悬浮窗查看完整答案");
        publishFlow(shortTxt, title, detail.toString(), true);
    }

    @Override
    public void showRecordImport(final int added, final int updated, final int total,
                                 final String firstQuestion, final String firstAnswer) {
        lastAnswer = null;
        ui.post(() -> {
            recordBusy = false;
            final boolean any = added + updated > 0;
            if (tvAnswerLabel != null) tvAnswerLabel.setText("本次收录");
            if (tvAnswerBadge != null) tvAnswerBadge.setText("页面答案");
            if (tvType != null) {
                tvType.setVisibility(View.VISIBLE);
                tvType.setText("作业记录");
            }
            if (answerCard != null) answerCard.setVisibility(View.VISIBLE);
            if (tvQuestion != null) {
                String q = firstQuestion == null ? "" : firstQuestion.trim();
                if (!any) tvQuestion.setText("当前页面没有找到完整的作业记录");
                else tvQuestion.setText(q.isEmpty() ? "已从当前页面整理作业参考答案" : q);
                tvQuestion.setTextColor(Ui.TEXT);
                LinearLayout.LayoutParams lpQ = (LinearLayout.LayoutParams) tvQuestion.getLayoutParams();
                lpQ.topMargin = dp(9);
                tvQuestion.setLayoutParams(lpQ);
            }
            if (fillBox != null) fillBox.removeAllViews();
            if (tvAnswer != null) {
                tvAnswer.setVisibility(View.VISIBLE);
                tvAnswer.setText(any ? "已收录 " + (added + updated) + " 道" : "本次未收录");
            }
            if (tvAnswerText != null) {
                StringBuilder sb = new StringBuilder();
                if (!any) {
                    sb.append("需要同时有题干和页面明确写出的「参考答案 / 正确答案」；只有题目或没有答案的页面不会收录。\n");
                    sb.append("题库现有 ").append(total).append(" 道");
                } else {
                    String fa = firstAnswer == null ? "" : firstAnswer.trim();
                    if (!fa.isEmpty()) {
                        sb.append("首题答案：").append(shortText(fa, 90)).append('\n');
                    }
                    sb.append("题库现有 ").append(total).append(" 道");
                    sb.append(" · 新增 ").append(added);
                    if (updated > 0) sb.append(" · 更新 ").append(updated);
                }
                tvAnswerText.setText(sb.toString());
                tvAnswerText.setVisibility(View.VISIBLE);
            }
            if (reasoningBox != null) reasoningBox.setVisibility(View.GONE);
            if (tvExplanationLabel != null) tvExplanationLabel.setVisibility(View.GONE);
            if (tvExplanation != null) tvExplanation.setVisibility(View.GONE);
            if (tvMeta != null) {
                tvMeta.setText(any
                        ? "仅收录页面明确给出的参考答案，不由模型自行解题改答案"
                        : "页面只有题目没有答案时不会收录，可翻到带明确参考答案的作业记录页再试");
                tvMeta.setVisibility(View.VISIBLE);
            }
            if (any) {
                String msg = "已收录 " + (added + updated) + " 道作业答案"
                        + (updated > 0 ? "（其中更新 " + updated + " 道）" : "")
                        + "，题库共 " + total + " 道";
                setStatus(msg, Ui.OK);
                if (tvMini != null) tvMini.setText("✓ 收录 " + (added + updated) + " 道");
                setDotColor(dot, Ui.OK);
                setDotColor(dotMini, Ui.OK);
                publishFlow("已收录", "作业答案已收录", msg, true);
            } else {
                String msg = "本次未收录：当前页面没有「题干 + 明确参考答案」的完整记录";
                setStatus(msg, Ui.BUSY);
                if (tvMini != null) tvMini.setText("未找到记录");
                setDotColor(dot, Ui.BUSY);
                setDotColor(dotMini, Ui.BUSY);
                publishFlow("无记录", "未找到完整记录", "请翻到带明确参考答案的作业记录页再试", true);
            }
            if (bodyScroll != null) bodyScroll.scrollTo(0, 0);
        });
    }

    @Override
    public void showModeState() {
        refreshModeButtons();
    }

    private void refreshModeButtons() {
        ui.post(() -> {
            Prefs p = new Prefs(this);
            int total = p.getTotalAnswered();
            if (chipCount != null) chipCount.setText("已答 " + total);
            if (chipMiniCount != null) chipMiniCount.setText(String.valueOf(total));
            if (btnClick != null) {
                boolean on = p.getAutoClick();
                btnClick.setText("点击·" + (on ? "开" : "关"));
                styleSmallButton(btnClick, on);
            }
            if (btnCont != null) {
                boolean cont = QuizEngine.get().isContinuous();
                btnCont.setText("连答·" + (cont ? "开" : "关"));
                styleSmallButton(btnCont, cont);
            }
            if (btnNext != null) {
                styleSmallButton(btnNext, false);
                btnNext.setText(QuizEngine.get().isAdvancing() ? "翻页…" : "下题");
                btnNext.setEnabled(!QuizEngine.get().isAdvancing());
            }
            if (btnMore != null) {
                styleSmallButton(btnMore, toolsExpanded);
                btnMore.setText(toolsExpanded ? "工具 ▴" : "工具 ▾");
            }
            if (btnToolDiff != null) btnToolDiff.setText("难度·" + p.getDifficultyName());
            if (btnToolReason != null) {
                btnToolReason.setText("过程·" + (reasoningVisible ? "开" : "关"));
                styleToolButton(btnToolReason, reasoningVisible);
            }
            if (tvReasoningToggle != null) applyReasoningVisibility();
            if (tvQuestion != null && lastAnswer == null && tvQuestion.getText().length() == 0) {
                tvQuestion.setText("把题目留在屏幕上，点「读屏取题」。\n答案、解析和解题过程会出现在这里，还可以一键存入题库。");
                tvQuestion.setTextColor(Ui.DIM);
            }
            if (foregroundStarted) publishFlow(flowShort, flowTitle, flowDetail, true);
        });
    }

    // ------------------------------------------------------------- 推理折叠 / 迷你 / 隐藏

    @Override
    public void setReasoningVisible(boolean visible) {
        reasoningVisible = visible;
        new Prefs(this).setShowReasoning(visible);
        ui.post(() -> {
            applyReasoningVisibility();
            if (btnToolReason != null) {
                btnToolReason.setText("过程·" + (visible ? "开" : "关"));
                styleToolButton(btnToolReason, visible);
            }
        });
    }

    private void applyReasoningVisibility() {
        if (tvReasoning == null || tvReasoningToggle == null) return;
        boolean hasText = tvReasoning.getText() != null && tvReasoning.getText().length() > 0;
        tvReasoning.setVisibility(reasoningVisible && hasText ? View.VISIBLE : View.GONE);
        tvReasoningToggle.setVisibility(hasText ? View.VISIBLE : View.GONE);
        tvReasoningToggle.setText(reasoningVisible ? "解题过程　▾" : "解题过程　▸");
    }

    @Override
    public boolean isReasoningVisible() { return reasoningVisible; }

    @Override
    public void setMinimized(boolean min) {
        if (windowHidden) return;
        minimized = min;
        ui.post(() -> {
            if (card != null) card.setVisibility(min ? View.GONE : View.VISIBLE);
            if (mini != null) mini.setVisibility(min ? View.VISIBLE : View.GONE);
            if (resizeHandle != null) resizeHandle.setVisibility(min ? View.GONE : View.VISIBLE);
            if (min) {
                lp.width = WindowManager.LayoutParams.WRAP_CONTENT;
                lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            } else {
                lp.width = calcWinWidthPx();
                lp.height = calcWinHeightPx();
            }
            applyLayout();
        });
    }

    @Override
    public boolean isMinimized() { return minimized; }

    @Override
    public void setHiddenForCapture(final boolean hidden) {
        if (windowHidden) return;
        hiddenForCapture = hidden;
        ui.post(() -> {
            if (container == null) return;
            if (hidden) lp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            else lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            container.setVisibility(hidden ? View.INVISIBLE : View.VISIBLE);
            applyLayout();
        });
    }

    // ------------------------------------------------------------- 高亮

    @Override
    public void clearHighlight() {
        ui.post(this::clearHighlightNow);
    }

    @Override
    public void highlightOnly(final List<Rect> rects) {
        if (rects == null || rects.isEmpty()) {
            clearHighlight();
            return;
        }
        ui.post(() -> {
            clearHighlightNow();
            if (windowHidden) return;
            for (Rect r : rects) {
                if (r == null || r.width() <= 0 || r.height() <= 0) continue;
                try {
                    Rect box = new Rect(r);
                    box.inset(-dp(9), -dp(5));
                    View v = new View(this);
                    GradientDrawable g = new GradientDrawable();
                    g.setColor(0x1FC94A2B);
                    g.setCornerRadius(dp(15));
                    g.setStroke(dp(1.5f), 0xCCC94A2B);
                    v.setBackground(g);
                    WindowManager.LayoutParams hlp = new WindowManager.LayoutParams(
                            box.width(), box.height(),
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                                    : WindowManager.LayoutParams.TYPE_PHONE,
                            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                    | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                                    | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                            PixelFormat.TRANSLUCENT);
                    hlp.gravity = Gravity.TOP | Gravity.START;
                    hlp.x = box.left;
                    hlp.y = box.top;
                    wm.addView(v, hlp);
                    highlightViews.add(v);
                } catch (Throwable ignore) { }
            }
            // Highlight windows were added after the overlay, so they sit above it. Re-add the overlay
            // container last to keep answer buttons above highlight outlines when a target lies underneath.
            bringOverlayToFront();
        });
    }

    private void bringOverlayToFront() {
        try {
            if (container != null && wm != null && attached && !windowHidden) {
                wm.removeViewImmediate(container);
                wm.addView(container, lp);
            }
        } catch (Throwable t) {
            Log.w(TAG, "bringOverlayToFront failed", t);
        }
    }

    private void clearHighlightNow() {
        for (View v : new ArrayList<>(highlightViews)) {
            try { wm.removeView(v); } catch (Throwable ignore) { }
        }
        highlightViews.clear();
    }

    // ------------------------------------------------------------- 杂项

    private void setStatus(final String text, final int dotColor) {
        ui.post(() -> {
            if (tvStatus != null) {
                tvStatus.setText(text);
                tvStatus.setTextColor(dotColor == Ui.ERR ? Ui.ERR : (dotColor == Ui.BUSY ? Ui.BUSY : (dotColor == Ui.OK ? Ui.OK : Ui.DIM)));
            }
            if (tvMini != null) tvMini.setText(shortText(text, 13));
            setDotColor(dot, dotColor);
            setDotColor(dotMini, dotColor);
        });
    }

    public void toastHint(final String msg) {
        announce(msg, Ui.FAINT);
    }

    private static String shortText(String s, int max) {
        if (s == null) return "";
        String t = s.replace('\n', ' ').replace('\r', ' ').trim();
        return t.length() > max ? t.substring(0, max) + "…" : t;
    }
}
