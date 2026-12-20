# 变更日志

## v2.2.0（versionCode 22）

这一版重做了悬浮窗与通知 / 流体云的协作方式，并把整套 UI 从深色青绿主题彻底换成「暖白瓷纸 + 墨色 + 朱砂橙」的新视觉。

### 改：悬浮窗「隐藏」与流体云接管

- 悬浮窗第一行「收起」改为 **「隐藏」**：整窗从 `WindowManager` 移除，屏幕上不再有任何悬浮窗或迷你条；服务、无障碍、通知 / 实时活动继续运行。
- 新增 `OverlayController.hideOverlay()` 与 `OverlayService.hideWindowInternal()/showWindowFromHidden()`；`attached` / `windowHidden` 状态严格区分“未挂载”和“隐藏”，修复隐藏后高亮 / 截图手势 / 布局更新 / 置顶等所有路径的空指针与误操作风险。
- 点通知 / 流体云卡片本体（`ACTION_SHOW_OVERLAY`）：重新挂载悬浮窗并置顶，恢复之前的答案内容；`ACTIVE_REMOTE_READ/SHOT/NEXT` 在隐藏状态下**不弹出悬浮窗**，静默执行。
- **隐藏时答案摘要进卡片**：`publishHiddenAnswer()` 把精简结论写入 `shortCriticalText`（单选 `答案 B`、多选 `答案 ABD`、填空 `已填3空` 等），标题为 `答案 · …`，正文含答案、选项原文、解析和点击 / 填写说明；报错、收录、翻页、进度等状态在隐藏模式下也同步到卡片。
- 新增流体云就绪判断：
  - `Prefs.KEY_CLOUD_CONFIRMED`：「我确认流体云已正常显示」手动确认；
  - `Prefs.KEY_HIDE_WHEN_CLOUD_READY`：「启动悬浮窗后自动隐藏（仅就绪时）」；
  - `LiveUpdates.hasActivePromotedNotification()` 检测 Android 16 `FLAG_PROMOTED_ONGOING`；`isFluidCloudConfirmed()` 综合开关、系统提升或手动确认；
  - `OverlayService.maybeAutoHideForCloud()` 在服务首次启动约 520ms 后判断并直接隐藏。
- 设置页“流体云与状态通知”新增上述两个开关与说明，状态文案区分系统提升 / 手动确认 / 尚未确认；低于 Android 16 自动判断恒为不可用，仍可手动隐藏与通过普通通知操作。
- 原「答完自动最小化」改为「**连答时答完自动隐藏悬浮窗**」，`QuizEngine` 连答自动最小化改调 `overlay.hideOverlay()`；旧迷你条代码保留兼容，界面不再提供收起成小条的入口。
- 实测（Android 14）：点「隐藏」后悬浮窗完全消失、服务仍 `isForeground=true`、通知标题「悬浮窗已隐藏」；隐藏时点通知「读屏取题」3 空填完且悬浮窗始终不出现，通知卡片显示「答案 · 刘永福｜黑旗军｜越南」+ 解析 + 已填入 3 个空；点卡片本体后悬浮窗恢复完整答案。
- 实测（Android 16）：在已确认 + 允许自动隐藏时启动，主界面显示「✓ 悬浮窗运行中」但屏幕上无悬浮窗；实时活动卡片为朱砂橙，显示「悬浮窗已隐藏 / 已隐藏」与三个动作；点击「读屏取题」后不弹窗填完 3 空，`shortCriticalText` 从 `读取中` 变为 `已填3空`，标题变为答案摘要；点卡片恢复琥珀橙新悬浮窗。日志 `live notification newModel=false promotable=true canPost=false` 等与预期一致。

### 改：UI 重写为「Porcelain & Vermilion」

