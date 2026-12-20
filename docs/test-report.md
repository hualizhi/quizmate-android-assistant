# 答题助手 v2.2.0 测试报告

测试日期：2026-12-20
构建产物：`quizmate-v2.2.0.apk`（versionCode 22，versionName 2.2.0）
交付 APK SHA-256：`8515E3AB2A5E4E257E4F4DF3D5411406CAD1B8375640BA77602AEDD72B2BCB42`

## 1. 环境

| 项 | 内容 |
|---|---|
| 本机 | Windows，JDK 17，Android SDK build-tools 36.0.0，platform android-36 |
| 安卓 14 模拟器 | `vc_x86`，Android 14 / API 34，x86_64，1080×2400，density 420，headless |
| 安卓 16 模拟器 | `qm_api36`，Android 16 / API 36，default x86_64 镜像，1080×2400，density 420，headless |
| 模型服务 | 本地 mock OpenAI 兼容 SSE 服务（`mock-llm-v22.js`）；填空题 3 空 / 单选题 B；记录归档模式返回两条页面答案 |
| 测试卷 | `com.test.quizhard`：四页下一页兼容夹具 + `RecordActivity` 带/不带参考答案的作业记录页 |

> mock 数据仅验证工程链路，不代表真实模型答题正确率。

## 2. 构建 / 签名 / 静态

- `com.dsh.quizmate`，`versionCode=22`，`versionName=2.2.0`，`compileSdk=36`，`minSdk=26`，`targetSdk=34`。
- 签名 `CN=Android Debug, O=Android, C=US`，SHA-256 `7981feb18ebaed856b5cdcfa01c6c31a78a82ecd903f5d08debed5439856cb21`，与原 v1.8 完全一致。
- 权限保持：INTERNET、ACCESS_NETWORK_STATE、SYSTEM_ALERT_WINDOW、FOREGROUND_SERVICE、FOREGROUND_SERVICE_SPECIAL_USE、POST_NOTIFICATIONS、POST_PROMOTED_NOTIFICATIONS、WRITE_EXTERNAL_STORAGE（maxSdkVersion 28）。
- 工具链构建成功：`BUILD OK`，产物约 133 KB；纯逻辑测试 29 项全部通过（见 `unit-test-output.txt`）。

## 3. 新隐藏 / 恢复逻辑（Android 14）

1. 启动悬浮窗并切到测试卷首页，点第一行 **「隐藏」**（按钮由「收起」替换，截图 `v22-overlay-answer.png` 中可见）：
   - 屏幕截图 `v22-hidden-device.png`：悬浮窗和迷你条均消失，测试卷完整露出；底部 Toast「悬浮窗已隐藏；点通知 / 流体云卡片可恢复」。
   - `dumpsys activity services com.dsh.quizmate`：`isForeground=true foregroundId=1001 ... actions=3`，服务与无障碍继续运行。
   - `dumpsys window windows`：不再有悬浮窗类型窗口，只剩正常 Activity 窗口记录。
   - 通知记录：`android.title=答题助手 · 悬浮窗已隐藏`、`android.text=点卡片恢复悬浮窗；卡片按钮可直接读屏取题 / 截图取题 / 下一题`；下拉通知截图 `v22-hidden-shade.png` 可见卡片和三个按钮。
2. 保持隐藏，下拉通知点「读屏取题」：
   - 日志：`solve() ...` → `systemui active ... dismiss shade requested=true` → `capture rootPkg=com.test.quizhard blocks=10 ... [输入框]` → `auto record ...`；`KEY_TOTAL_ANSWERED` 从 1 变 2。
   - 设备截图 `v22-hidden-answer-device-14.png`：3 个空已经写入 刘永福 / 黑旗军 / 越南，**悬浮窗全程没有出现**。
   - 下拉通知截图 `v22-hidden-answer-summary.png`：标题 `答题助手 · 答案 · 刘永福 ｜ 黑旗军 ｜ 越南`，正文 `刘永福 ｜ 黑旗军 ｜ 越南` / 解析 / `已填入 3 个空`，下方仍有三个动作按钮；副标题 `已答 2 题 · 题库 2 题`。
3. 继续在隐藏状态点通知卡片本体：
   - 通知栏收起，悬浮窗恢复暖白新卡片并显示刚才完整答案（截图 `v22-restored.png`）；通知更新为 `悬浮窗已展开 / 可查看完整答案；点「隐藏」可再次隐藏`，`isForeground=true`。

## 4. 流体云确认与启动自动隐藏（Android 16）

1. 测试 prefs 设置 `KEY_CLOUD_CONFIRMED=true`、`KEY_HIDE_WHEN_CLOUD_READY=true`、`KEY_FLOW_CLOUD=true`。
2. 点主页「启动悬浮窗」：
   - 截图 `api36-autohide-main.png`：按钮变「✓ 悬浮窗运行中 / 关闭」，但整屏没有任何悬浮窗覆盖，主页完整可见。
   - 通知记录：`android.title=String (答题助手 · 悬浮窗已隐藏)`，`android.shortCriticalText=String (已隐藏)`，`actions=3`，`android.colorized=true`，`android.requestPromotedOngoing=true`。
   - 日志：`live notification newModel=false promotable=true canPost=false short=已隐藏`。
