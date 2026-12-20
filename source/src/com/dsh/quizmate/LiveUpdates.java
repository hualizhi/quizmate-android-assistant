package com.dsh.quizmate;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import java.util.Locale;

/**
 * Android 16（API 36）实时活动 / promoted ongoing notification 适配。
 *
 * ColorOS 16 的流体云已接入 Android 16 实时活动：应用发布持续进行中的状态通知并请求提升后，
 * 由系统决定在状态栏胶囊 / 流体云中呈现，不需要 OPPO 私有 SDK、企业凭证或白名单。
 * v2.1：通知本体和三个标准 Notification.Action 都直接指向正在运行的悬浮窗服务——
 * 点卡片/胶囊展开悬浮窗，点动作按钮直接取题、截图取题或翻到下一题，不再只是状态展示。
 * Android 16 GA（36.0，ColorOS 16 基线）按旧模型用 colorized 请求，36.1+ 用
 * requestPromotedOngoing 请求位且 colorized=false —— 两者判定相反，所以这里做了分支。
 * 低于 Android 16 时自动退回普通常驻通知，能力由系统决定。
 */
public final class LiveUpdates {

    public static final String CHANNEL_ID = "quizmate_live_v2";
    public static final int NOTIFICATION_ID = 1001;

    private static final String EXTRA_REQUEST_PROMOTED = "android.requestPromotedOngoing";
    private static final String EXTRA_COLORIZED = "android.colorized";

    private static Boolean newModelCache;

    private LiveUpdates() { }