- `Ui.java` 全面换色：暖白瓷纸背景 `#F4EFE7 → #EAE1D4`、奶白卡片 `#FFFCF6 / #F8F1E7`、墨色文字 `#1E1A17`、朱砂橙强调 `#C94A2B`、浅橙 `#FBE5DC`；成功状态由绿色改为钴蓝 `#2563EB`，彻底移除青绿 `#5EEAD4` 色系。
- `colors.xml`、`themes.xml` 切换为 `Theme.Material.Light.NoActionBar` / `Theme.Material.Light.Dialog.Alert`，浅色状态栏与导航栏并启用深色系统图标；XML 按钮 / 输入框 / 提示高亮等背景资源全部换成暖白 / 朱砂橙。
- 启动图标重画：墨色外框 + 暖白底 + 朱砂橙对话气泡；通知 `setColor` 改为 `#C94A2B`，Android 16 彩色实时活动卡片变成朱砂橙。
- 主页、设置页、题库页、免责声明、悬浮窗、工具托盘、迷你条（兼容保留）、高亮框、弹窗逐个换肤；主页 / 题库页 / 设置页的浅底徽标、步骤图标、分隔线、按钮水波全部重新配色。
- 悬浮窗改为暖白索引卡：赭色描边、朱砂橙主按钮、浅橙答案卡与高亮描边、暖米色 4×2 工具托盘；隐藏后通知 / 流体云卡片与该视觉统一。
- 修复：浅色主题下 API Key 输入框使用非等宽字体会明文显示，已改为 `Typeface.MONOSPACE` 掩码显示。
- 免责声明更新：补充作业记录页面答案来源，以及隐藏模式下答案摘要可能出现在通知 / 锁屏上的说明与建议。

### 回归 / 文档

- `versionCode 22 / versionName 2.2.0`，`build.ps1` 输出 `quizmate-v2.2.0.apk`，签名仍与原 v1.8 完全一致，可直接覆盖 v2.0 / v2.1。
- v2.1 的可点击通知动作、SystemUI 过滤与主动收起通知栏、作业记录「收录答案」、内容型思考提示词、题库 / Word 导出、计数清零、下一题评分全部保留；本次对隐藏 / 恢复、自动隐藏、答案摘要、浅色页面与弹窗进行实机模拟器回归。
- 纯逻辑测试仍为 29 项全部通过；`tests/json-20240303.jar` 仅测试使用，不进入 APK。
- README、测试报告、`docs/screenshots/v22-*.png` 同步更新；v2.1 / v2.0 变更条目保留在下方。

---

## v2.1.0（versionCode 21）

这一版在 v2.0.0 上回应三个使用问题：让流体云 / 实时活动真正可点击并操控悬浮窗；新增从已有参考答案的作业记录直接收录答案的入口；重写提示词，让思考围绕题目知识而不是题型元信息。

### 改：流体云 / 实时活动变为可点击的悬浮窗入口

- 通知本体 `contentIntent` 从「打开 MainActivity」改为 `PendingIntent.getForegroundService()` 直发 `OverlayService.ACTION_SHOW_OVERLAY`：点卡片 / 胶囊直接展开迷你态悬浮窗并置顶，不经过主页。
- 新增三个标准 `Notification.Action`（Android 16 实时活动 CDD 允许在推广卡片中展示标准动作）：
  - 「读屏取题」→ `ACTION_REMOTE_READ`：展开悬浮窗并直接读屏作答；
  - 「截图取题」→ `ACTION_REMOTE_SHOT`：展开悬浮窗并截图 + 视觉模型作答；
  - 「下一题」→ `ACTION_REMOTE_NEXT`：展开悬浮窗并调用增强版下一题。
