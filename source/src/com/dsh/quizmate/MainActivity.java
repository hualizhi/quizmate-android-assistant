package com.dsh.quizmate;

import android.Manifest;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** v2.0 工作台：状态总览、准备清单、启动悬浮窗和快捷入口。 */
public class MainActivity extends Activity {

    private Prefs prefs;
    private TextView tvAnswerCount, tvBankCount;
    private TextView badgeAcc, badgeOverlay, badgeApi, badgeNoti;
    private TextView tvAccStatus, tvOverlayStatus, tvApiStatus, tvNotiStatus;
    private TextView tvAccAction, tvOverlayAction, tvApiAction, tvNotiAction;
    private TextView btnOverlayMain, btnStopOverlay;
    private TextView tvBankSubtitle, tvFlowSubtitle;
    private TextView tvHeroVersion;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        QuizEngine.get().attach(this);
        if (!prefs.getDisclaimerAccepted()) {
            startActivity(new Intent(this, DisclaimerActivity.class));
        }
        setContentView(buildUi());
        askNotificationPermissionIfNeeded();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private View buildUi() {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setBackground(Ui.screenBg(this));
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout root = Ui.vertical(this);
        root.setPadding(Ui.dp(this, 20), Ui.dp(this, 24), Ui.dp(this, 20), Ui.dp(this, 40));

        // ---------- Hero
        LinearLayout hero = Ui.horizontal(this);
        hero.setGravity(Gravity.TOP);
        TextView mark = Ui.text(this, "答", 23f, Ui.ACCENT_INK, Ui.W_BOLD);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(Ui.gradient(new int[]{0xFFE26A45, Ui.ACCENT}, GradientDrawable.Orientation.TL_BR,
                this, 17f, 0f, 0));
        hero.addView(mark, new LinearLayout.LayoutParams(Ui.dp(this, 54), Ui.dp(this, 54)));

        LinearLayout heroCol = Ui.vertical(this);
        TextView overline = Ui.text(this, "QUIZMATE  ·  学习工作台", 10f, Ui.ACCENT, Ui.W_BOLD);
        overline.setLetterSpacing(0.15f);
        heroCol.addView(overline);

        LinearLayout titleRow = Ui.horizontal(this);
        TextView title = Ui.text(this, "答题助手", 28f, Ui.TEXT, Ui.W_BOLD);
        titleRow.addView(title);
        tvHeroVersion = Ui.pill(this, "v" + Ui.versionName(this), Ui.DIM, Ui.SURFACE_3);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.leftMargin = Ui.dp(this, 10);
        titleRow.addView(tvHeroVersion, vlp);
        LinearLayout.LayoutParams trlp = Ui.matchWrap();
        trlp.topMargin = Ui.dp(this, 7);
        heroCol.addView(titleRow, trlp);

        TextView sub = Ui.text(this, "取题 · 作答 · 归档，一次做完", 12.5f, Ui.DIM, Ui.W_REGULAR);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(this, 7);
        heroCol.addView(sub, slp);

        LinearLayout.LayoutParams hclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        hclp.leftMargin = Ui.dp(this, 15);
        hero.addView(heroCol, hclp);
        root.addView(hero, Ui.matchWrap());

        // ---------- Stats
        LinearLayout stats = Ui.horizontal(this);
        stats.setBackground(Ui.cardBg(this));
        stats.setPadding(Ui.dp(this, 16), Ui.dp(this, 15), Ui.dp(this, 16), Ui.dp(this, 15));
        LinearLayout.LayoutParams stlp = Ui.matchWrap();
        stlp.topMargin = Ui.dp(this, 24);
        root.addView(stats, stlp);

        LinearLayout answerCol = Ui.vertical(this);
        answerCol.addView(Ui.text(this, "累计已答", 11f, Ui.FAINT, Ui.W_MEDIUM));
        LinearLayout countRow = Ui.horizontal(this);
        countRow.setGravity(Gravity.BOTTOM);
        tvAnswerCount = Ui.text(this, "0", 31f, Ui.TEXT, Ui.W_BOLD);
        countRow.addView(tvAnswerCount);
        TextView unit1 = Ui.text(this, "题", 12f, Ui.DIM, Ui.W_REGULAR);
        LinearLayout.LayoutParams u1lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        u1lp.leftMargin = Ui.dp(this, 5);
        u1lp.bottomMargin = Ui.dp(this, 5);
        countRow.addView(unit1, u1lp);
        LinearLayout.LayoutParams crlp = Ui.matchWrap();
        crlp.topMargin = Ui.dp(this, 4);
        answerCol.addView(countRow, crlp);

        TextView clear = Ui.text(this, "清零", 11f, Ui.DIM, Ui.W_MEDIUM);
        clear.setGravity(Gravity.CENTER);
        clear.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        GradientDrawable cg = Ui.round(0xFFF1E8DB, this, 999f);
        cg.setStroke(Ui.dp(this, 1), Ui.STROKE);
        clear.setBackground(Ui.ripple(cg, 0x221E1A17));
        clear.setClickable(true);
        clear.setOnClickListener(v -> confirmClearCount());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(this, 7);
        answerCol.addView(clear, clp);
        stats.addView(answerCol, Ui.weight(1f));

        View sep = new View(this);
        sep.setBackgroundColor(Ui.STROKE);
        LinearLayout.LayoutParams seplp = new LinearLayout.LayoutParams(Math.max(1, Ui.dp(this, 1)), Ui.dp(this, 68));
        seplp.leftMargin = Ui.dp(this, 12);
        seplp.rightMargin = Ui.dp(this, 16);
        stats.addView(sep, seplp);

        LinearLayout bankCol = Ui.vertical(this);
        bankCol.addView(Ui.text(this, "本地题库", 11f, Ui.FAINT, Ui.W_MEDIUM));
        LinearLayout bankRow = Ui.horizontal(this);
        bankRow.setGravity(Gravity.BOTTOM);
        tvBankCount = Ui.text(this, "0", 31f, Ui.TEXT, Ui.W_BOLD);
        bankRow.addView(tvBankCount);
        TextView unit2 = Ui.text(this, "道", 12f, Ui.DIM, Ui.W_REGULAR);
        LinearLayout.LayoutParams u2lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        u2lp.leftMargin = Ui.dp(this, 5);
        u2lp.bottomMargin = Ui.dp(this, 5);
        bankRow.addView(unit2, u2lp);
        LinearLayout.LayoutParams brlp = Ui.matchWrap();
        brlp.topMargin = Ui.dp(this, 4);
        bankCol.addView(bankRow, brlp);

        TextView bankManage = Ui.text(this, "打开题库  ›", 11.5f, Ui.ACCENT, Ui.W_MEDIUM);
        bankManage.setPadding(0, Ui.dp(this, 7), 0, 0);
        bankManage.setClickable(true);
        bankManage.setOnClickListener(v -> openBank());
        bankCol.addView(bankManage);
        stats.addView(bankCol, Ui.weight(1f));

        // ---------- Overlay control
        LinearLayout overlayRow = Ui.horizontal(this);
        btnOverlayMain = Ui.button(this, "启动悬浮窗", Ui.BTN_PRIMARY);
        btnOverlayMain.setOnClickListener(v -> {
            if (OverlayService.running) {
                toast("悬浮窗正在运行");
                return;
            }
            startOverlay();
        });
        overlayRow.addView(btnOverlayMain, Ui.weight(1f));
        btnStopOverlay = Ui.button(this, "关闭", Ui.BTN_DANGER);
        btnStopOverlay.setOnClickListener(v -> stopOverlay());
        LinearLayout.LayoutParams stp = new LinearLayout.LayoutParams(Ui.dp(this, 86), Ui.dp(this, 50));
        stp.leftMargin = Ui.dp(this, 8);
        overlayRow.addView(btnStopOverlay, stp);
        LinearLayout.LayoutParams orlp = Ui.matchWrap();
        orlp.topMargin = Ui.dp(this, 16);
        root.addView(overlayRow, orlp);

        TextView overlayHint = Ui.text(this, "启动后切到作业页面，点悬浮窗上的「读屏取题」。", 11.5f, Ui.FAINT, Ui.W_REGULAR);
        LinearLayout.LayoutParams ohlp = Ui.matchWrap();
        ohlp.topMargin = Ui.dp(this, 9);
        root.addView(overlayHint, ohlp);

        // ---------- Readiness
        addSectionHeader(root, "运行前检查", "三步准备就绪即可使用");

        LinearLayout checkCard = Ui.vertical(this);
        checkCard.setBackground(Ui.cardBg(this));
        checkCard.setPadding(Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2));
        LinearLayout.LayoutParams cclp = Ui.matchWrap();
        cclp.topMargin = Ui.dp(this, 10);
        root.addView(checkCard, cclp);

