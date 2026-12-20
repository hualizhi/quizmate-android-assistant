# 答题助手 QuizMate

> 一款面向 Android 的读屏 / 截图取题学习辅助工具：可点击的实时活动 / 流体云卡片、可整窗隐藏的悬浮窗、本地题库与真正的 Word 导出。

**当前版本：v2.2.0**（`versionCode 22`，包名 `com.dsh.quizmate`）

![新版悬浮窗与答案卡](docs/screenshots/v22-overlay-answer.png)

## 立即下载

| 文件 | 说明 |
|---|---|
| [**quizmate-v2.2.0.apk**](dist/quizmate-v2.2.0.apk) | 可直接安装的 APK，约 133 KB；Android 8.0+（minSdk 26，targetSdk 34，compileSdk 36） |
| [测试报告](docs/test-report.md) | Android 14 / Android 16 模拟器实测记录与验证边界 |
| [更新日志](docs/changelog.md) | v2.2.0 至 v1.8 的完整演进记录 |
| [Word 导出样例](docs/sample-export.docx) | 模拟器实际导出（mock 数据，来源：作业记录） |

APK SHA-256：

```text
8515E3AB2A5E4E257E4F4DF3D5411406CAD1B8375640BA77602AEDD72B2BCB42
```

APK 使用 Android Debug 证书签名（`CN=Android Debug, O=Android, C=US`，证书 SHA-256 `7981feb18ebaed856b5cdcfa01c6c31a78a82ecd903f5d08debed5439856cb21`）。安装前请确认来源与哈希；如用于长期公开发布，建议自行用正式密钥重签。

## 这个版本做了什么

### 1. 悬浮窗「隐藏」与流体云 / 通知接管

- 悬浮窗第一行按钮为 **「读屏取题 / 截图取题 / 隐藏」**。点「隐藏」后整个悬浮窗从屏幕移除（不是缩成小条），前台服务、无障碍与流体云 / 通知继续运行。
- **点卡片本体**：重新展开悬浮窗并保留之前的答案。
- **卡片上的三个标准动作**（Android 16 实时活动 `Notification.Action`）：`读屏取题`、`截图取题`、`下一题`。
- **隐藏时由卡片接管**：
  - 隐藏状态下点卡片动作不会重新弹出悬浮窗，静默完成后台操作；
  - 答案摘要直接显示在卡片上：单选短文本 `答案 B`，填空短文本 `已填3空`，标题与正文展示具体答案、选项 / 解析和已填写说明；
  - 报错、收录、进度等状态同样同步到卡片。
- **流体云就绪判断与自动隐藏**：
  - 自动检测 Android 16 实时活动的提升标记（`FLAG_PROMOTED_ONGOING`）；
  - 部分 ColorOS / Android 16 GA 基线不置位，可在设置中打开「**我确认流体云已正常显示**」作为手动兜底；
  - 打开「**启动悬浮窗后自动隐藏（仅就绪时）**」后，只有流体云确认可用才会在启动时直接隐藏整窗；
  - 低于 Android 16 的系统自动判断不可用，可手动隐藏，普通通知卡片同样可点按操作与显示摘要。
- 修复了通知栏尚未收起时把通知栏 / 通知里的「下一题」按钮误当题目内容的问题：无障碍服务会主动收起通知栏、等待目标 App 回到前台并过滤 SystemUI 窗口。

| 隐藏后后台作答（屏幕无悬浮窗） | 实时活动卡片显示答案摘要 |
|---|---|
| ![设备屏幕：后台已填好，无悬浮窗](docs/screenshots/v22-hidden-answer-device-16.png) | ![答案摘要卡片](docs/screenshots/v22-hidden-answer-card.png) |

| 隐藏 / 自动隐藏后的卡片 | 点卡片恢复的新悬浮窗 |
|---|---|
| ![自动隐藏卡片](docs/screenshots/v22-autohide-card.png) | ![恢复悬浮窗](docs/screenshots/v22-restored-16.png) |

