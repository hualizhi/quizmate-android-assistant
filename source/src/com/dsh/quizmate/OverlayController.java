package com.dsh.quizmate;

import android.graphics.Rect;

import java.util.List;

/** 悬浮窗需要暴露给引擎的一组能力。 */
public interface OverlayController {

    /** 忙碌状态（采集、请求中）。 */
    void showBusy(String text);

    /** 流式进度：已等待秒数 + 已输出/已推理字数。 */
    void showProgress(String text);

    /** 出结果。 */
    void showAnswer(Answer answer);

    /** 「收录答案」入口完成后的汇总展示（不是模型作答）。 */
    void showRecordImport(int added, int updated, int total, String firstQuestion, String firstAnswer);

    /** 出错。 */
    void showError(String msg);

    /** 非错误的中性提示，例如「已停止连答」「已翻到下一题」。 */
    void showNotice(String msg);

    /** 设置页改动流体云/实时活动开关后，让悬浮窗按最新设置重建状态通知。 */
    void refreshFlowNotification();

    /** 已经点了某个选项。 */
    void showClicked(String optionText);

    /** 刷新模式按钮（自动点击 / 难度 / 连答）。 */
    void showModeState();

    void clearHighlight();

    void highlightOnly(List<Rect> rects);

    /** 截图前把悬浮窗藏起来，避免被自己遮住。 */
    void setHiddenForCapture(boolean hidden);

    void setMinimized(boolean minimized);

    boolean isMinimized();

    /** 把整个悬浮窗从屏幕上隐藏（服务与流体云 / 通知保留），点卡片可重新展开。 */
    void hideOverlay();

    /** 展开/收起解题过程。 */
    void setReasoningVisible(boolean visible);

    boolean isReasoningVisible();
}