        BadgeRefs accRefs = addCheckRow(checkCard, "1", "无障碍服务", "读取屏幕题目并执行自动点击 / 填写", false);
        badgeAcc = accRefs.badge; tvAccStatus = accRefs.status; tvAccAction = accRefs.action;
        accRefs.row.setOnClickListener(v -> openAccessibilitySettings());
        addDivider(checkCard);

        BadgeRefs ovRefs = addCheckRow(checkCard, "2", "悬浮窗权限", "把答案卡片显示在作业页面之上", false);
        badgeOverlay = ovRefs.badge; tvOverlayStatus = ovRefs.status; tvOverlayAction = ovRefs.action;
        ovRefs.row.setOnClickListener(v -> openOverlayPermission());
        addDivider(checkCard);

        BadgeRefs apiRefs = addCheckRow(checkCard, "AI", "模型接口", "填 API Key，选择文字 / 视觉模型", true);
        badgeApi = apiRefs.badge; tvApiStatus = apiRefs.status; tvApiAction = apiRefs.action;
        apiRefs.row.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        addDivider(checkCard);

        BadgeRefs notiRefs = addCheckRow(checkCard, "3", "通知与状态", "常驻状态通知；Android 16+ 可上流体云", false);
        badgeNoti = notiRefs.badge; tvNotiStatus = notiRefs.status; tvNotiAction = notiRefs.action;
        notiRefs.row.setOnClickListener(v -> onNotificationRowClick());