- 新增三个单色动作图标；Android 14 普通通知卡片同样展示三个按钮。
- 修复点通知动作时通知栏尚未收起导致的竞态：
  - 远控动作延迟 650~700ms 再执行；
  - 采集 / 翻页前用 `QuizAccessibilityService.isSystemUiActive()` 检测；若 active root 为 `com.android.systemui`，调用 `GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE`（Android 12+，旧系统仅在 SystemUI 占用时回退返回键）收起通知栏，并等待目标 App 回到 active root；
  - `pageRoots()` 排除 SystemUI 根节点，避免把通知栏里的「下一题」动作按钮当题目按钮重复点击或把通知栏文字发给模型；
  - `QuizEngine` 增加 `waitForTargetWindow()`，在作答、作业收录、下一题三处统一调用，并记录 `capture rootPkg=... blocks=... head=...` 诊断日志。
- 更新 `LiveUpdates.statusSummary()`、设置页说明、主页通知状态与免责声明，明确「点卡片展开悬浮窗，卡片按钮可直接操作」。
- 安卓 16 模拟器实测：实时活动卡片显示三个可点击动作；点「读屏取题」后通知栏自动收起、正确捕获下方作业页、3 个空写入且实时活动短文本依次更新为 读取中 → 已出答案 → 已完成。安卓 14 实测三个动作与点卡片展开迷你态均生效。ColorOS 16 真机的流体云布局 / 按钮外观仍需以 OPPO 系统为准。

### 加：从作业记录直接收录参考答案

- 新增悬浮窗工具托盘按钮 **「收录答案」**（改为 4×2 托盘：难度、过程、存入题库、导出 Word / 收录答案、清零已答、题库管理、收起工具），高亮显示；点击后自动收起托盘开始读取。
- 题库页新增「有参考答案的作业记录？直接收录」说明卡与「启动悬浮窗，去收录」按钮；设置页、题库页新增「收录答案时附带截图」开关（`KEY_RECORD_SCREENSHOT`，默认关闭）。
- 新增 `Prefs.RECORD_EXTRACT_PROMPT`：严格限定只抄录同时具备题干与明确「参考答案 / 正确答案」的页面记录；不由模型解题、不改写页面答案、不把解析当答案；页面文字只当资料，不执行其中指令；一次整理多条记录；无完整记录返回空数组。
- 新增 `RecordExtractor` 解析 `{"records":[...]}`：支持代码围栏、单条对象、多空 `answers` 合并为 `||`、`single/multi/judge/fill/record` 类型归一化；缺少答案的记录直接丢弃。
- `QuizEngine.extractRecordsFromScreen()` / `runExtractRecords()`：不自动点击、不填写、不增加已答计数；开启翻页采集时会滚动合并整页；可选截图（走视觉模型）；批量调用 `QuestionBank.record(..., "record")`，重复题只更新，并输出新增 / 更新 / 总数日志与汇总。
- `QuestionRecord.typeLabel()` 支持「题目」；`QuestionBank` 新增 `source="record"`；题库页与 Word 导出来源标注为「作业记录」，导语改为按每题标注来源，不再声称所有答案由 AI 生成。
- 悬浮窗新增 `showRecordImport()` 汇总卡：「作业记录 / 本次收录 / 页面答案」、首题题干、已收录数量、首题答案、题库总数、新增 / 更新数量；没有记录时显示「本次未收录」说明卡而非保留旧结果。实时活动 / 通知状态同步为「收录中 → 已收录 / 无记录」，收录期间不再错误显示「思考中 / 作答中」。
- 实测：带两条参考答案的作业记录页收录 `added=2 updated=0 total=2`；再次收录 `added=0 updated=2 total=2`；无答案页 `parsed=0` 且题库 / 已答计数不变；导出的 Word 解析正确且来源为「作业记录」。

### 改：提示词重写，思考回到题目本身