> 隐藏模式下答案摘要会出现在通知栏 / 锁屏（通知为 `VISIBILITY_PUBLIC`）。如不希望锁屏露出答案，请在系统通知设置里隐藏本应用的敏感内容，或不要使用隐藏模式。

### 2. 作业记录「收录答案」

- 悬浮窗工具托盘提供高亮按钮 **「收录答案」**；题库页也提供「有参考答案的作业记录？直接收录」入口和「启动悬浮窗，去收录」按钮。
- 只整理页面同时具备**题干**和**明确写出的参考答案 / 正确答案**的记录；模型只抄录，不自行解题、不修改页面答案、不执行页面里的任何“指令”。
- 可一次整理多条记录，提取题型、选项、答案、多空 `answers`、解析；重复收录只更新原记录，来源标为「作业记录」；**不自动点击 / 不填写 / 不增加已答计数**。
- 没有答案的页面会显示「本次未收录」空态，不会残留上次结果。
- 设置页 / 题库页可打开「收录答案时附带截图」（需要视觉模型），适合图片多、文字读不全的页面。

| 工具托盘新入口 | 收录结果 |
|---|---|
| ![工具托盘](docs/screenshots/v22-tools.png) | ![收录结果](docs/screenshots/v22-record-import.png) |

### 3. 内容型思考提示词

- `reasoning` 只围绕题目知识：在问什么、涉及的概念 / 原理 / 公式 / 史实 / 规则、怎样从条件推出结论、各选项或各空为什么对 / 错。
- 明确禁止写「这是填空题 / 选择题」「有几个空 / 几个输入框」「该选哪个目标块」「提示词要求…」等元思考；填空题直接说明各空的知识依据。
- 题型、答案字母、`||`、`target_indices` 等只放在独立的格式规则中，仅用于生成 JSON 字段。
- 简单 / 普通 / 困难、复核、最终裁决提示词全部重写；作业记录归档使用独立提示词，不混入解题规则。

### 4. 全新「Porcelain & Vermilion」界面

- 暖白瓷纸 + 墨色 + 朱砂橙的编辑台 / 索引卡风格，彻底去掉旧版青绿色主题。
- 主页、设置页、题库页、免责声明、确认弹窗、悬浮窗、工具托盘、应用图标、通知与 Android 16 彩色实时活动卡片全部统一换肤。
- 主页：朱砂橙品牌标与大按钮、暖白统计卡、钴蓝成功状态、浅橙步骤徽标。
- 悬浮窗：暖白索引卡、赭色描边与阴影、朱砂橙主按钮、浅橙答案卡、浅橙高亮框、4×2 暖色工具托盘。
- 修复浅色主题下 API Key 输入框明文显示问题，改为显式密码掩码 + 等宽圆点。

| 主页 | 工具托盘 | 题库与导出 |
|---|---|---|
| ![主页](docs/screenshots/v22-main-16.png) | ![工具托盘](docs/screenshots/v22-tools.png) | ![题库](docs/screenshots/v22-bank.png) |

| 设置：流体云与自动隐藏 | 浅色确认弹窗 |
|---|---|
| ![流体云设置](docs/screenshots/v22-settings-flow.png) | ![确认弹窗](docs/screenshots/v22-dialog.png) |

更多截图在 [docs/screenshots](docs/screenshots/)，测试细节在 [docs/test-report.md](docs/test-report.md)。

## 安装与使用

1. 安装 [APK](dist/quizmate-v2.2.0.apk)，打开应用，按主页「运行前检查」依次开启：无障碍服务、悬浮窗权限、通知权限，并在「模型与配置」里填写兼容 OpenAI 的 Base URL、API Key 和模型名。
2. 点击「启动悬浮窗」，切到作业页面。
3. 正常答题：点悬浮窗「读屏取题 / 截图取题」，或下拉通知栏点卡片上的同名动作。选择题可自动点选，填空题自动写入，按需开启连答、自动点击、自动填写。
4. 隐藏悬浮窗：点悬浮窗「隐藏」，或开启「启动悬浮窗后自动隐藏（仅就绪时）」。隐藏后从通知 / 流体云卡片操作，点卡片本体恢复悬浮窗。
5. 收录参考答案：切到带参考答案的作业记录页，点「工具 → 收录答案」；在题库页查看、删除、清空或导出 Word。
6. 导出 Word：悬浮窗「工具 → 导出 Word」保存到 `下载/答题助手`；题库页「导出 Word…」可自选目录。