    public static void ensureChannel(Context ctx) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return;
        NotificationChannel ch = new NotificationChannel(
                CHANNEL_ID, "作答状态与流体云", NotificationManager.IMPORTANCE_DEFAULT);
        ch.setDescription("悬浮窗运行与作答进度。Android 16+ 会以实时活动形式请求在流体云 / 状态栏展示。");
        ch.setShowBadge(false);
        ch.setSound(null, null);
        ch.enableVibration(false);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);
    }

    /** 36.1+ 的平台 Builder 有 setRequestPromotedOngoing；36.0 / ColorOS 16 没有（走旧 colorized 模型）。 */
    public static boolean isNewPromotionModel() {
        if (Build.VERSION.SDK_INT < 36) return false;
        Boolean cached = newModelCache;
        if (cached != null) return cached;
        boolean found;
        try {
            Notification.Builder.class.getMethod("setRequestPromotedOngoing", boolean.class);
            found = true;
        } catch (Throwable t) {
            found = false;
        }
        newModelCache = found;
        return found;
    }

    /** 仅在 36.1+ 新模型下有明确含义；36.0 旧模型查不到也不代表被关闭。 */
    public static boolean canPostPromoted(Context ctx) {
        if (Build.VERSION.SDK_INT < 36) return false;
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            return nm != null && nm.canPostPromotedNotifications();
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 系统是否已经把本应用的通知提升为实时活动（FLAG_PROMOTED_ONGOING）。
     * Android 16 GA / 部分厂商旧模型可能不置该标记，所以另有用户手动确认兜底。
     */
    public static boolean hasActivePromotedNotification(Context ctx) {
        if (Build.VERSION.SDK_INT < 36) return false;
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return false;
            StatusBarNotification[] active = nm.getActiveNotifications();
            if (active == null) return false;
            for (StatusBarNotification sbn : active) {
                if (sbn == null) continue;
                if (!ctx.getPackageName().equals(sbn.getPackageName())) continue;
                if (sbn.getId() != NOTIFICATION_ID) continue;
                // Notification.FLAG_PROMOTED_ONGOING = 262144 (API 36)
                if ((sbn.getNotification().flags & 262144) != 0) return true;
            }
        } catch (Throwable ignore) { }
        return false;
    }

    /** 流体云 / 实时活动是否已确认可用：系统已提升，或用户已手动确认看到可点击卡片。 */
    public static boolean isFluidCloudConfirmed(Context ctx) {
        if (Build.VERSION.SDK_INT < 36) return false;
        Prefs p = new Prefs(ctx);
        if (!p.getFlowCloudEnabled()) return false;
        return hasActivePromotedNotification(ctx) || p.getCloudConfirmed();
    }

    public static boolean isColorOsFamily() {
        String s = ((Build.MANUFACTURER == null ? "" : Build.MANUFACTURER) + " "
                + (Build.BRAND == null ? "" : Build.BRAND) + " "
                + (Build.DISPLAY == null ? "" : Build.DISPLAY)).toLowerCase(Locale.ROOT);
        return s.contains("oppo") || s.contains("oneplus") || s.contains("realme") || s.contains("coloros");
    }

    public static String statusSummary(Context ctx) {
        Prefs p = new Prefs(ctx);
        if (Build.VERSION.SDK_INT < 36) {
            return "当前系统 Android " + Build.VERSION.RELEASE
                    + "，低于 Android 16：显示普通常驻通知；点通知可展开悬浮窗，通知按钮可直接「读屏取题 / 截图取题 / 下一题」。升级 ColorOS 16 后，流体云可用同样的点击方式操作。";
        }
        if (!p.getFlowCloudEnabled()) {
            return "「流体云 / 实时活动」已关闭，当前只显示普通常驻通知（同样可点按通知展开和操作悬浮窗）。";
        }
        boolean promoted = hasActivePromotedNotification(ctx);
        boolean manual = p.getCloudConfirmed();
        String state;
        if (isNewPromotionModel()) {
            if (canPostPromoted(ctx)) {
                state = promoted ? "系统已提升为实时活动，流体云 / 状态栏卡片正在显示。" : "实时活动权限已就绪。";
            } else {
                return "系统当前未允许本应用发布实时活动。可到「通知设置」里允许实时活动 / 流体云，或检查是否被系统管家限制。";
            }
        } else if (promoted) {
            state = "系统已提升为实时活动，" + (isColorOsFamily() ? "OPPO 流体云 / 状态栏卡片" : "状态栏实时活动卡片") + "正在显示。";
        } else if (manual) {
            state = "你已确认流体云 / 实时活动卡片正常显示。";
        } else {
            state = (isColorOsFamily() ? "已按 ColorOS 16 流体云方式请求展示。" : "已按 Android 16 实时活动方式请求展示。")
                    + " 若已看到可点击卡片，请在下方勾选「我确认流体云已正常显示」。";
        }
        return state + " 点卡片可展开悬浮窗，卡片按钮可直接「读屏取题 / 截图取题 / 下一题」；隐藏后答案摘要也会显示在卡片上。";
    }

    public static Notification buildStatus(Context ctx, String shortText, String title, String detail,
                                           boolean flowCloudEnabled) {
        ensureChannel(ctx);
        Prefs p = new Prefs(ctx);
        String summary = "已答 " + p.getTotalAnswered() + " 题 · 题库 " + QuestionBank.get(ctx).count() + " 题";
        // 点击流体云胶囊 / 通知卡片：不是打开主页，而是直接把正在运行的悬浮窗展开并置顶。
        PendingIntent pi = serviceIntent(ctx, OverlayService.ACTION_SHOW_OVERLAY, 900);

        Notification.Builder b = new Notification.Builder(ctx, CHANNEL_ID);
        b.setSmallIcon(R.drawable.ic_stat_quiz)
                .setContentTitle("答题助手 · " + title)
                .setContentText(detail)
                .setSubText(summary)
                .setContentIntent(pi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSound(null)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_STATUS)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setColor(0xFFC94A2B)
                .setStyle(new Notification.BigTextStyle().bigText(detail));

        // v2.1：可点击的流体云 / 实时活动。CDD 要求实时活动只展示标准 Notification.Action，
        // 这里放置三个直接操控悬浮窗的动作；点按后自动展开悬浮窗并执行，不需要再进 App 主页。
        b.addAction(action(ctx, R.drawable.ic_action_read, "读屏取题",
                OverlayService.ACTION_REMOTE_READ, 901));
        b.addAction(action(ctx, R.drawable.ic_action_shot, "截图取题",
                OverlayService.ACTION_REMOTE_SHOT, 902));
        b.addAction(action(ctx, R.drawable.ic_action_next, "下一题",
                OverlayService.ACTION_REMOTE_NEXT, 903));

        boolean live = flowCloudEnabled && Build.VERSION.SDK_INT >= 36;
        if (live) {
            try {
                boolean newModel = isNewPromotionModel();
                // 两代模型判定相反：36.0 / ColorOS 16 要 colorized=true；36.1+ 要 colorized=false + request 位。
                b.setColorized(!newModel);
                b.setShortCriticalText(shortText == null ? "待机" : shortText);
                Bundle ex = new Bundle();
                ex.putBoolean(EXTRA_REQUEST_PROMOTED, true);
                ex.putBoolean(EXTRA_COLORIZED, !newModel);
                b.addExtras(ex);
            } catch (Throwable t) {
                Log.w("QuizMate", "live update extras failed, fallback to normal notification", t);
            }
        }
        Notification n = b.build();
        if (live && Build.VERSION.SDK_INT >= 36) {
            try {
                Log.i("QuizMate", "live notification newModel=" + isNewPromotionModel()
                        + " promotable=" + n.hasPromotableCharacteristics()
                        + " canPost=" + canPostPromoted(ctx) + " short=" + shortText);
            } catch (Throwable ignore) { }
        }
        return n;
    }

    private static Notification.Action action(Context ctx, int iconRes, String title,
                                              String action, int requestCode) {
        return new Notification.Action.Builder(
                Icon.createWithResource(ctx, iconRes),
                title,
                serviceIntent(ctx, action, requestCode)).build();
    }

    private static PendingIntent serviceIntent(Context ctx, String action, int requestCode) {
        Intent i = new Intent(ctx, OverlayService.class);
        i.setAction(action);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getForegroundService(ctx, requestCode, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