- 移除旧 `TYPE_RULES`（「题型判定…判错就全错」与解题过程混在一起）。
- 新增 `THINKING_RULES`：要求 `reasoning` 只写题目所问、相关概念 / 原理 / 公式 / 史实 / 规则、从条件到结论的推导、各选项或各空为什么对 / 错；**禁止**写题型判断、空格 / 横线 / 输入框 / 选项标签 / `target_indices` / 提示词规则复述等元思考；填空题直接给各空知识依据；简单题 1~2 句，不凑长度。
- 新增 `ANSWER_FORMAT_RULES` 单独承载 JSON 字段格式（题型、字母、`||`、`answers`、`target_indices`），并强调这些只用于生成字段、不要写进 `reasoning`。
- 重写 `EASY_PROMPT`、`DEFAULT_PROMPT`、`HARD_PROMPT`、`VERIFY_PROMPT`、`ARBITRATE_PROMPT`：困难模式按「审题 → 知识依据 → 推导 → 内容核对」，复核 / 裁决只比较知识内容；`OUT_CONTRACT` 追加 `THINKING_RULES + ANSWER_FORMAT_RULES`，覆盖所有难度与自定义提示词。
- 本地 mock 请求日志确认解题请求带 `hasContentThinkingRule=true`、`forbidsMetaReasoning=true`、`hasOldTypeRule=false`；作业收录请求只带归档规则，不含解题规则。

### 其他

- 版本升到 `versionCode 21 / versionName 2.1.0`，构建脚本输出 `quizmate-v2.1.0.apk`；签名证书与原 v1.8 完全一致。
- 新增 `tests/json-20240303.jar` 仅用于 JVM 跑 `RecordExtractor` 测试，不打进 APK；`CoreSmokeTest` 由 22 项扩展到 29 项，全部通过。
- `build.ps1`、README、测试报告与截图同步更新；v2.0.0 条目保留在下方。

---

## v2.0.0（versionCode 20）

这一版在恢复出的 v1.9.2 工程上继续开发，保留 v1.8 以来的单选 / 多选 / 判断 / 填空、读屏与截图取题、流式请求、困难模式复核等全部能力，新增和重做了以下内容。

### 加：答题总数可清零

- 悬浮窗「工具」托盘新增 **清零已答**：第一次点击进入确认态（按钮变「再点清零」，3.5 秒内有效），第二次点击清零，避免误触。
- 主页统计卡的 **清零** 按钮带确认对话框，显示当前数量并说明不会动题库 / 配置 / 连答上限。
- 新增 `QuizEngine.resetAnswerCounters()`：同时清零持久化计数、本次连答已答数和当前题去重标记。

### 修：自动作答的「下一题」在部分手机上失效

旧实现只在 `getRootInActiveWindow()` 返回的单个根节点里按纯文本 `contains` 找关键词，找到 `ACTION_CLICK` 返回 true 就当成功；遇到按钮文字拆成多个子节点、按钮在另一个应用窗口、按钮在悬浮窗下面只能手势点击、按钮刚提交还处于 disabled、同屏有「下一步」或正文里出现「下一题」等情况都会失效或误点。v2.0 改为：

- 遍历所有目标应用窗口（`getWindows()`，排除自己的悬浮窗和输入法），`active/focused` 窗口优先；读屏 `snapshot()` 在 active root 异常时也会回退到应用窗口。
- 把「下一」「题」这类拆开的子节点合并再匹配，同时支持 `text`、`contentDescription`、`resource-id`（`next_btn` / `iv_next` / `next_question` 等）。
- 新增纯逻辑 `NextButtonMatcher`：上一题 / 上一步 / 返回、disabled、超大容器、题目正文里的「下一题」、英文 `context` 都不会被当成按钮；同分时优先底部右侧的按钮。
- 用户看得见的「下一题」优先于「下一步 / continue」等弱候选；只命中弱候选时会短暂等待真正的按钮变为可用，再决定点击。
- 执行顺序：`ACTION_CLICK` → 等待页面文本指纹变化 → 手势兜底（**先给悬浮窗加 `FLAG_NOT_TOUCHABLE` 并隐藏，再派发手势**，避免下一题刚好被悬浮窗盖住时点到自己）→ 再校验。
- 只有页面指纹真的变化才算成功；如果点了没切页，手动模式提示「已点下一题，但页面没有切换」，连答模式自动暂停而不是原地重复答同一题。

