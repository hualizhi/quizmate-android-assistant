package com.dsh.quizmate;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.method.PasswordTransformationMethod;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** v2.0 模型与配置：统一卡片式表单，新增题库、导出与流体云状态设置。 */
public class SettingsActivity extends Activity {

    private Prefs prefs;
    private TextView tvFlowStatus, tvFlowToggle;
    private TextView tvTestStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        QuizEngine.get().attach(this);
        setContentView(build());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshFlowStatus(null);
    }

    // ------------------------------------------------------------- 表单基件

    private EditText input(String value, String hint, int inputType) {
        EditText e = new EditText(this);
        e.setText(value);
        e.setHint(hint);
        e.setTextSize(14f);
        e.setTypeface(Ui.typeface(Ui.W_REGULAR));
        e.setTextColor(Ui.TEXT);
        e.setHintTextColor(Ui.FAINT);
        GradientDrawable g = Ui.round(Ui.SURFACE, this, 14f);
        g.setStroke(Ui.dp(this, 1f), Ui.STROKE);
        e.setBackground(Ui.ripple(g, 0x221E1A17));
        e.setInputType(inputType);
        e.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        e.setSingleLine(true);
        e.setSelectAllOnFocus(false);
        return e;
    }

    private TextView fieldLabel(LinearLayout card, String s) {
        TextView t = Ui.text(this, s, 12f, Ui.DIM, Ui.W_MEDIUM);
        LinearLayout.LayoutParams p = Ui.matchWrap();
        p.topMargin = Ui.dp(this, 13);
        p.bottomMargin = Ui.dp(this, 6);
        t.setLayoutParams(p);
        return t;
    }

    private LinearLayout card() {
        LinearLayout c = Ui.vertical(this);
        c.setBackground(Ui.cardBg(this));
        c.setPadding(Ui.dp(this, 16), Ui.dp(this, 7), Ui.dp(this, 16), Ui.dp(this, 14));
        return c;
    }

    private void sectionTitle(LinearLayout root, String title) {
        LinearLayout row = Ui.horizontal(this);
        View bar = new View(this);
        bar.setBackground(Ui.round(Ui.ACCENT, this, 999f));
        row.addView(bar, new LinearLayout.LayoutParams(Ui.dp(this, 4), Ui.dp(this, 14)));
        TextView t = Ui.text(this, title, 13f, Ui.ACCENT, Ui.W_BOLD);
        t.setLetterSpacing(0.08f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = Ui.dp(this, 8);
        row.addView(t, tlp);
        LinearLayout.LayoutParams lp = Ui.matchWrap();
        lp.topMargin = Ui.dp(this, 24);
        lp.bottomMargin = Ui.dp(this, 9);
        root.addView(row, lp);
    }

    private void addDivider(LinearLayout card) {
        View v = new View(this);
        v.setBackgroundColor(0xFFE6DAC9);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(this, 1)));
        lp.topMargin = Ui.dp(this, 2);
        lp.bottomMargin = Ui.dp(this, 2);
        card.addView(v, lp);
    }

    private interface BoolSetter { void set(boolean on); }

    private LinearLayout switchRow(String title, String desc, boolean value, final BoolSetter setter) {
        final boolean[] state = new boolean[]{value};
        LinearLayout row = Ui.horizontal(this);
        row.setPadding(0, Ui.dp(this, 13), 0, Ui.dp(this, 13));
        row.setBackground(Ui.ripple(Ui.round(0, this, 14f), 0x221E1A17));
        row.setClickable(true);

        LinearLayout col = Ui.vertical(this);
        TextView t = Ui.text(this, title, 14f, Ui.TEXT, Ui.W_MEDIUM);
        col.addView(t);
        if (desc != null && !desc.isEmpty()) {
            TextView d = Ui.text(this, desc, 11.5f, Ui.FAINT, Ui.W_REGULAR);
            d.setLineSpacing(Ui.dp(this, 2), 1f);
            LinearLayout.LayoutParams dlp = Ui.matchWrap();
            dlp.topMargin = Ui.dp(this, 4);
            col.addView(d, dlp);
        }
        row.addView(col, Ui.weight(1f));

        final TextView toggle = Ui.text(this, "", 11f, Ui.DIM, Ui.W_BOLD);
        toggle.setGravity(Gravity.CENTER);
        toggle.setPadding(Ui.dp(this, 11), Ui.dp(this, 6), Ui.dp(this, 11), Ui.dp(this, 6));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = Ui.dp(this, 10);
        row.addView(toggle, tlp);
        row.setTag(R.id.tag_toggle, toggle);
        paintSwitch(toggle, state[0]);
        row.setOnClickListener(v -> {
            state[0] = !state[0];
            paintSwitch(toggle, state[0]);
            setter.set(state[0]);
            if (QuizEngine.get().getOverlay() != null) QuizEngine.get().getOverlay().showModeState();
        });
        return row;
    }

    private void paintSwitch(TextView toggle, boolean on) {
        toggle.setText(on ? "已开启" : "已关闭");
        toggle.setTextColor(on ? Ui.ACCENT : Ui.FAINT);
        GradientDrawable g = Ui.round(on ? Ui.ACCENT_SOFT : Ui.SURFACE_3, this, 999f);
        g.setStroke(Ui.dp(this, 1f), on ? 0xFFE6B5A0 : Ui.STROKE);
        toggle.setBackground(g);
    }

    // ------------------------------------------------------------- 页面

    private View build() {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setBackground(Ui.screenBg(this));
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout root = Ui.vertical(this);
        root.setPadding(Ui.dp(this, 20), Ui.dp(this, 14), Ui.dp(this, 20), Ui.dp(this, 44));

        root.addView(Ui.topBar(this, "模型与配置", "所有修改即时保存在本机", this::finish, null), Ui.matchWrap());

        // ================= 接口 =================
        sectionTitle(root, "模型接口");
        LinearLayout iface = card();
        root.addView(iface, Ui.matchWrap());

        iface.addView(fieldLabel(iface, "Base URL（兼容 OpenAI 的 /v1 地址）"));
        final EditText etBase = input(prefs.getBaseUrl(), Prefs.DEFAULT_BASE_URL,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        iface.addView(etBase);
        etBase.addTextChangedListener(new SimpleWatcher() {
            @Override public void afterTextChanged(Editable s) { prefs.setBaseUrl(s.toString().trim()); }
        });

        iface.addView(fieldLabel(iface, "API Key（仅保存在本机）"));
        final EditText etKey = input(prefs.getApiKey(), "sk-...",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        etKey.setTypeface(Typeface.MONOSPACE);
        iface.addView(etKey);
        etKey.addTextChangedListener(new SimpleWatcher() {
            @Override public void afterTextChanged(Editable s) { prefs.setApiKey(s.toString().trim()); }
        });
        // 显式设置掩码，避免主题/字体设置覆盖密码变体后明文显示。
        etKey.setTransformationMethod(PasswordTransformationMethod.getInstance());
        etKey.setSelection(etKey.getText().length());

        iface.addView(fieldLabel(iface, "文字模型"));
        final EditText etModel = input(prefs.getTextModel(), Prefs.DEFAULT_TEXT_MODEL, InputType.TYPE_CLASS_TEXT);
        iface.addView(etModel);
        etModel.addTextChangedListener(new SimpleWatcher() {
            @Override public void afterTextChanged(Editable s) { prefs.setTextModel(s.toString().trim()); }
        });

        iface.addView(fieldLabel(iface, "视觉模型（截图取题用，留空则用文字模型）"));
        final EditText etVision = input(prefs.getVisionModel(), "例如 qwen-vl-max", InputType.TYPE_CLASS_TEXT);
        iface.addView(etVision);
        etVision.addTextChangedListener(new SimpleWatcher() {
            @Override public void afterTextChanged(Editable s) { prefs.setVisionModel(s.toString().trim()); }
        });

        iface.addView(fieldLabel(iface, "难题专用模型（难度 = 困难时使用，留空不区分）"));
        final EditText etHard = input(prefs.getHardModel(), "留空表示仍用文字模型", InputType.TYPE_CLASS_TEXT);
        iface.addView(etHard);
        etHard.addTextChangedListener(new SimpleWatcher() {
            @Override public void afterTextChanged(Editable s) { prefs.setHardModel(s.toString().trim()); }
        });

        LinearLayout modelBtns = Ui.horizontal(this);
        TextView bFetch = Ui.button(this, "拉取可用模型", Ui.BTN_SECONDARY);
        bFetch.setOnClickListener(v -> fetchModels());
        modelBtns.addView(bFetch, Ui.weight(1f));
        TextView bTest = Ui.button(this, "测试连通", Ui.BTN_SOFT);
        bTest.setTextColor(Ui.ACCENT);
        bTest.setOnClickListener(v -> testConnection());
        LinearLayout.LayoutParams btlp = Ui.weight(1f);
        btlp.leftMargin = Ui.dp(this, 8);
        modelBtns.addView(bTest, btlp);
        LinearLayout.LayoutParams mblp = Ui.matchWrap();
        mblp.topMargin = Ui.dp(this, 14);
        iface.addView(modelBtns, mblp);

        tvTestStatus = Ui.text(this, "", 11.5f, Ui.DIM, Ui.W_REGULAR);
        tvTestStatus.setLineSpacing(Ui.dp(this, 2), 1f);
        tvTestStatus.setVisibility(View.GONE);
        LinearLayout.LayoutParams tslp = Ui.matchWrap();
        tslp.topMargin = Ui.dp(this, 10);
        iface.addView(tvTestStatus, tslp);

        // ================= 模型参数 =================
        sectionTitle(root, "生成参数");
        LinearLayout params = card();
        root.addView(params, Ui.matchWrap());

        params.addView(fieldLabel(params, "temperature（0.0 ~ 1.0，越小越稳定）"));
        final EditText etTemp = input(String.valueOf(prefs.getTemperature()), "0.1",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        params.addView(etTemp);
        etTemp.addTextChangedListener(new SimpleWatcher() {
            @Override public void afterTextChanged(Editable s) {
                try {
                    float v = Float.parseFloat(s.toString().trim());
                    if (v >= 0f && v <= 2f) prefs.setTemperature(v);
                } catch (Exception ignore) { }
            }
        });

        params.addView(fieldLabel(params, "reasoning_effort（可留空；部分模型支持 low / medium / high）"));
        final EditText etRe = input(prefs.getReasoningEffort(), "留空表示不传该参数", InputType.TYPE_CLASS_TEXT);
        params.addView(etRe);
        etRe.addTextChangedListener(new SimpleWatcher() {
            @Override public void afterTextChanged(Editable s) { prefs.setReasoningEffort(s.toString().trim()); }
        });

        params.addView(fieldLabel(params, "单次读等待上限（秒，20 ~ 600；流式下每收到数据就重置）"));
        final EditText etTimeout = input(String.valueOf(prefs.getTimeoutSec()), "120", InputType.TYPE_CLASS_NUMBER);
        params.addView(etTimeout);
        etTimeout.addTextChangedListener(new SimpleWatcher() {
            @Override public void afterTextChanged(Editable s) {
                try { prefs.setTimeoutSec(Integer.parseInt(s.toString().trim())); } catch (Exception ignore) { }
            }
        });
        params.addView(Ui.space(this, 6));
        addDivider(params);
        params.addView(switchRow("流式输出（推荐开启）",
                "实时显示思考与输出进度；服务端不支持时自动退回整段等待", prefs.getStream(), prefs::setStream));

        // ================= 作答行为 =================
        sectionTitle(root, "作答行为");
        LinearLayout behavior = card();
        root.addView(behavior, Ui.matchWrap());

        behavior.addView(fieldLabel(behavior, "作答难度"));
        LinearLayout diffRow = Ui.horizontal(this);
        final TextView[] diffBtns = new TextView[3];
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView b = Ui.text(this, Prefs.DIFF_NAMES[i], 13.5f, Ui.DIM, Ui.W_MEDIUM);
            b.setGravity(Gravity.CENTER);
            b.setClickable(true);
            b.setPadding(0, Ui.dp(this, 11), 0, Ui.dp(this, 11));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) p.leftMargin = Ui.dp(this, 7);
            diffRow.addView(b, p);
            diffBtns[i] = b;
            b.setOnClickListener(v -> {
                prefs.setDifficulty(idx);
                paintDiff(diffBtns);
                if (QuizEngine.get().getOverlay() != null) QuizEngine.get().getOverlay().showModeState();
            });
        }
        paintDiff(diffBtns);
        behavior.addView(diffRow, Ui.matchWrap());
        behavior.addView(Ui.space(this, 8));
        addDivider(behavior);

        behavior.addView(switchRow("自动点击选项", "选出答案后模拟点击对应选项", prefs.getAutoClick(), prefs::setAutoClick));
        addDivider(behavior);
        behavior.addView(switchRow("自动填填空题", "点击输入框并写入答案，失败时自动重试其它方式", prefs.getAutoFill(), prefs::setAutoFill));
        addDivider(behavior);
        behavior.addView(switchRow("选项不全时翻页采集", "题干太长、选项被挤出屏幕时滚动合并后再交给模型", prefs.getAutoScroll(), prefs::setAutoScroll));
        addDivider(behavior);
        behavior.addView(switchRow("连续作答", "答完自动翻到下一题并继续（也可在悬浮窗上开关）", QuizEngine.get().isContinuous(), v -> QuizEngine.get().setContinuous(v)));
        addDivider(behavior);

        final EditText[] etLimitRef = new EditText[1];
        behavior.addView(switchRow("答满 N 道自动停", "连答时答够这个数就自己停下来，不会一直刷下去",
                prefs.getContinuousLimit() > 0, v -> {
                    if (v) {
                        if (prefs.getContinuousLimit() <= 0) prefs.setContinuousLimit(100);
                    } else {
                        prefs.setContinuousLimit(0);
                    }
                    EditText et = etLimitRef[0];
                    if (et != null) {
                        et.setText(String.valueOf(prefs.getContinuousLimit()));
                        et.setSelection(et.getText().length());
                    }
                }));
        behavior.addView(fieldLabel(behavior, "连答上限（道）。填 0 表示不限，默认 100"));
        final EditText etLimit = input(String.valueOf(prefs.getContinuousLimit()), "100", InputType.TYPE_CLASS_NUMBER);
        etLimitRef[0] = etLimit;
        behavior.addView(etLimit);
        etLimit.addTextChangedListener(new SimpleWatcher() {
            @Override public void afterTextChanged(Editable s) {
                try { prefs.setContinuousLimit(Integer.parseInt(s.toString().trim())); } catch (Exception ignore) { }
            }
        });
        behavior.addView(Ui.space(this, 4));
        addDivider(behavior);
        behavior.addView(switchRow("自动点「下一题」", "答完自动翻页；会确认页面真的切换，失败时暂停连答而不是原地重复", prefs.getAutoNext(), prefs::setAutoNext));
        addDivider(behavior);
        behavior.addView(switchRow("连答时答完自动隐藏悬浮窗", "答案给出后把整个悬浮窗从屏幕隐藏，由流体云 / 通知摘要和按钮继续接管；点卡片可恢复", prefs.getAutoMinimize(), prefs::setAutoMinimize));
        addDivider(behavior);
        behavior.addView(switchRow("自动监听屏幕", "检测到新题目就自动作答（较耗流量，建议按需开启）", prefs.getAutoWatch(), prefs::setAutoWatch));
        addDivider(behavior);
        behavior.addView(switchRow("默认展开解题过程", "悬浮窗里是否展开模型的推理内容", prefs.getShowReasoning(), v -> {
            prefs.setShowReasoning(v);
            OverlayController o = QuizEngine.get().getOverlay();
            if (o != null) o.setReasoningVisible(v);
        }));

        // ================= 题库与导出 =================
        sectionTitle(root, "题库与导出");
        LinearLayout bankCard = card();
        root.addView(bankCard, Ui.matchWrap());
        bankCard.addView(switchRow("答完自动收录", "每答完一题自动存入本地题库，重复题目只更新答案", prefs.getAutoRecord(), prefs::setAutoRecord));
        addDivider(bankCard);
        bankCard.addView(switchRow("Word 包含解题过程", "导出时附带模型的推理过程；关闭后文档更精简", prefs.getExportReasoning(), prefs::setExportReasoning));
        addDivider(bankCard);
        bankCard.addView(switchRow("收录答案时附带截图", "适合图片多、文字读不全的作业记录；需配置可用的视觉模型", prefs.getRecordScreenshot(), prefs::setRecordScreenshot));
        TextView bankHint = Ui.text(this, "在带参考答案的作业记录页，点悬浮窗「工具 → 收录答案」，只抄录页面已有的题干、答案和解析，不自行解题。题库与导出文件都保存在本机。", 11.5f, Ui.FAINT, Ui.W_REGULAR);
        bankHint.setLineSpacing(Ui.dp(this, 2), 1f);
        LinearLayout.LayoutParams bhlp = Ui.matchWrap();
        bhlp.topMargin = Ui.dp(this, 10);
        bankCard.addView(bankHint, bhlp);

        // ================= 流体云 / 状态通知 =================
        sectionTitle(root, "流体云与状态通知");
        LinearLayout flowCard = card();
        root.addView(flowCard, Ui.matchWrap());
        LinearLayout flowToggleRow = switchRow("流体云可点击控制 / 实时活动", "点卡片展开悬浮窗；动作按钮直接读屏取题、截图取题、下一题。旧系统退回普通通知",
                prefs.getFlowCloudEnabled(), v -> {
                    prefs.setFlowCloudEnabled(v);
                    refreshFlowStatus(null);
                    OverlayController o = QuizEngine.get().getOverlay();
                    if (o != null) o.refreshFlowNotification();
                });
        tvFlowToggle = (TextView) flowToggleRow.getTag(R.id.tag_toggle);
        flowCard.addView(flowToggleRow);
        addDivider(flowCard);

        tvFlowStatus = Ui.text(this, "", 12f, Ui.DIM, Ui.W_REGULAR);
        tvFlowStatus.setLineSpacing(Ui.dp(this, 3), 1f);
        tvFlowStatus.setBackground(Ui.round(0xFFF8EFE4, this, 14f));
        tvFlowStatus.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        LinearLayout.LayoutParams fslp = Ui.matchWrap();
        fslp.topMargin = Ui.dp(this, 12);
        flowCard.addView(tvFlowStatus, fslp);

        addDivider(flowCard);
        LinearLayout confirmedRow = switchRow("我确认流体云已正常显示", "已亲眼看到流体云 / 实时活动卡片并可点击时打开。系统不置提升标记时，用它作为自动隐藏的判断依据",
                prefs.getCloudConfirmed(), v -> {
                    prefs.setCloudConfirmed(v);
                    refreshFlowStatus(null);
                    OverlayController o = QuizEngine.get().getOverlay();
                    if (o != null) o.refreshFlowNotification();
                });
        flowCard.addView(confirmedRow);
        addDivider(flowCard);
        flowCard.addView(switchRow("启动悬浮窗后自动隐藏（仅就绪时）", "已确认流体云正常或系统已提升通知时生效：启动后整个悬浮窗不进屏幕，操作和答案摘要由卡片承载",
                prefs.getHideWhenCloudReady(), v -> {
                    prefs.setHideWhenCloudReady(v);
                    if (v && !LiveUpdates.isFluidCloudConfirmed(this)) {
                        toast("已保存；请同时打开「我确认流体云已正常显示」，否则不会自动隐藏");
                    }
                    refreshFlowStatus(null);
                }));

        TextView flowNote = Ui.text(this,
                "流体云 / 实时活动卡片上的「读屏取题 / 截图取题 / 下一题」直接操控悬浮窗服务；悬浮窗上的「隐藏」会把整窗从屏幕移除，但服务和卡片继续运行，隐藏时答案摘要会显示在卡片上，点卡片任意位置恢复悬浮窗。ColorOS 16 接管程度与外观由系统决定，旧版系统用普通通知同样可以操作。",
                11.5f, Ui.FAINT, Ui.W_REGULAR);
        flowNote.setLineSpacing(Ui.dp(this, 3), 1f);
        LinearLayout.LayoutParams fnlp = Ui.matchWrap();
        fnlp.topMargin = Ui.dp(this, 10);
        flowCard.addView(flowNote, fnlp);

        TextView btnNotif = Ui.button(this, "打开通知设置", Ui.BTN_SECONDARY);
        btnNotif.setOnClickListener(v -> openNotificationSettings());
        LinearLayout.LayoutParams bnlp = Ui.matchWrap();
        bnlp.topMargin = Ui.dp(this, 12);
        flowCard.addView(btnNotif, bnlp);

        // ================= 提示词 =================
        sectionTitle(root, "提示词");
        LinearLayout promptCard = card();
        root.addView(promptCard, Ui.matchWrap());
        TextView promptHint = Ui.text(this, "留空则按难度使用内置提示词。自定义提示词会拼接在输出契约之前。", 11.5f, Ui.FAINT, Ui.W_REGULAR);
        promptHint.setLineSpacing(Ui.dp(this, 2), 1f);
        LinearLayout.LayoutParams phlp = Ui.matchWrap();
        phlp.topMargin = Ui.dp(this, 10);
        promptCard.addView(promptHint, phlp);

        final EditText etPrompt = new EditText(this);
        etPrompt.setText(prefs.getPromptOverride());
        etPrompt.setHint("自定义 system 提示词…");
        etPrompt.setTextSize(12.5f);
        etPrompt.setTypeface(Ui.typeface(Ui.W_REGULAR));
        etPrompt.setTextColor(Ui.TEXT);
        etPrompt.setHintTextColor(Ui.FAINT);
        GradientDrawable pg = Ui.round(Ui.SURFACE, this, 14f);
        pg.setStroke(Ui.dp(this, 1f), Ui.STROKE);
        etPrompt.setBackground(pg);
        etPrompt.setPadding(Ui.dp(this, 13), Ui.dp(this, 12), Ui.dp(this, 13), Ui.dp(this, 12));
        etPrompt.setGravity(Gravity.TOP | Gravity.START);
        etPrompt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        LinearLayout.LayoutParams eplp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 150));
        eplp.topMargin = Ui.dp(this, 10);
        promptCard.addView(etPrompt, eplp);
        etPrompt.addTextChangedListener(new SimpleWatcher() {
            @Override public void afterTextChanged(Editable s) { prefs.setPromptOverride(s.toString()); }
        });

        TextView reset = Ui.button(this, "恢复内置提示词", Ui.BTN_SECONDARY);
        reset.setOnClickListener(v -> {
            etPrompt.setText("");
            prefs.setPromptOverride("");
            toast("已恢复内置提示词");
        });
        LinearLayout.LayoutParams rlp = Ui.matchWrap();
        rlp.topMargin = Ui.dp(this, 10);
        promptCard.addView(reset, rlp);

        TextView done = Ui.button(this, "保存并返回", Ui.BTN_PRIMARY);
        done.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams dlp = Ui.matchWrap();
        dlp.topMargin = Ui.dp(this, 28);
        root.addView(done, dlp);

        TextView foot = Ui.text(this, "修改即时生效，无需额外保存", 10.5f, Ui.FAINT, Ui.W_REGULAR);
        foot.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams flp = Ui.matchWrap();
        flp.topMargin = Ui.dp(this, 12);
        root.addView(foot, flp);

        sv.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return sv;
    }

    private void refreshFlowStatus(String note) {
        if (tvFlowStatus == null) return;
        tvFlowStatus.setText(LiveUpdates.statusSummary(this));
        tvFlowStatus.setTextColor(prefs.getFlowCloudEnabled() ? Ui.DIM : Ui.FAINT);
    }

    private void paintDiff(TextView[] btns) {
        int cur = prefs.getDifficulty();
        for (int i = 0; i < btns.length; i++) {
            boolean on = i == cur;
            GradientDrawable g = Ui.round(on ? Ui.ACCENT : Ui.SURFACE_3, this, 12f);
            if (!on) g.setStroke(Ui.dp(this, 1f), Ui.STROKE);
            btns[i].setBackground(Ui.ripple(g, on ? 0x44FFFFFF : 0x221E1A17));
            btns[i].setTextColor(on ? Ui.ACCENT_INK : Ui.DIM);
            btns[i].setTypeface(Ui.typeface(on ? Ui.W_BOLD : Ui.W_MEDIUM));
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
                        android.net.Uri.parse("package:" + getPackageName())));
            } catch (Throwable t2) {
                toast("打不开通知设置");
            }
        }
    }

    // ------------------------------------------------------------- 模型 / 连通测试

    private void setTestStatus(String msg, int color) {
        if (tvTestStatus == null) return;
        tvTestStatus.setVisibility(View.VISIBLE);
        tvTestStatus.setText(msg);
        tvTestStatus.setTextColor(color);
    }

    private void fetchModels() {
        final String key = prefs.getApiKey().trim();
        if (key.isEmpty()) {
            setTestStatus("请先填写 API Key", Ui.BUSY);
            toast("请先填 API Key");
            return;
        }
        setTestStatus("正在拉取模型列表…", Ui.BUSY);
        new Thread(() -> {
            try {
                LlmConfig cfg = new LlmConfig(prefs.getBaseUrl(), key, prefs.getTextModel(),
                        prefs.getTemperature(), prefs.getTimeoutSec() * 1000, null, null, false);
                List<String> models = LlmClient.listModels(cfg, null);
                runOnUiThread(() -> {
                    setTestStatus("获取到 " + models.size() + " 个模型，请选择", Ui.OK);
                    showModelDialog(models);
                });
            } catch (Throwable t) {
                String m = t.getMessage();
                runOnUiThread(() -> {
                    setTestStatus("获取失败：" + (m == null ? t.getClass().getSimpleName() : m), Ui.ERR);
                    toast("获取失败");
                });
            }
        }, "fetch-models").start();
    }

    private void showModelDialog(final List<String> models) {
        final List<String> safe = models == null ? new ArrayList<>() : models;
        final String[] arr = safe.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle("选择文字模型（共 " + arr.length + " 个）")
                .setItems(arr, (d, which) -> {
                    prefs.setTextModel(arr[which]);
                    toast("已设为 " + arr[which]);
                    recreate();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void testConnection() {
        final String key = prefs.getApiKey().trim();
        if (key.isEmpty()) {
            setTestStatus("请先填写 API Key", Ui.BUSY);
            toast("请先填 API Key");
            return;
        }
        setTestStatus("正在测试 " + prefs.getTextModel() + " …", Ui.BUSY);
        new Thread(() -> {
            try {
                LlmConfig cfg = new LlmConfig(prefs.getBaseUrl(), key, prefs.getTextModel(),
                        prefs.getTemperature(), 60000, 64, null, prefs.getStream());
                List<LlmMessage> msgs = new ArrayList<>();
                msgs.add(LlmMessage.user("只回复两个字：正常"));
                long t0 = System.currentTimeMillis();
                final String out = LlmClient.chat(cfg, msgs, null, null);
                final long ms = System.currentTimeMillis() - t0;
                runOnUiThread(() -> {
                    String text = "✓ 连通正常（" + ms + " ms）：" + shorten(out);
                    setTestStatus(text, Ui.OK);
                    toast("连通正常（" + ms + "ms）");
                });
            } catch (Throwable t) {
                String m = t.getMessage();
                runOnUiThread(() -> {
                    setTestStatus("连通失败：" + (m == null ? t.getClass().getSimpleName() : m), Ui.ERR);
                    toast("连通失败");
                });
            }
        }, "test-connection").start();
    }

    private String shorten(String s) {
        if (s == null) return "";
        String t = s.replace("\n", " ").trim();
        return t.length() > 40 ? t.substring(0, 40) + "…" : t;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private abstract static class SimpleWatcher implements TextWatcher {
        @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
        @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
    }
}
