package com.dsh.quizmate;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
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
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/** 题库管理：自动/手动收录的题目都在这里，可单题删除、清空、导出真正的 Word (.docx)。 */
public class QuestionBankActivity extends Activity {

    private static final int REQ_EXPORT_DOCX = 3401;
    private static final int PAGE_SIZE = 60;

    private Prefs prefs;
    private QuestionBank bank;
    private LinearLayout listContainer;
    private TextView tvCount, tvSummaryHint, tvListHint, tvActionStatus, tvClearAll;
    private TextView tvAutoToggle, tvReasoningToggle;
    private int visibleLimit = PAGE_SIZE;
    private final HashSet<String> expanded = new HashSet<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        bank = QuestionBank.get(this);
        setContentView(buildUi());
        renderList();
    }

    @Override
    protected void onResume() {
        super.onResume();
        renderList();
    }

    private View buildUi() {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setBackground(Ui.screenBg(this));
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout root = Ui.vertical(this);
        root.setPadding(Ui.dp(this, 20), Ui.dp(this, 14), Ui.dp(this, 20), Ui.dp(this, 44));

        root.addView(Ui.topBar(this, "题库与导出", "本地保存 · 可编辑 Word", this::finish, null), Ui.matchWrap());

        // Hero count card
        LinearLayout hero = Ui.vertical(this);
        hero.setBackground(Ui.gradient(new int[]{0xFFFFF6EC, 0xFFF8E9DA}, GradientDrawable.Orientation.TL_BR,
                this, 22f, 1f, 0xFFE7C3AE));
        hero.setPadding(Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 16));
        LinearLayout.LayoutParams hlp = Ui.matchWrap();
        hlp.topMargin = Ui.dp(this, 18);
        root.addView(hero, hlp);

        LinearLayout countLine = Ui.horizontal(this);
        countLine.setGravity(Gravity.BOTTOM);
        tvCount = Ui.text(this, "0", 36f, Ui.ACCENT, Ui.W_BOLD);
        countLine.addView(tvCount);
        TextView unit = Ui.text(this, "道题", 13f, Ui.DIM, Ui.W_MEDIUM);
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ulp.leftMargin = Ui.dp(this, 7);
        ulp.bottomMargin = Ui.dp(this, 6);
        countLine.addView(unit, ulp);
        hero.addView(countLine);

        tvSummaryHint = Ui.text(this, "题目、选项、答案与解析保存在本机，不会上传。", 12f, Ui.DIM, Ui.W_REGULAR);
        tvSummaryHint.setLineSpacing(Ui.dp(this, 3), 1f);
        LinearLayout.LayoutParams shlp = Ui.matchWrap();
        shlp.topMargin = Ui.dp(this, 8);
        hero.addView(tvSummaryHint, shlp);

        // Settings / export card
        LinearLayout controls = Ui.vertical(this);
        controls.setBackground(Ui.cardBg(this));
        controls.setPadding(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 16), Ui.dp(this, 14));
        LinearLayout.LayoutParams clp = Ui.matchWrap();
        clp.topMargin = Ui.dp(this, 14);
        root.addView(controls, clp);

        LinearLayout autoRow = buildToggleRow("答完自动收录", "每题自动存入；重复题目只更新答案",
                prefs.getAutoRecord(), v -> prefs.setAutoRecord(v));
        tvAutoToggle = (TextView) autoRow.getTag(R.id.tag_toggle);
        controls.addView(autoRow);
        addRowDivider(controls);

        LinearLayout reasonRow = buildToggleRow("Word 包含解题过程", "关闭后不导出推理过程，文档更精简",
                prefs.getExportReasoning(), v -> prefs.setExportReasoning(v));
        tvReasoningToggle = (TextView) reasonRow.getTag(R.id.tag_toggle);
        controls.addView(reasonRow);
        addRowDivider(controls);

        LinearLayout shotRow = buildToggleRow("收录答案时附带截图", "图片多或文字读不全时使用；需可用的视觉模型",
                prefs.getRecordScreenshot(), v -> prefs.setRecordScreenshot(v));
        controls.addView(shotRow);
        addRowDivider(controls);

        // v2.1 新入口说明：从已有参考答案的作业记录页直接收录（真正执行入口在悬浮窗工具托盘）
        LinearLayout recordBox = Ui.vertical(this);
        recordBox.setBackground(Ui.round(0xFFF8EADD, this, 16f));
        recordBox.setPadding(Ui.dp(this, 13), Ui.dp(this, 12), Ui.dp(this, 13), Ui.dp(this, 12));
        LinearLayout.LayoutParams rblp = Ui.matchWrap();
        rblp.topMargin = Ui.dp(this, 12);
        controls.addView(recordBox, rblp);
        TextView rt = Ui.text(this, "有参考答案的作业记录？直接收录", 13f, Ui.ACCENT, Ui.W_BOLD);
        recordBox.addView(rt);
        TextView rd = Ui.text(this,
                "切到带「参考答案 / 正确答案」的作业记录页，点悬浮窗「工具 → 收录答案」。只抄录页面已有的题干、答案与解析，不由模型解题、不修改页面答案。",
                11.5f, Ui.DIM, Ui.W_REGULAR);
        rd.setLineSpacing(Ui.dp(this, 2), 1f);
        LinearLayout.LayoutParams rdlp = Ui.matchWrap();
        rdlp.topMargin = Ui.dp(this, 6);
        recordBox.addView(rd, rdlp);
        TextView btnRecordEntry = Ui.button(this, "启动悬浮窗，去收录", Ui.BTN_SOFT);
        btnRecordEntry.setTextColor(Ui.ACCENT);
        btnRecordEntry.setOnClickListener(v -> startOverlayForRecord());
        LinearLayout.LayoutParams relp = Ui.matchWrap();
        relp.topMargin = Ui.dp(this, 10);
        recordBox.addView(btnRecordEntry, relp);

        TextView exportHint = Ui.text(this, "导出为真正的 .docx，可用 Word / WPS 直接打开和编辑。", 11.5f, Ui.FAINT, Ui.W_REGULAR);
        exportHint.setLineSpacing(Ui.dp(this, 2), 1f);
        LinearLayout.LayoutParams ehlp = Ui.matchWrap();
        ehlp.topMargin = Ui.dp(this, 12);
        controls.addView(exportHint, ehlp);

        LinearLayout exportRow = Ui.horizontal(this);
        android.widget.TextView btnExport = Ui.button(this, "导出 Word…", Ui.BTN_PRIMARY);
        btnExport.setOnClickListener(v -> chooseExportLocation());
        exportRow.addView(btnExport, Ui.weight(1.15f));
        android.widget.TextView btnQuick = Ui.button(this, "快速存到下载", Ui.BTN_SECONDARY);
        btnQuick.setOnClickListener(v -> quickExport());
        LinearLayout.LayoutParams qlp = Ui.weight(1f);
        qlp.leftMargin = Ui.dp(this, 8);
        exportRow.addView(btnQuick, qlp);
        LinearLayout.LayoutParams erlp = Ui.matchWrap();
        erlp.topMargin = Ui.dp(this, 12);
        controls.addView(exportRow, erlp);

        tvActionStatus = Ui.text(this, "", 11.5f, Ui.DIM, Ui.W_REGULAR);
        tvActionStatus.setLineSpacing(Ui.dp(this, 2), 1f);
        tvActionStatus.setVisibility(View.GONE);
        LinearLayout.LayoutParams aslp = Ui.matchWrap();
        aslp.topMargin = Ui.dp(this, 10);
        controls.addView(tvActionStatus, aslp);

        // List header
        LinearLayout listHead = Ui.horizontal(this);
        TextView listTitle = Ui.text(this, "题目列表", 15.5f, Ui.TEXT, Ui.W_BOLD);
        listHead.addView(listTitle, Ui.weight(1f));
        tvClearAll = Ui.text(this, "清空题库", 11.5f, Ui.ERR, Ui.W_MEDIUM);
        tvClearAll.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        tvClearAll.setBackground(Ui.round(0xFFFCECE9, this, 999f));
        tvClearAll.setClickable(true);
        tvClearAll.setOnClickListener(v -> confirmClearAll());
        listHead.addView(tvClearAll);
        LinearLayout.LayoutParams lhlp = Ui.matchWrap();
        lhlp.topMargin = Ui.dp(this, 24);
        root.addView(listHead, lhlp);

        tvListHint = Ui.text(this, "最近收录在前", 11f, Ui.FAINT, Ui.W_REGULAR);
        LinearLayout.LayoutParams lhl2 = Ui.matchWrap();
        lhl2.topMargin = Ui.dp(this, 5);
        root.addView(tvListHint, lhl2);

        listContainer = Ui.vertical(this);
        LinearLayout.LayoutParams lclp = Ui.matchWrap();
        lclp.topMargin = Ui.dp(this, 10);
        root.addView(listContainer, lclp);

        sv.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return sv;
    }

    private interface BoolSetter { void set(boolean on); }

    private LinearLayout buildToggleRow(String title, String desc, boolean initial, BoolSetter setter) {
        final boolean[] state = new boolean[]{initial};
        LinearLayout row = Ui.horizontal(this);
        row.setPadding(0, Ui.dp(this, 13), 0, Ui.dp(this, 13));
        row.setBackground(Ui.ripple(Ui.round(0, this, 14f), 0x221E1A17));
        row.setClickable(true);

        LinearLayout col = Ui.vertical(this);
        col.addView(Ui.text(this, title, 14f, Ui.TEXT, Ui.W_MEDIUM));
        TextView d = Ui.text(this, desc, 11.5f, Ui.FAINT, Ui.W_REGULAR);
        d.setLineSpacing(Ui.dp(this, 2), 1f);
        LinearLayout.LayoutParams dlp = Ui.matchWrap();
        dlp.topMargin = Ui.dp(this, 4);
        col.addView(d, dlp);
        row.addView(col, Ui.weight(1f));

        final TextView toggle = Ui.text(this, "", 11f, Ui.DIM, Ui.W_BOLD);
        toggle.setGravity(Gravity.CENTER);
        toggle.setPadding(Ui.dp(this, 11), Ui.dp(this, 6), Ui.dp(this, 11), Ui.dp(this, 6));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = Ui.dp(this, 10);
        row.addView(toggle, tlp);
        row.setTag(R.id.tag_toggle, toggle);
        paintToggle(toggle, state[0]);
        row.setOnClickListener(v -> {
            state[0] = !state[0];
            paintToggle(toggle, state[0]);
            setter.set(state[0]);
        });
        return row;
    }

    private void paintToggle(TextView toggle, boolean on) {
        toggle.setText(on ? "已开启" : "已关闭");
        toggle.setTextColor(on ? Ui.ACCENT : Ui.FAINT);
        GradientDrawable g = Ui.round(on ? Ui.ACCENT_SOFT : Ui.SURFACE_3, this, 999f);
        g.setStroke(Ui.dp(this, 1), on ? 0xFFE6B5A0 : Ui.STROKE);
        toggle.setBackground(g);
    }

    private void addRowDivider(LinearLayout parent) {
        View v = new View(this);
        v.setBackgroundColor(0xFFE6DAC9);
        parent.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(this, 1))));
    }

    // ------------------------------------------------------------- 列表

    private void renderList() {
        if (listContainer == null) return;
        List<QuestionRecord> all = bank.all();
        int total = all.size();
        if (tvCount != null) tvCount.setText(String.valueOf(total));
        if (tvListHint != null) {
            tvListHint.setText(total == 0 ? "最近收录在前" : "最近收录在前 · 共 " + total + " 道 · 点题目卡片展开或收起");
        }
        if (tvClearAll != null) tvClearAll.setVisibility(total > 0 ? View.VISIBLE : View.GONE);
        listContainer.removeAllViews();

        if (total == 0) {
            LinearLayout empty = Ui.vertical(this);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setBackground(Ui.cardFlatBg(this));
            empty.setPadding(Ui.dp(this, 20), Ui.dp(this, 28), Ui.dp(this, 20), Ui.dp(this, 28));
            TextView icon = Ui.text(this, "库", 22f, Ui.ACCENT, Ui.W_BOLD);
            icon.setGravity(Gravity.CENTER);
            icon.setBackground(Ui.round(Ui.ACCENT_SOFT, this, 16f));
            empty.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 52)));
            TextView t = Ui.text(this, "题库还是空的", 16f, Ui.TEXT, Ui.W_BOLD);
            t.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tlp = Ui.matchWrap();
            tlp.topMargin = Ui.dp(this, 14);
            empty.addView(t, tlp);
            TextView d = Ui.text(this, "答完一道题会自动收录；也可以在悬浮窗「工具」里手动点「存入题库」。\n收录后回到这里就能导出 Word。",
                    12.5f, Ui.DIM, Ui.W_REGULAR);
            d.setGravity(Gravity.CENTER);
            d.setLineSpacing(Ui.dp(this, 4), 1f);
            LinearLayout.LayoutParams dlp = Ui.matchWrap();
            dlp.topMargin = Ui.dp(this, 8);
            empty.addView(d, dlp);
            listContainer.addView(empty, Ui.matchWrap());
            return;
        }

        int shown = Math.min(total, visibleLimit);
        for (int i = 0; i < shown; i++) {
            View card = buildRecordCard(all.get(i), i + 1);
            LinearLayout.LayoutParams lp = Ui.matchWrap();
            lp.bottomMargin = Ui.dp(this, 10);
            listContainer.addView(card, lp);
        }
        if (total > shown) {
            TextView more = Ui.button(this, "加载更多（还有 " + (total - shown) + " 道）", Ui.BTN_SECONDARY);
            more.setOnClickListener(v -> {
                visibleLimit += PAGE_SIZE;
                renderList();
            });
            listContainer.addView(more, Ui.matchWrap());
        }
    }

    private View buildRecordCard(final QuestionRecord r, int number) {
        final boolean isOpen = expanded.contains(r.id);
        LinearLayout card = Ui.vertical(this);
        card.setBackground(Ui.cardBg(this));
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));

        LinearLayout top = Ui.horizontal(this);
        TextView num = Ui.text(this, String.format(Locale.ROOT, "#%02d", number), 10.5f, Ui.ACCENT, Ui.W_BOLD);
        num.setGravity(Gravity.CENTER);
        num.setBackground(Ui.round(Ui.ACCENT_SOFT, this, 999f));
        num.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4));
        top.addView(num);

        int typeColor = typeColor(r);
        TextView type = Ui.text(this, r.typeLabel(), 10.5f, typeColor, Ui.W_MEDIUM);
        type.setGravity(Gravity.CENTER);
        type.setBackground(Ui.round(Ui.alpha(typeColor, 0x26), this, 999f));
        type.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = Ui.dp(this, 6);
        top.addView(type, tlp);

        TextView time = Ui.text(this, formatTime(r.updatedAt > 0 ? r.updatedAt : r.createdAt), 10.5f, Ui.FAINT, Ui.W_REGULAR);
        top.addView(time, Ui.weight(1f));

        TextView del = Ui.text(this, "删除", 11f, Ui.ERR, Ui.W_MEDIUM);
        del.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4));
        del.setBackground(Ui.ripple(Ui.round(0xFFFCECE9, this, 999f), 0x33B42318));
        del.setClickable(true);
        del.setOnClickListener(v -> confirmDelete(r));
        top.addView(del);
        card.addView(top, Ui.matchWrap());

        TextView q = Ui.text(this, safe(r.question), 14f, Ui.TEXT, Ui.W_MEDIUM);
        q.setLineSpacing(Ui.dp(this, 3), 1f);
        if (!isOpen) {
            q.setMaxLines(3);
            q.setEllipsize(TextUtils.TruncateAt.END);
        }
        LinearLayout.LayoutParams qlp = Ui.matchWrap();
        qlp.topMargin = Ui.dp(this, 10);
        card.addView(q, qlp);

        // Answer preview line (always visible)
        LinearLayout ansRow = Ui.horizontal(this);
        ansRow.setGravity(Gravity.TOP);
        TextView al = Ui.text(this, "答案", 10.5f, Ui.FAINT, Ui.W_MEDIUM);
        al.setPadding(0, Ui.dp(this, 2), 0, 0);
        ansRow.addView(al);
        TextView av = Ui.text(this, r.referenceAnswer(), 13.5f, Ui.ACCENT, Ui.W_MEDIUM);
        av.setLineSpacing(Ui.dp(this, 2), 1f);
        if (!isOpen) {
            av.setSingleLine(true);
            av.setEllipsize(TextUtils.TruncateAt.END);
        }
        LinearLayout.LayoutParams avlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        avlp.leftMargin = Ui.dp(this, 9);
        ansRow.addView(av, avlp);
        LinearLayout.LayoutParams arlp = Ui.matchWrap();
        arlp.topMargin = Ui.dp(this, 9);
        card.addView(ansRow, arlp);

        // Expanded details
        if (isOpen) {
            if (r.hasOptions()) {
                addDetailLabel(card, "选项");
                StringBuilder ops = new StringBuilder();
                for (int i = 0; i < r.options.size(); i++) {
                    if (i > 0) ops.append('\n');
                    ops.append(r.options.get(i));
                }
                TextView ov = Ui.text(this, ops.toString(), 12.5f, Ui.DIM, Ui.W_REGULAR);
                ov.setLineSpacing(Ui.dp(this, 3), 1f);
                ov.setPadding(Ui.dp(this, 10), Ui.dp(this, 2), 0, Ui.dp(this, 2));
                LinearLayout.LayoutParams olp = Ui.matchWrap();
                olp.topMargin = Ui.dp(this, 4);
                card.addView(ov, olp);
            }
            if (r.hasExplanation()) {
                addDetailLabel(card, "解析");
                TextView ev = Ui.text(this, r.explanation.trim(), 12.5f, Ui.DIM, Ui.W_REGULAR);
                ev.setLineSpacing(Ui.dp(this, 3), 1f);
                LinearLayout.LayoutParams elp = Ui.matchWrap();
                elp.topMargin = Ui.dp(this, 4);
                card.addView(ev, elp);
            }
            if (r.hasReasoning()) {
                addDetailLabel(card, "解题过程");
                TextView rv = Ui.text(this, r.reasoning.trim(), 12f, Ui.DIM, Ui.W_REGULAR);
                rv.setLineSpacing(Ui.dp(this, 3), 1f);
                rv.setPadding(Ui.dp(this, 10), dp(2), 0, dp(2));
                rv.setBackground(Ui.round(0xFFF3EADD, this, 10f));
                LinearLayout.LayoutParams rlp = Ui.matchWrap();
                rlp.topMargin = Ui.dp(this, 4);
                card.addView(rv, rlp);
            }
            TextView meta = Ui.text(this, metaLine(r), 10.5f, Ui.FAINT, Ui.W_REGULAR);
            LinearLayout.LayoutParams mlp = Ui.matchWrap();
            mlp.topMargin = Ui.dp(this, 10);
            card.addView(meta, mlp);
        }

        TextView more = Ui.text(this, isOpen ? "收起题目与解析  ▴" : "展开题目与解析  ▾", 11.5f, Ui.ACCENT, Ui.W_MEDIUM);
        more.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 2));
        more.setClickable(true);
        more.setBackground(Ui.ripple(Ui.round(0, this, 10f), 0x22C94A2B));
        more.setOnClickListener(v -> {
            if (expanded.contains(r.id)) expanded.remove(r.id);
            else expanded.add(r.id);
            renderList();
        });
        card.addView(more, Ui.matchWrap());
        return card;
    }

    private int dp(int v) { return Ui.dp(this, v); }

    private void addDetailLabel(LinearLayout card, String text) {
        TextView label = Ui.text(this, text, 10.5f, Ui.FAINT, Ui.W_MEDIUM);
        label.setLetterSpacing(0.08f);
        LinearLayout.LayoutParams lp = Ui.matchWrap();
        lp.topMargin = Ui.dp(this, 11);
        card.addView(label, lp);
    }

    private int typeColor(QuestionRecord r) {
        if (r.isFill()) return Ui.GOLD;
        if ("multi".equalsIgnoreCase(r.type)) return 0xFF7C3AED;
        if ("judge".equalsIgnoreCase(r.type)) return 0xFF2563EB;
        if (!"single".equalsIgnoreCase(r.type)) return 0xFF8A7D6E;
        return Ui.ACCENT;
    }

    private String metaLine(QuestionRecord r) {
        StringBuilder sb = new StringBuilder();
        sb.append("收录于 ").append(formatTime(r.updatedAt > 0 ? r.updatedAt : r.createdAt));
        String src = "manual".equals(r.source) ? "手动存入" : ("record".equals(r.source) ? "作业记录" : "自动收录");
        sb.append("　·　来源 ").append(src);
        if (r.confidence > 0d) {
            long pct = Math.round(Math.min(1d, r.confidence) * 100d);
            sb.append("　·　置信度 ").append(pct).append("%");
        }
        return sb.toString();
    }

    private static String safe(String s) {
        return s == null || s.trim().isEmpty() ? "（未识别题干）" : s.trim();
    }

    private String formatTime(long ms) {
        if (ms <= 0) return "刚刚";
        return new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date(ms));
    }

    // ------------------------------------------------------------- 删除 / 清空

    private void confirmDelete(final QuestionRecord r) {
        new AlertDialog.Builder(this)
                .setTitle("删除这道题？")
                .setMessage("将从本地题库移除「" + shortTitle(r.question == null ? "" : r.question) + "」，删除后不可恢复。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (d, w) -> {
                    bank.delete(r.id);
                    expanded.remove(r.id);
                    renderList();
                    toast("已从题库删除");
                })
                .show();
    }

    private String shortTitle(String q) {
        String t = q.replaceAll("\\s+", " ").trim();
        return t.length() > 24 ? t.substring(0, 24) + "…" : t;
    }

    private void confirmClearAll() {
        int n = bank.count();
        if (n <= 0) return;
        new AlertDialog.Builder(this)
                .setTitle("清空整个题库？")
                .setMessage("将删除本地保存的 " + n + " 道题，包括答案和解析。此操作不可恢复，建议先导出 Word 备份。")
                .setNegativeButton("取消", null)
                .setPositiveButton("清空", (d, w) -> {
                    int cleared = bank.clear();
                    expanded.clear();
                    visibleLimit = PAGE_SIZE;
                    renderList();
                    toast("已清空 " + cleared + " 道题");
                })
                .show();
    }

    // ------------------------------------------------------------- 导出

    private void chooseExportLocation() {
        if (bank.count() == 0) {
            toast("题库还是空的，先收录一道题");
            return;
        }
        try {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType(WordExporter.MIME);
            i.putExtra(Intent.EXTRA_TITLE, WordExporter.suggestedFileName(System.currentTimeMillis()));
            startActivityForResult(i, REQ_EXPORT_DOCX);
        } catch (Throwable t) {
            toast("系统文件选择器不可用：" + t.getMessage());
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_EXPORT_DOCX) return;
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            setActionStatus("已取消导出", Ui.FAINT);
            return;
        }
        final Uri uri = data.getData();
        final boolean includeReasoning = prefs.getExportReasoning();
        setActionStatus("正在写入 Word…", Ui.BUSY);
        new Thread(() -> {
            try {
                bank.exportToUri(uri, includeReasoning);
                runOnUiThread(() -> {
                    setActionStatus("✓ Word 导出成功，共 " + bank.count() + " 道题。可在文件管理器里用 Word / WPS 打开。", Ui.OK);
                    toast("Word 导出成功");
                });
            } catch (Throwable t) {
                String m = t.getMessage();
                runOnUiThread(() -> {
                    setActionStatus("导出失败：" + (m == null ? t.getClass().getSimpleName() : m), Ui.ERR);
                    toast("导出失败");
                });
            }
        }, "export-docx").start();
    }

    private void quickExport() {
        final int n = bank.count();
        if (n == 0) {
            toast("题库还是空的，先收录一道题");
            return;
        }
        final boolean includeReasoning = prefs.getExportReasoning();
        setActionStatus("正在导出 " + n + " 道题到「下载/答题助手」…", Ui.BUSY);
        new Thread(() -> {
            try {
                String path = bank.exportToDownloads(includeReasoning);
                runOnUiThread(() -> {
                    setActionStatus("✓ 已导出到「下载/答题助手」：" + path + "（共 " + n + " 道）", Ui.OK);
                    toast("Word 已保存到 下载/答题助手");
                });
            } catch (Throwable t) {
                String m = t.getMessage();
                runOnUiThread(() -> {
                    setActionStatus("导出失败：" + (m == null ? t.getClass().getSimpleName() : m), Ui.ERR);
                    toast("导出失败");
                });
            }
        }, "quick-export").start();
    }

    private void startOverlayForRecord() {
        if (!Settings.canDrawOverlays(this)) {
            toast("请先到主页授予悬浮窗权限");
            return;
        }
        try {
            if (!OverlayService.running) {
                Intent i = new Intent(this, OverlayService.class);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(i);
                else startService(i);
            }
            toast("切到带参考答案的作业记录页，点悬浮窗「工具 → 收录答案」");
            setActionStatus("悬浮窗已就绪：切到作业记录页后点「工具 → 收录答案」，收录结果会显示在悬浮窗和题库里。", Ui.ACCENT);
        } catch (Throwable t) {
            String m = t.getMessage();
            toast("启动失败：" + (m == null ? t.getClass().getSimpleName() : m));
        }
    }

    private void setActionStatus(String msg, int color) {
        if (tvActionStatus == null) return;
        tvActionStatus.setVisibility(View.VISIBLE);
        tvActionStatus.setText(msg);
        tvActionStatus.setTextColor(color);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