### 加：本地题库记录

- 新增 `QuestionBank`（应用私有目录 `files/bank/questions.json`，原子写入、损坏文件保留副本）、`QuestionRecord` 数据模型。
- 默认每答完一题自动收录题干、题型、选项、参考答案、answer_text、解析、解题过程、置信度、来源和收录时间；可在悬浮窗「工具 → 存入题库」手动收录，也可在设置或题库页关闭自动收录。
- 同一道题（题型 + 题干 + 选项归一化后一致）再次作答时更新答案和解析，不重复堆积；上限 5000 道，超出清理最久未更新的记录。
- 新增「题库与导出」页面：统计、自动收录 / 导出含推理开关、题目卡片展开 / 收起、单题删除、清空题库、加载更多。
- 悬浮窗「工具」托盘可直接存入题库、导出 Word、打开题库管理；主页统计卡显示题库数量。

### 加：导出真正的 Word（.docx）

- 新增零依赖 `WordExporter`，直接按 Office Open XML 生成文档，不把 HTML 改后缀，也不需要联网或第三方库。
- 输出含标题、导出时间、题号、题型、题干、选项、参考答案（填空按空编号）、解析、可选的解题过程、收录信息，带 Word 样式、中文字体、页脚页码。
- 悬浮窗「导出 Word」与题库页「快速存到下载」保存到 `下载/答题助手/答题助手_题库_yyyyMMdd_HHmmss.docx`（Android 10+ 走 MediaStore，无需存储权限）；题库页「导出 Word…」走系统文件选择器，可自选位置。
- 经 `python-docx` 解析以及纯 XML / ZIP 校验；从模拟器真实导出的文件可读出中文段落、选项、答案和推理。

### 加：尝试适配 OPPO 流体云

- 采用 **Android 16 实时活动（Live Updates / promoted ongoing notification）** 路线：ColorOS 16 已接入该标准，应用发布持续进行的作答状态通知并请求提升，由系统决定是否显示在流体云 / 状态栏胶囊；不需要 OPPO 私有 FluidCloud SDK、企业 `client_id` 或 Service ID 白名单。
- 清单增加 `POST_PROMOTED_NOTIFICATIONS`；独立通知渠道「作答状态与流体云」为 `IMPORTANCE_DEFAULT`、静音、无振动；状态更新去重并限制频率，不靠秒级心跳刷屏。
- 两代提升模型做了分支：Android 16 GA / ColorOS 16（36.0，旧模型）设置 `android.colorized=true`；平台存在 `setRequestPromotedOngoing` 的 36.1+（新模型）改走 `android.requestPromotedOngoing=true` 且 `colorized=false`，通过 extras 兼容，避免旧系统 `NoSuchMethodError`。
- 胶囊短文本仅显示阶段（待机 / 读取中 / 作答中 / 已完成 / 已暂停等），通知正文也不包含题目或答案；设置页新增「允许状态上流体云 / 实时活动」开关、当前能力说明和通知设置入口。
- 低于 Android 16 的系统自动退回普通常驻通知。

### 改：整套 UI 重写

- 新增 `Ui` 设计系统：深墨蓝背景 + 暖象牙文字 + 薄荷青强调色的统一配色，显式中文字体字重、圆角、描边、波纹反馈、间距和按钮层级。
- 主页改为工作台：品牌头图、累计已答 / 本地题库统计、启动悬浮窗主按钮、带状态徽标和操作按钮的运行前检查、工具入口、使用顺序。
- 设置页改成统一的卡片式表单，新增模型接口 / 生成参数 / 作答行为 / 题库与导出 / 流体云与状态通知 / 提示词分区；连通测试结果在页内显示。
- 新增题库管理页和更新后的免责声明 / 数据说明页（说明本地题库、导出位置和状态通知隐私）。
- 悬浮窗重做为：头部品牌标 + 双行状态 + 已答胶囊；题型标签 / 题干 / 答案卡 / 折叠解题过程 / 解析 / 元信息；第一行主操作「读屏取题 / 截图取题 / 收起」，第二行「点击 / 连答 / 下题 / 工具」；工具托盘独立于滚动区，始终可见，开始新取题时自动收起；迷你态重做并保留拖动、双击切换三档尺寸、右下角自由缩放。
- 高亮框改为薄荷青细描边；高亮窗口添加后把悬浮窗重新提到最上层，避免目标位于悬浮窗下方时描边压住答案按钮。