3. 启动测试卷首页，下拉通知栏：实时活动卡片为朱砂橙色（截图 `v22-autohide-card.png`），显示「悬浮窗已隐藏」、说明文字及「读屏取题 / 截图取题 / 下一题」；无悬浮窗覆盖。
4. 点卡片上的「读屏取题」：
   - 日志：`short=已隐藏` → `solve()` → `short=读取中` → `systemui active ... dismiss shade requested=true` → `capture rootPkg=com.test.quizhard blocks=10 ...` → `short=已填3空`（出现两次，分别对应展示与计数刷新）→ `auto record 已存入题库（共 1 题）`；`KEY_TOTAL_ANSWERED` 0→1。
   - 设备截图 `v22-hidden-answer-device-16.png`（同一流程 Android 16 实拍：3 空填入，无悬浮窗）。
   - 下拉通知截图 `v22-hidden-answer-card.png`：朱砂橙卡片，标题 `答题助手 · 答案 · 刘永福 ｜ 黑旗军 ｜ 越南`，正文答案、解析、`已填入 3 个空`，`android.shortCriticalText=String (已填3空)`，三个动作按钮仍可点。
5. 点朱砂橙卡片本体：卡片收起，暖白新悬浮窗恢复显示完整答案；通知短文本变为 `已完成`，标题 `答题助手 · 悬浮窗已展开`（截图 `api36-restored.png`）。

结论：未确认流体云时不会自动隐藏（Android 14 与 Android 16 默认配置下均验证）；已确认 + 开启自动隐藏后，启动即隐藏；隐藏期间实时活动动作可用，答案摘要与解析进入卡片，点卡片恢复悬浮窗。

## 5. 新 UI 截图与检查

- 主页：`api36-main-v22.png` / Android 14 `main-v22.png`；暖白背景、朱砂橙品牌标和主按钮、墨色标题、钴蓝成功状态；状态栏 / 导航栏深色图标正常。
- 悬浮窗：`v22-overlay-answer.png` / Android 14 `v22-restored.png`；暖白索引卡 + 赭色描边、朱砂橙「读屏取题」、浅橙答案卡、抬高的阴影；按钮文字截断检查通过（260dp 宽约束下无溢出）。
- 工具托盘：`v22-tools.png`；4×2 暖色按钮，「收录答案」和当前激活模式为浅橙底朱砂字，未激活按钮奶白底，无绿色残留。
- 设置页：`v22-settings-key.png`（浅色表单，API Key 已显示为圆点掩码）、`v22-settings-flow.png`（新增「我确认流体云已正常显示」「启动悬浮窗后自动隐藏（仅就绪时）」两个开关与说明）。
- 题库页：`v22-bank.png`；浅色统计卡、浅橙分区、朱砂橙主按钮、当前开关为浅橙底朱砂字，草稿题示正常。
- 免责声明：`v22-disclaimer.png`；浅色卡片、朱砂橙章节标题，已更新作业记录答案与隐藏摘要说明。
- 确认弹窗：`v22-dialog.png`；浅色 Material Dialog，正文深色、按钮朱砂橙，无黑底残留。
- 作业记录收录回归：`record extract parsed=2; added=0 updated=2 total=2`，悬浮窗汇总卡在新主题下正常（`v22-record-import.png`）。
- 颜色扫描：`src/com/dsh/quizmate` 与资源中已无旧青绿 `#5EEAD4` / `#57E0C0` 等色值（仅启动台测试夹具仍保留自己的装饰色，不属于 APK）。

## 6. 修复的问题

- **API Key 明文回归**：浅色主题首次截图中 API Key 输入框显示明文；仅设置 `MONOSPACE` 仍未生效，最终显式调用 `etKey.setTransformationMethod(PasswordTransformationMethod.getInstance())`，重新安装后截图确认为圆点 `••••••••••••••••`。
- **文案**：恢复悬浮窗后的通知说明由「再次收起」修正为「再次隐藏」；免责声明补充作业记录答案来源与锁屏答案摘要提醒。
- **隐藏态保护**：`applyLayout` / `setMinimized` / `setHiddenForCapture` / `highlightOnly` / `bringOverlayToFront` 全部在未挂载或隐藏状态下直接返回，避免窗口已移除后继续 `updateViewLayout` / 高亮添加造成的异常。

## 7. 回归与边界

- 29 项纯逻辑测试继续全部通过；作业记录收录、通知三个动作、SystemUI 过滤与收起通知栏、内容型思考提示词保持自 v2.1 的实现，本次隐藏 / 换肤改动未破坏此链路（隐藏态下通知动作已重新实测）。
- 安卓 16 模拟器 `hasPromotableCharacteristics()=true`，`canPostPromotedNotifications()=false`，`FLAG_PROMOTED_ONGOING` 未置位的情况仍存在，因此自动检测路径在模拟器上依赖手动确认；ColorOS 16 真机是否置位与流体云具体渲染样式未上真机确认。
- 隐藏态下通知为 `VISIBILITY_PUBLIC`，答案摘要会出现在通知栏 / 锁屏；如介意锁屏泄露，请在系统通知设置里设为隐藏敏感内容或不要使用隐藏模式。
- 本轮真实模型接口继续使用本地 mock；提示词与模型真实遵从度需以实际服务为准。