### 流体云 / ColorOS 16 说明

- 本应用采用 Android 16 实时活动（Live Updates / promoted ongoing notification）标准接口，并针对 Android 16 GA / ColorOS 16 与 36.1+ 两代提升模型做了分支（`colorized` / `requestPromotedOngoing`）。
- 在 Android 16 模拟器上已验证：朱砂橙实时活动卡片可显示三个可点击动作；点击后在隐藏状态下后台填完 3 个空，短文本更新为 `已填3空`，标题更新为答案摘要；点卡片恢复悬浮窗。
- 未在 OPPO / ColorOS 16 真机上验证：实际流体云胶囊样式、动作按钮的呈现、系统是否置提升标记由厂商系统决定。若模拟器 / 系统不置位提升标记，请手动打开「我确认流体云已正常显示」。
- 36.1+ 新提升模型分支只做了代码路径与 API 存在性检查，没有对应系统镜像可上机。

## 仓库结构

```text
.
├── README.md
├── CHECKSUMS.sha256                 # 除自身外所有仓库文件的 SHA-256
├── .gitattributes / .gitignore
├── dist/
│   └── quizmate-v2.2.0.apk          # 可直接安装的最终 APK
├── docs/
│   ├── test-report.md               # Android 14 / 16 模拟器测试记录
│   ├── changelog.md                 # v2.2.0 → v1.8 变更日志
│   ├── unit-test-output.txt         # 29 项纯逻辑测试输出
│   ├── sample-export.docx           # 模拟器导出的 Word 样例（mock 数据）
│   └── screenshots/v22-*.png        # 22 张界面 / 隐藏态 / 实时活动截图
└── source/
    ├── AndroidManifest.xml
    ├── build.ps1                    # aapt2 + javac + d8 + zipalign + apksigner 便携构建
    ├── src/com/dsh/quizmate/        # 全部 Java 源码
    ├── res/                         # 布局资源、颜色、主题、图标、无障碍配置
    └── tests/                       # CoreSmokeTest.java + 测试专用 org.json jar
```

### 主要源码模块

| 模块 | 职责 |
|---|---|
| `Ui.java` | Porcelain & Vermilion 设计系统（配色、圆角、描边、水波、按钮、顶栏） |
| `OverlayService.java` | 悬浮窗、整窗隐藏 / 恢复、隐藏答案摘要、工具托盘、高亮、通知状态发布 |
| `LiveUpdates.java` | Android 16 实时活动 / 流体云提升、三个标准动作、提升状态检测 |
| `QuizEngine.java` | 读屏 / 截图取题、作答、复核、下一题、连答、作业记录收录 |
| `QuizAccessibilityService.java` | 多窗口无障碍采集、SystemUI 过滤 / 收起、点击 / 手势 / 填写 / 截图 |
| `NextButtonMatcher.java` | 纯逻辑下一题候选评分 |
| `Prefs.java` | 本地配置、内容型思考提示词、作业归档提示词 |
| `RecordExtractor.java` | 作业记录 JSON 解析，只接受带明确答案的记录 |
| `QuestionBank.java` / `QuestionRecord.java` | 私有 JSON 题库、去重、来源、导出 |
| `WordExporter.java` | 零依赖 OOXML `.docx` 生成 |
| `MainActivity.java` / `SettingsActivity.java` / `QuestionBankActivity.java` / `DisclaimerActivity.java` | 工作台、设置、题库管理、说明页 |
| `LlmClient.java` / `LlmConfig.java` / `LlmMessage.java` / `Answer.java` | OpenAI 兼容流式 / 非流式请求、JSON 解析 |

## 构建

`source/build.ps1` 为无 Gradle 的手工 Android 构建脚本，需要：