        // ---------- Tools
        addSectionHeader(root, "工具与设置", "题库、模型与状态适配");

        LinearLayout tools = Ui.vertical(this);
        tools.setBackground(Ui.cardBg(this));
        tools.setPadding(Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2));
        LinearLayout.LayoutParams tlp = Ui.matchWrap();
        tlp.topMargin = Ui.dp(this, 10);
        root.addView(tools, tlp);

        LinearLayout r1 = addToolRow(tools, "AI", "模型与配置", "接口、模型、提示词与作答行为");
        r1.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        addDivider(tools);

        LinearLayout r2 = addToolRow(tools, "库", "题库与 Word 导出", "");
        tvBankSubtitle = (TextView) r2.getTag(R.id.tag_subtitle);
        r2.setOnClickListener(v -> openBank());
        addDivider(tools);

        LinearLayout r3 = addToolRow(tools, "云", "流体云与状态通知", "");
        tvFlowSubtitle = (TextView) r3.getTag(R.id.tag_subtitle);
        r3.setOnClickListener(v -> openNotificationSettings());
        addDivider(tools);

        LinearLayout r4 = addToolRow(tools, "i", "免责声明与作者", "软件性质、数据与权限说明");
        r4.setOnClickListener(v -> startActivity(new Intent(this, DisclaimerActivity.class)));

        // ---------- Usage
        LinearLayout tipCard = Ui.vertical(this);
        tipCard.setBackground(Ui.round(0xFFF8EDE2, this, 20f));
        tipCard.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
        LinearLayout.LayoutParams tipLp = Ui.matchWrap();
        tipLp.topMargin = Ui.dp(this, 22);
        root.addView(tipCard, tipLp);
        TextView tipTitle = Ui.text(this, "使用顺序", 12.5f, Ui.ACCENT, Ui.W_BOLD);
        tipCard.addView(tipTitle);
        TextView tip = Ui.text(this,
                "① 完成上面的检查并启动悬浮窗\n② 切到作业页面，点「读屏取题」\n③ 在「工具」里存入题库、导出 Word 或清零计数",
                12.5f, Ui.DIM, Ui.W_REGULAR);
        tip.setLineSpacing(Ui.dp(this, 5), 1f);
        LinearLayout.LayoutParams tipBlp = Ui.matchWrap();
        tipBlp.topMargin = Ui.dp(this, 8);
        tipCard.addView(tip, tipBlp);

        TextView footer = Ui.text(this, "v" + Ui.versionName(this) + "  ·  本地题库  ·  Word 导出  ·  Android 16 实时活动", 10f, Ui.FAINT, Ui.W_REGULAR);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams flp = Ui.matchWrap();
        flp.topMargin = Ui.dp(this, 24);
        root.addView(footer, flp);

        sv.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return sv;
    }

    private void addSectionHeader(LinearLayout root, String title, String hint) {
        LinearLayout row = Ui.horizontal(this);
        row.setGravity(Gravity.BOTTOM);
        TextView t = Ui.text(this, title, 15.5f, Ui.TEXT, Ui.W_BOLD);
        row.addView(t, Ui.weight(1f));
        TextView h = Ui.text(this, hint, 10.5f, Ui.FAINT, Ui.W_REGULAR);
        row.addView(h);
        LinearLayout.LayoutParams lp = Ui.matchWrap();
        lp.topMargin = Ui.dp(this, 25);
        root.addView(row, lp);
    }

    private static final class BadgeRefs {
        LinearLayout row;
        TextView badge, title, status, action;
    }

    private BadgeRefs addCheckRow(LinearLayout parent, String badgeText, String title, String desc, boolean aiBadge) {
        BadgeRefs r = new BadgeRefs();
        r.row = Ui.horizontal(this);
        r.row.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        r.row.setBackground(Ui.ripple(Ui.round(0, this, 18f), 0x221E1A17));
        r.row.setClickable(true);

        r.badge = Ui.text(this, badgeText, aiBadge ? 10.5f : 11.5f, Ui.DIM, Ui.W_BOLD);
        r.badge.setGravity(Gravity.CENTER);
        r.badge.setBackground(Ui.round(0xFFEFE5D7, this, 999f));
        r.row.addView(r.badge, new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30)));

        LinearLayout col = Ui.vertical(this);
        r.title = Ui.text(this, title, 14f, Ui.TEXT, Ui.W_MEDIUM);
        col.addView(r.title);
        r.status = Ui.text(this, desc, 11.5f, Ui.FAINT, Ui.W_REGULAR);
        r.status.setLineSpacing(Ui.dp(this, 2), 1f);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(this, 4);
        col.addView(r.status, slp);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Ui.dp(this, 11);
        r.row.addView(col, clp);

        r.action = Ui.text(this, "去开启", 11.5f, Ui.ACCENT, Ui.W_MEDIUM);
        r.action.setGravity(Gravity.CENTER);
        r.action.setPadding(Ui.dp(this, 9), Ui.dp(this, 6), Ui.dp(this, 9), Ui.dp(this, 6));
        r.action.setBackground(Ui.round(0xFFFBE5DC, this, 999f));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.leftMargin = Ui.dp(this, 8);
        r.row.addView(r.action, alp);
        parent.addView(r.row, Ui.matchWrap());
        return r;
    }

    private void addDivider(LinearLayout parent) {
        View line = new View(this);
        line.setBackgroundColor(0xFFE6DAC9);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(this, 1)));
        lp.leftMargin = Ui.dp(this, 55);
        lp.rightMargin = Ui.dp(this, 14);
        parent.addView(line, lp);
    }

    private LinearLayout addToolRow(LinearLayout parent, String iconText, String title, String subtitle) {
        LinearLayout row = Ui.horizontal(this);
        row.setPadding(Ui.dp(this, 13), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        row.setBackground(Ui.ripple(Ui.round(0, this, 18f), 0x221E1A17));
        row.setClickable(true);
        TextView icon = Ui.text(this, iconText, iconText.length() > 1 ? 10.5f : 12f, Ui.ACCENT, Ui.W_BOLD);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(Ui.round(0xFFFBE5DC, this, 11f));
        row.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36)));
        LinearLayout col = Ui.vertical(this);
        col.addView(Ui.text(this, title, 14f, Ui.TEXT, Ui.W_MEDIUM));
        TextView sub = Ui.text(this, subtitle, 11.5f, Ui.FAINT, Ui.W_REGULAR);
        sub.setLineSpacing(Ui.dp(this, 2), 1f);
        sub.setTextColor(Ui.FAINT);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(this, 4);
        col.addView(sub, slp);
        row.setTag(R.id.tag_subtitle, sub);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Ui.dp(this, 12);
        row.addView(col, clp);
        TextView arrow = Ui.text(this, "›", 22f, Ui.FAINT, Ui.W_REGULAR);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.leftMargin = Ui.dp(this, 8);
        row.addView(arrow, alp);
        parent.addView(row, Ui.matchWrap());
        return row;
    }

    private void setBadge(TextView badge, boolean ok, String original, boolean warn) {
        if (badge == null) return;
        badge.setText(ok ? "✓" : original);
        int color = ok ? Ui.OK : (warn ? Ui.BUSY : Ui.DIM);
        GradientDrawable g = Ui.round(ok ? 0xFFDCE8FC : (warn ? 0xFFFBEBD7 : 0xFFEFE5D7), this, 999f);
        badge.setBackground(g);
        badge.setTextColor(color);
    }

    private void setAction(TextView action, String text, boolean needsAction) {
        if (action == null) return;
        action.setText(text);
        action.setTextColor(needsAction ? Ui.ACCENT : Ui.FAINT);
        action.setBackground(Ui.round(needsAction ? 0xFFFBE5DC : 0xFFEDE4D6, this, 999f));
    }

    private void refresh() {
        boolean acc = isAccessibilityEnabled();
        setBadge(badgeAcc, acc, "1", false);
        tvAccStatus.setText(acc ? "已开启，可以读取题目并执行操作" : "未开启，必须开启后才能取题和自动操作");
        tvAccStatus.setTextColor(acc ? Ui.OK : Ui.DIM);
        setAction(tvAccAction, acc ? "管理" : "去开启", !acc);

        boolean ov = Settings.canDrawOverlays(this);
        setBadge(badgeOverlay, ov, "2", false);
        tvOverlayStatus.setText(ov ? "已授予，可以显示答案悬浮窗" : "未授予，悬浮窗会创建失败");
        tvOverlayStatus.setTextColor(ov ? Ui.OK : Ui.DIM);
        setAction(tvOverlayAction, ov ? "管理" : "去开启", !ov);

        boolean key = prefs.getApiKey() != null && !prefs.getApiKey().trim().isEmpty();
        setBadge(badgeApi, key, "AI", false);
        tvApiStatus.setText(key
                ? "已填写 " + mask(prefs.getApiKey()) + " · " + prefs.getTextModel()
                : "未填写 API Key，先到「模型与配置」里完成");
        tvApiStatus.setTextColor(key ? Ui.OK : Ui.DIM);
        setAction(tvApiAction, key ? "管理" : "去配置", !key);

        boolean noti = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        setBadge(badgeNoti, noti, "3", !noti);
        if (noti) {
            tvNotiStatus.setText(Build.VERSION.SDK_INT >= 36
                    ? "通知可用 · " + LiveUpdates.statusSummary(this)
                    : "通知已就绪 · 普通常驻通知；升级 ColorOS 16 后可接入流体云");
            tvNotiStatus.setTextColor(Ui.DIM);
        } else {
            tvNotiStatus.setText("未允许通知：状态栏 / 流体云不会显示作答进度");
            tvNotiStatus.setTextColor(Ui.DIM);
        }
        setAction(tvNotiAction, noti ? "设置" : "允许", !noti);

        int answered = prefs.getTotalAnswered();
        int bank = QuestionBank.get(this).count();
        tvAnswerCount.setText(String.valueOf(answered));
        tvBankCount.setText(String.valueOf(bank));

        if (tvHeroVersion != null) tvHeroVersion.setText("v" + Ui.versionName(this));
        if (tvBankSubtitle != null) {
            tvBankSubtitle.setText(bank == 0
                    ? "作业记录收录 · 查看题库与导出 .docx"
                    : "已收录 " + bank + " 道 · 作业记录收录、管理并导出 Word");
        }
        if (tvFlowSubtitle != null) {
            tvFlowSubtitle.setText(LiveUpdates.statusSummary(this));
            tvFlowSubtitle.setMaxLines(3);
        }

        boolean running = OverlayService.running;
        if (running) {
            btnOverlayMain.setText("✓  悬浮窗运行中");
            btnOverlayMain.setTextColor(Ui.ACCENT);
            btnOverlayMain.setBackground(Ui.buttonBg(this, Ui.BTN_SOFT));
            btnStopOverlay.setVisibility(View.VISIBLE);
        } else {
            btnOverlayMain.setText("启动悬浮窗");
            btnOverlayMain.setTextColor(Ui.ACCENT_INK);
            btnOverlayMain.setBackground(Ui.buttonBg(this, Ui.BTN_PRIMARY));
            btnStopOverlay.setVisibility(View.GONE);
        }
    }

    private void confirmClearCount() {
        int count = prefs.getTotalAnswered();
        if (count <= 0) {
            toast("已答计数已经是 0");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("清零答题计数")
                .setMessage("将把累计已答从 " + count + " 清零。\n题库、模型配置和连答上限都不会受影响。")
                .setNegativeButton("取消", null)
                .setPositiveButton("清零", (d, w) -> {
                    QuizEngine.get().resetAnswerCounters();
                    refresh();
                    toast("已答计数已清零");
                })
                .show();
    }

    private void startOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            toast("请先授予悬浮窗权限");
            openOverlayPermission();
            return;
        }
        try {
            Intent i = new Intent(this, OverlayService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(i);
            else startService(i);
            toast("悬浮窗已启动，切到作业页面点「读屏取题」");
            btnOverlayMain.postDelayed(this::refresh, 450);
        } catch (Throwable t) {
            toast("启动失败：" + t.getMessage());
        }
    }

    private void stopOverlay() {
        try {
            stopService(new Intent(this, OverlayService.class));
            toast("已关闭悬浮窗");
            btnOverlayMain.postDelayed(this::refresh, 350);
        } catch (Throwable t) {
            toast("关闭失败：" + t.getMessage());
        }
    }

    private void openBank() {
        startActivity(new Intent(this, QuestionBankActivity.class));
    }

    private void openAccessibilitySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } catch (Throwable t) {
            toast("打不开无障碍设置，请到系统设置里手动开启");
        }
    }

    private void openOverlayPermission() {
        if (Settings.canDrawOverlays(this)) {
            toast("悬浮窗权限已授予");
            return;
        }
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        } catch (Throwable t) {
            toast("打不开悬浮窗权限设置");
        }
    }

    private void openNotificationSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(i);
        } catch (Throwable t) {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())));
            } catch (Throwable t2) {
                toast("打不开通知设置");
            }
        }
    }

    private void onNotificationRowClick() {
        boolean granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        if (!granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        } else {
            openNotificationSettings();
        }
    }

    private String mask(String k) {
        if (k == null || k.length() <= 8) return "已设置";
        return k.substring(0, 4) + "…" + k.substring(k.length() - 4);
    }

    private boolean isAccessibilityEnabled() {
        try {
            AccessibilityManager am = (AccessibilityManager) getSystemService(Context.ACCESSIBILITY_SERVICE);
            if (am != null) {
                List<AccessibilityServiceInfo> list = am.getEnabledAccessibilityServiceList(
                        AccessibilityServiceInfo.FEEDBACK_ALL_MASK);
                if (list != null) {
                    for (AccessibilityServiceInfo info : list) {
                        ResolveInfo ri = info.getResolveInfo();
                        if (ri != null && ri.serviceInfo != null
                                && getPackageName().equals(ri.serviceInfo.packageName)
                                && QuizAccessibilityService.class.getName().equals(ri.serviceInfo.name)) {
                            return true;
                        }
                    }
                }
            }
        } catch (Throwable ignore) { }
        try {
            int enabled = Settings.Secure.getInt(getContentResolver(),
                    Settings.Secure.ACCESSIBILITY_ENABLED);
            if (enabled != 1) return false;
            String service = getPackageName() + "/" + QuizAccessibilityService.class.getName();
            String settingValue = Settings.Secure.getString(getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (settingValue == null) return false;
            TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
            splitter.setString(settingValue);
            while (splitter.hasNext()) {
                String s = splitter.next();
                if (s.equalsIgnoreCase(service)
                        || s.equalsIgnoreCase(getPackageName() + "/.QuizAccessibilityService")) return true;
            }
        } catch (Throwable ignore) { }
        return false;
    }

    private void askNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
            }
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
