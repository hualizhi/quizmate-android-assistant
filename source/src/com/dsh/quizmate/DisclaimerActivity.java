package com.dsh.quizmate;

import android.app.Activity;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** v2.0 说明页：与当前功能一致的数据、权限、题库与流体云说明。 */
public class DisclaimerActivity extends Activity {

    private static final String[][] SECTIONS = {
            {"一、软件性质",
                    "本应用（答题助手）是一个技术演示与学习辅助工具。它通过 Android 系统的「无障碍服务」读取当前屏幕上的文字与控件位置，把内容发送到你自行配置的第三方大模型接口，再把返回的参考答案提示显示在悬浮窗里。\n本应用不预置任何题库。你可以把作业中的题目主动收录到本机题库，或在已有参考答案的作业记录页使用「收录答案」抄录页面给出的答案；这些页面答案会按原文保存，仅供整理复习，不代表已经人工核验。"},
            {"二、答案仅供参考",
                    "大模型生成的参考答案、解析与解题过程，以及从作业记录页抄录的页面答案，都可能存在错误或过时信息，不保证正确性，请务必自行判断和核对。题库里的「参考答案」仅代表模型当时的输出或作业记录原文。"},
            {"三、使用场景",
                    "请仅将本应用用于个人学习、自测、错题复盘等场景。在任何考试、测评、认证、竞赛，或其他要求独立完成的场合使用，可能违反考试纪律、校规校纪或相关平台规则，相关后果由使用者自行承担。"},
            {"四、关于无障碍权限",
                    "无障碍服务可以读取屏幕内容、模拟点击，并在输入框写入文字。请确认理解其用途后再开启，并可随时在系统设置中关闭。应用不会把你的屏幕内容发送到除你自行配置的模型接口之外的服务器。"},
            {"五、你的数据保存在哪里",
                    "API Key、模型配置和题库保存在本机应用私有目录，不会上传到本应用的任何服务器。你选择的模型服务商将会收到取题时发送的题目内容，请留意其隐私条款。导出的 Word 文件由你选择保存位置，或保存到「下载/答题助手」。"},
            {"六、自动点击、自动填写与下一题",
                    "开启后，应用会模拟点击被判定为正确选项的位置、在填空题输入框里写入答案，并在连答时尝试点击「下一题」。这些操作由你主动触发，请在使用前确认当前界面和答案。"},
            {"七、状态通知与流体云",
                    "悬浮窗运行时会在通知栏显示作答状态。点按通知或兼容系统（包括 ColorOS 16 的流体云）上的卡片会展开悬浮窗；「读屏取题 / 截图取题 / 下一题」等按钮会直接操控悬浮窗。悬浮窗上的「隐藏」会把整个窗口从屏幕移除，但服务与卡片继续运行；隐藏时答案摘要会显示在卡片上（点卡片恢复悬浮窗后可看完整解析），如不希望锁屏显示答案摘要请留意系统锁屏通知隐私设置。是否显示、显示样式由系统决定，旧版系统只显示普通常驻通知。"},
            {"八、责任",
                    "使用本应用即表示你已阅读、理解并同意上述内容。因使用本应用产生的直接或间接后果，由使用者本人承担。"}
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(build());
    }

    private ViewGroup build() {
        boolean accepted = new Prefs(this).getDisclaimerAccepted();
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setBackground(Ui.screenBg(this));
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout root = Ui.vertical(this);
        root.setPadding(Ui.dp(this, 20), Ui.dp(this, 14), Ui.dp(this, 20), Ui.dp(this, 40));

        root.addView(Ui.topBar(this, "免责声明与作者", "使用前请了解这些说明", this::finish, null), Ui.matchWrap());

        LinearLayout author = Ui.horizontal(this);
        author.setBackground(Ui.gradient(new int[]{0xFFFFF6EC, 0xFFF7E8D7},
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, this, 20f, 1f, 0xFFE7C3AE));
        author.setPadding(Ui.dp(this, 15), Ui.dp(this, 14), Ui.dp(this, 15), Ui.dp(this, 14));
        TextView mark = Ui.text(this, "答", 18f, Ui.ACCENT_INK, Ui.W_BOLD);
        mark.setGravity(android.view.Gravity.CENTER);
        mark.setBackground(Ui.gradient(new int[]{0xFFE26A45, Ui.ACCENT},
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, this, 12f, 0f, 0));
        author.addView(mark, new LinearLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42)));
        LinearLayout ac = Ui.vertical(this);
        ac.addView(Ui.text(this, "答题助手 QuizMate", 15f, Ui.TEXT, Ui.W_BOLD));
        TextView by = Ui.text(this, "作者：华立志 · 一个爱吃白饭的大鲸鱼", 12f, Ui.DIM, Ui.W_REGULAR);
        by.setPadding(0, Ui.dp(this, 5), 0, 0);
        ac.addView(by);
        LinearLayout.LayoutParams aclp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        aclp.leftMargin = Ui.dp(this, 12);
        author.addView(ac, aclp);
        LinearLayout.LayoutParams alp = Ui.matchWrap();
        alp.topMargin = Ui.dp(this, 18);
        root.addView(author, alp);

        LinearLayout card = Ui.vertical(this);
        card.setBackground(Ui.cardBg(this));
        card.setPadding(Ui.dp(this, 17), Ui.dp(this, 7), Ui.dp(this, 17), Ui.dp(this, 17));
        LinearLayout.LayoutParams clp = Ui.matchWrap();
        clp.topMargin = Ui.dp(this, 14);
        root.addView(card, clp);

        for (int i = 0; i < SECTIONS.length; i++) {
            if (i > 0) {
                android.view.View div = new android.view.View(this);
                div.setBackgroundColor(0xFFE6DAC9);
                LinearLayout.LayoutParams dl = Ui.matchWrap();
                dl.topMargin = Ui.dp(this, 14);
                dl.bottomMargin = Ui.dp(this, 2);
                div.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(this, 1))));
                card.addView(div, dl);
            }
            TextView title = Ui.text(this, SECTIONS[i][0], 14f, Ui.ACCENT, Ui.W_BOLD);
            LinearLayout.LayoutParams tlp = Ui.matchWrap();
            tlp.topMargin = Ui.dp(this, 14);
            card.addView(title, tlp);
            TextView body = Ui.text(this, SECTIONS[i][1], 13f, Ui.DIM, Ui.W_REGULAR);
            body.setLineSpacing(Ui.dp(this, 4), 1f);
            LinearLayout.LayoutParams blp = Ui.matchWrap();
            blp.topMargin = Ui.dp(this, 7);
            card.addView(body, blp);
        }

        TextView agree = Ui.button(this, accepted ? "已阅读 · 返回" : "我已阅读并同意", Ui.BTN_PRIMARY);
        agree.setOnClickListener(v -> {
            new Prefs(this).setDisclaimerAccepted(true);
            finish();
        });
        LinearLayout.LayoutParams aglp = Ui.matchWrap();
        aglp.topMargin = Ui.dp(this, 22);
        root.addView(agree, aglp);

        sv.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return sv;
    }
}