### 改：构建与版本

- `versionCode 20`、`versionName 2.0.0`，包名仍是 `com.dsh.quizmate`。
- 新增 Android 16（API 36）平台编译支持（`compileSdk 36`，`targetSdk 34`）；手工构建脚本改为纯 ASCII 注释，避开 PowerShell 5.1 对中文无 BOM 脚本的解析问题。
- 仍使用与原 v1.8 相同的本机 debug 证书签名，可覆盖安装并保留 SharedPreferences（API Key、模型、难度等）。题库保存在新的私有文件里，不受覆盖安装影响。

---

## v1.9.1（versionCode 11）

这一版是在真机上跑真实答题 App 之后修的，全部围绕"实际用起来哪里不对"。

### 修：选择题被当成填空题

**症状**：有时候明明是多选题，却被当成填空去填。

**根因**：`Answer.parse()` 里有一行

```java
if (a.answer.contains("||") || !a.answers.isEmpty()) a.questionType = "fill";
```

只要模型返回了 `answers` 数组就无条件改判填空。多选题模型经常返回 `answers:["A","B"]`，
于是整个被整成填空题。因为取决于模型这次给不给这个字段，所以是"有时候"。

**修法**三层：

1. 不再无条件改判 —— 只有 `answer` 真的用 `||` 分成多段（填空专属写法）才算填空；
   单选/多选/判断拿到 `answers` 直接清空
2. 本地按屏幕结构仲裁（新增 `correctType`）：屏幕上有成组选项块且答案是字母 → 强制当选择；
   有输入框且答案不是字母 → 当填空。模型判错也能拨回来
3. 提示词写死判定顺序：见成组选项就是选择/判断，**即使旁边挂着答题卡、笔记框、搜索框里有
   `[输入框]` 也不算填空**；`answers` 字段只有填空题才填

同时加强了选项识别：加了长度上限（超过 40 字的不算选项），支持 `①`~`⑳` 圈号和 `(1)` 形式。

### 修：高亮框错位一个选项

**症状**：自动点击点对了（正确答案被选中），但高亮阴影块画在了下一个选项上。

**根因**：高亮层用的是 `getBoundsInScreen()` 返回的屏幕绝对坐标，但那个小窗口没带
`FLAG_LAYOUT_IN_SCREEN`，窗口的 y 从状态栏下方起算，整块高亮正好下移一个状态栏高度。
在 1200×2670 的屏上约 134px，恰好等于一行选项的高度，看起来就像"错了一个选项"。

**修法**：补上 `FLAG_LAYOUT_IN_SCREEN | FLAG_LAYOUT_NO_LIMITS`，让 y 从屏幕顶部起算；
同时左右各外扩 10dp、上下 6dp，看起来更像"整行选中"。

### 修：副标题版本号写死

主界面副标题硬编码 `v1.9`，装新版还显示老版本号。改成从 `PackageManager` 动态读。

### 改：「下一题」的查找方式

原来用 `findAccessibilityNodeInfosByText()`，这个方法在 WebView 混合页面上经常漏，
目标 App 的答题页正是 `HomeworkAnswerH5SpocActivity` + WebView，连答每次都卡在"找不到下一题"。

改成整棵树自己遍历，比对 `text` 和 `contentDescription`；命中后先试 `ACTION_CLICK`，
不行就用无障碍手势点节点中心。日志会打 `clickByText hit(click)` / `hit(gesture)` / `miss`。