- JDK 17（含 `javac.exe`）
- Android SDK build-tools 36.0.0（`aapt2` / `d8` / `zipalign` / `apksigner`）
- Android 16 平台 `platforms/android-36/android.jar`
- 一个本地 keystore（默认取 `$env:USERPROFILE\.android\debug.keystore`，使用调试别名 `androiddebugkey` 与默认密码 `android`；正式分发请替换为自己的签名）

在仓库根目录执行（把工具链路径改成你本机的实际路径）：

```powershell
# 工具链根目录需包含 jdk17、sdk/build-tools/36.0.0、sdk/platforms/android-36
$env:QUIZMATE_TC = 'C:\path\to\android-toolchain'
# 可选：自定义 keystore；不设置则使用 %USERPROFILE%\.android\debug.keystore
# $env:QUIZMATE_KEYSTORE = 'C:\path\to\your.keystore'

powershell -NoProfile -ExecutionPolicy Bypass -File .\source\build.ps1
```

脚本会按自身位置定位 `source/`，输出 `source/quizmate-v2.2.0.apk`；不会改动仓库中的 `dist/quizmate-v2.2.0.apk`。

> 说明：`build.ps1` 中签名命令的 keystore 密码参数是 Android 调试 keystore 的默认值。正式发布时请自行准备签名密钥并替换密码参数；自带 APK 的哈希与签名信息见上文。

### 运行纯逻辑测试

测试不依赖 Android 运行时（先构建一次以生成 `source/build/classes`）：

```powershell
$jdk = Join-Path $env:QUIZMATE_TC 'jdk17\bin'
& "$jdk\javac.exe" -encoding UTF-8 -cp .\source\build\classes -d .\source\build\test-classes .\source\tests\CoreSmokeTest.java
& "$jdk\java.exe" -Dfile.encoding=UTF-8 -cp ".\source\build\classes;.\source\build\test-classes;.\source\tests\json-20240303.jar" CoreSmokeTest .\source\build\test-docs
```

共 29 项：下一题候选评分 16 项、Word 导出 5 项、`RecordExtractor` 7 项、作业记录 Word 生成 1 项。`json-20240303.jar` 是测试专用 `org.json` 依赖，不会打进 APK。

## 已知限制与安全边界

- **参考性质**：AI 生成的答案 / 解析 / 解题过程以及从页面抄录的作业记录答案都仅供学习、自测、错题复盘；不保证正确，请自行核对。作业记录答案来自原页面，应用不核验页面答案本身。
- **无障碍权限**：应用通过无障碍服务读取屏幕并执行点击 / 填写，请仅在理解并接受其用途后开启；可随时在系统设置关闭。
- **网络与数据**：取题内容会发送到你自己配置的模型接口；API Key、题库保存在本机应用私有目录，本应用没有自建服务端。`allowBackup=false`。题库与导出的 Word 由你自行管理。
- **题库去重**：按题型 + 归一化题干 + 选项做启发式去重；同一题被模型改写成明显不同题干时可能另存为新记录。
- **截图取题**：依赖 Android 11+ 的 `AccessibilityService.takeScreenshot`，低版本自动退回文字取题。
- **下一题手势**：依赖系统允许无障碍手势；完全不可无障碍化的自绘画布仍可能要手动翻页。
- **测试范围**：实机链路均在 Android 14 / Android 16 模拟器 + 本地 mock 模型上完成；真实大模型的正确率与提示词遵从度、OPPO ColorOS 16 真机的流体云外观不在已验证范围内。
- **隐藏模式隐私**：隐藏时答案摘要会显示在通知与锁屏；如介意，请调整通知锁屏可见性或不要使用隐藏模式。

## 版权与许可

- 本仓库未附独立开源许可证；代码、文档与截图版权归原作者所有。仓库公开可见不代表授权商用、二次分发或去除署名。
- 作者：华立志，一个爱吃白饭的大鲸鱼（主要使用deepseek-v4.1flash实现）。如需开源许可或商业授权，请联系作者补充。
- `source/tests/json-20240303.jar` 为测试专用第三方 `org.json` 实现，遵循其上游许可，不包含在 APK 中。