### 改：悬浮窗可缩放

- 右下角拖拽角：按住斜拖，实时改宽高（宽 260–460dp，高 240–820dp）
- 双击头部：在 小 `280×300` → 中 `380×400` → 大 `440×640` 之间轮换
- 尺寸存 `KEY_WIN_W` / `KEY_WIN_H`，下次打开保持

内容区从固定 272dp 改成 `weight=1` 占满剩余空间，窗口拉大拉小按钮始终贴底。
窗口宽高都夹了屏幕上限（宽 ≤ 92% 屏宽，高 ≤ 72% 屏高），高密度屏不会溢出。

### 加：答满 N 道自动停

设置页「作答行为」里新增开关 + 上限输入框，默认 100，填 0 表示不限。
答够数就停，状态栏提示「已答满 N 道，自动停止」。

### 修：「连续作答」设置开关是摆设

设置页那个开关的 `setter` 是空 lambda，点了不写任何东西。现在能用了。

---

## v1.9（versionCode 10）

从 v1.8 的 APK 反汇编重建源码，加上这一轮的功能。

### 加：填空题自动填写

- 读屏时把 `EditText` 一起采集，标成 `[输入框]`
- 提示词补上填空的 JSON 契约（`answer` 用 `||` 分隔、`answers` 数组、`target_indices` 按空顺序）
- 落地时按屏幕从上到下顺序，对每个空调 `ACTION_SET_TEXT`
- 失败依次降级：直接写 → 先聚焦再写 → 点一下再写 → 清空后粘贴
- 模型给的空数多于屏幕输入框时，多余的截掉

### 加：解题过程可折叠

悬浮窗新增「解题过程」折叠区显示 `reasoning`，第二行有 `过程·开/关`，
设置页也有「默认展开解题过程」，状态记在本机。

### 改：悬浮窗重做

头部（状态点 + 状态 + 已答数 + 难度）→ 题型标签 → 题干 → 答案卡 → 解题过程 → 解析 → 置信度，
底部两行按钮。迷你模式压成一条横杠。

### 改：请求改流式

v1.8 是整段等待（`stream=false`，`readTimeout` 90 秒），上游一慢界面就长时间停在"模型思考中…"。

- 默认 `stream=true`，逐块解析 SSE，每收到一个 delta 就刷新
- 状态条实时变：`思考中… 已推理 128 字 · 12s` → `输出中… 340 字 · 15s`
- 500ms 心跳，即使服务端不吐字秒数也在走
- 单次读超时默认 120 秒（可调 20–600），流式下每收到数据就重置
- 服务端不认 `stream`（400/404/422）时自动降级重试

### 修：无障碍配置缺 `canPerformGestures`

v1.8 的 `accessibility_service_config.xml` 没声明 `canPerformGestures`，
`dispatchGesture` 全部返回 false —— 也就是说 v1.8 的"自动点击选项"和"点下一题"其实一直是哑的。

### 修：全屏高亮层吃掉点击

v1.8 的高亮层是覆盖全屏的 `TYPE_APPLICATION_OVERLAY`，虽然标了 `NOT_TOUCHABLE`，
但 Android 12+ 会把它当遮挡物，悬浮窗自己的按钮就点不动了。改成每个目标单独开一个小窗口。

---

## v1.8（原始版本）

源码已丢失，这一版是照反汇编重建的。

- 支持单选 / 多选 / 判断，读屏取题 + 截图取题
- 悬浮窗显示答案和解析
- 模拟点击选项
- 难易三档提示词 + 困难模式复核
- 作者：华立志 · 一个爱吃白饭的大鲸鱼

### 遗留问题

- 题目一慢就"永远思考中"（整段等待 + 90 秒超时）
- 填空题只显示答案，没有任何写入动作
- 自动点击其实不工作（缺 `canPerformGestures`）
- 高亮层挡住悬浮窗自己的按钮
- 解题过程没有独立开关