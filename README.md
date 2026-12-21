# 课岛 · 课程表

[![License: MITNC-1.0](https://img.shields.io/badge/License-MITNC--1.0-red.svg)](LICENSE)

课岛是一款面向大学生的 Android 课程表应用：从教务系统读取课表，或用课表截图识别课程；支持周课表、今日视图、手动日程、上课提醒，并优先通过 GitCode 更新清单检查更新、失败时回退 GitHub Releases。

项目使用 **Kotlin + Jetpack Compose + Material 3**，默认青绿色岛屿主题，支持深色模式与 Android 12+ 动态取色。

## 界面预览

真机截图，使用内置示例课表。

<table>
  <tr>
    <td align="center" width="250"><img src="docs/screenshots/02-timetable.png?v=20261217" width="250" alt="周课表"><br/>周课表</td>
    <td align="center" width="250"><img src="docs/screenshots/04-today.png?v=20261217" width="250" alt="今日与下一节"><br/>今日与下一节</td>
    <td align="center" width="250"><img src="docs/screenshots/05-course-detail.png?v=20261217" width="250" alt="课程详情"><br/>课程详情</td>
  </tr>
  <tr>
    <td align="center" width="250"><img src="docs/screenshots/10-edu-review.png?v=20261217" width="250" alt="教务识别结果"><br/>教务系统导入 · 核对</td>
    <td align="center" width="250"><img src="docs/screenshots/11-ocr-review.png?v=20261217" width="250" alt="图片识别结果"><br/>图片识别 · 核对</td>
    <td align="center" width="250"><img src="docs/screenshots/07-import-hub.png?v=20261217" width="250" alt="导入方式"><br/>三种导入方式</td>
  </tr>
  <tr>
    <td align="center" width="250"><img src="docs/screenshots/06-settings.png?v=20261217" width="250" alt="设置与学期作息"><br/>设置与学期作息</td>
    <td align="center" width="250"><img src="docs/screenshots/08-notification-diagnostics.png?v=20261217" width="250" alt="通知测试与诊断"><br/>通知测试与诊断</td>
    <td align="center" width="250"><img src="docs/screenshots/09-timetable-dark.png?v=20261217" width="250" alt="深色课表"><br/>深色模式</td>
  </tr>
  <tr>
    <td align="center" width="250"><img src="docs/screenshots/13-period-settings.png?v=20261217" width="250" alt="节次时间设置"><br/>节次时间</td>
    <td align="center" width="250"><img src="docs/screenshots/14-today-agenda.png?v=20261217" width="250" alt="今日日程与课程"><br/>今日手动日程</td>
    <td align="center" width="250"><img src="docs/screenshots/15-reminder-reliability.png?v=20261217" width="250" alt="提醒可靠性"><br/>电池优化与后台守护</td>
  </tr>
  <tr>
    <td align="center" width="250"><img src="docs/screenshots/20-time-picker.png?v=20261217" width="250" alt="时钟时间选择"><br/>时钟时间选择</td>
    <td align="center" width="250"><img src="docs/screenshots/17-ai-settings.png?v=20261217" width="250" alt="AI 识别设置"><br/>AI 识别设置</td>
    <td align="center" width="250"><img src="docs/screenshots/18-ai-recognition-method.png?v=20261217" width="250" alt="本地 OCR / AI 识别"><br/>本地 OCR / AI 识别</td>
  </tr>
  <tr>
    <td align="center" width="250"><img src="docs/screenshots/16-add-agenda.png?v=20261217" width="250" alt="添加日程"><br/>添加日程</td>
    <td align="center" width="250"><img src="docs/screenshots/22-startup-page-setting.png?v=20261217" width="250" alt="打开后显示设置"><br/>启动页面设置</td>
    <td align="center" width="250"><img src="docs/screenshots/03-timetable-current.png?v=20261217" width="250" alt="当前时段课表"><br/>当前时段课表</td>
  </tr>
</table>

<p align="center">
  <img src="docs/screenshots/12-live-update-notification.png?v=20261217" width="560" alt="课程测试通知：任课教师、上课地点、时间">
</p>

<p align="center">课程通知：任课教师、上课地点与时间</p>

## 功能

- **教务系统导入**：内置 WebView 登录学校教务，打开课表结果页后识别当前页面。适配新版正方教务（zftal）表格与常见字段格式，结果可逐条核对、修改后导入。
- **图片识别**：从相册选图或使用示例图片。默认使用打包在 APK 内的 **ML Kit 中文 OCR**，离线运行；也可选择 **AI 识别**，填写兼容 OpenAI 的视觉模型服务商、模型和 API Key。
- **课表与课程**：周课表 / 今日双视图、周次切换、课程增删改与详情；节次默认 11 节（08:00–21:55），可调整 1–12 节及每节起止时间。
- **所有课程与考试时间**：在设置页点击顶部「课岛」卡片可进入全部课程列表；点击任一课程查看详情，并可添加、修改或清除考试时间。考试日期必填，开始 / 结束时间与考试地点选填。
- **今日手动日程**：创建学习、取快递、面试等日程；按提前提醒时间在开始前通知、开始时更新为进行中、结束时收起；支持 Android 16+ Live Updates。
- **提醒**：课程与日程共用提醒设置，支持高优先级闹钟、7 天滚动窗口、2 小时兜底重排、可选后台守护和「关闭提醒」动作。
- **Android 16+ Live Updates**：课程与日程通知都可请求系统提升为持续通知，使用原生倒计时 / 正计时；不支持时自动回退为普通通知。
- **启动与更新**：可设置打开课岛时进入「课表」或「今日」；每天首次打开课岛时自动检查一次更新，发现新版本会弹出提示，无更新或检查失败时静默。检查更新优先读取 GitCode 更新清单，GitCode 不可用时自动回退 GitHub Releases。APK 在课岛内直接下载，完成后调用系统安装器安装。
- **本地优先**：课表、日程、设置均保存在本机；不保存教务账号密码，不上传课表；AI 识别仅在你选择时把图片发送给你配置的服务商。

## 下载安装

- 下载：[GitCode Releases](https://gitcode.com/baibaijun/kedao-timetable/releases/tag/v1.9.2) · [GitHub Releases（备用）](https://github.com/bilibilibbj/kedao-timetable/releases/tag/v1.9.2)
- 源码：[GitCode](https://gitcode.com/baibaijun/kedao-timetable) · [GitHub](https://github.com/bilibilibbj/kedao-timetable)
- 当前版本：`1.9.2`（`versionCode 18`）
- 系统要求：Android 8.0 及以上（`minSdk 26`，`targetSdk 36`）
- 大小：约 43.8 MB
- APK SHA-256：`0D61A49F9C84A626015A7DD2B2D54D1E0D7B2BEB0E12E4B17B55A21D100376F0`

APK 使用 release 证书签名（证书 SHA-256：`F5:B0:7C:A3:84:86:0E:C1:81:F8:44:C3:4E:6C:63:EF:53:D4:78:80:64:B4:36:9B:42:0C:33:87:3D:BF:0C:98`）。同一证书的版本可直接覆盖升级；若设备上是其他证书签名的旧版，需先卸载。

## 从源码构建

需要 JDK 17、Android SDK Platform 36、Build-Tools 36.0.0；Gradle Wrapper 为 8.11.1。

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest   # 62 项单元测试
./gradlew :app:assembleRelease
```

- 源码构建默认不带 release keystore，release 会回退到 Debug 证书；要发布签名包，在根目录放置 `keystore.properties` 指向本地 keystore。keystore 与密码不在仓库中。
- 默认更新源：主源在 `gitcode.properties`（当前为 `baibaijun/kedao-timetable`），备用源在 `github.properties`（当前为 `bilibilibbj/kedao-timetable`）；也可在应用内「设置 → 关于」分别修改。GitCode 主源读取 `latest.json` 更新清单；该文件由 `tools/update_manifest.py` 生成，并上传到 GitCode 的 `update-manifest` Release。详细发布与更新流程见 [更新检查与发布](docs/GITHUB_UPDATES.md)。
- `local.properties` 与 `ANDROID_HOME` 需按本机 SDK 配置；依赖仓库使用阿里云 / 腾讯镜像。

## 已知限制

- **通知能力因系统而异**：只使用 Android 标准通知与 Live Updates；是否提升、状态栏/锁屏呈现由系统版本与厂商决定，不支持时回退为普通通知。没有推送服务端。
- **提醒依赖系统授权**：精准闹钟未允许时可能延迟；建议允许通知、精准闹钟、放行电池优化与自启动。后台守护默认关闭，开启后多一条低优先级静默通知。
- **手动日程范围**：不进入周课表；提醒与课程共用全局开关、提前分钟数和 Live Updates 授权，不能对单条日程单独关闭或自定义提前时间；没有冲突检测和历史日程管理页。
- **总节数上限 12**：默认 11 节模板不含第 13 节及以后的时间。
- **教务系统差异**：主要面向 HTML 表格形式的课表结果页；Canvas、跨域 iframe 或需要额外操作的页面可能无法自动识别，可改用手动添加或图片识别。
- **OCR / AI 可能出错**：识别结果需核对；AI 识别需自备 API Key、兼容 OpenAI 的视觉模型与额度，费用由服务商收取；API Key 保存在应用私有存储中，未额外加密。
- **不直接解析 PDF**：请先将 PDF 页面转为图片再识别。
- **旧数据不会自动重解析**：更早版本保存的不完整课程标题、教师或地点需重新导入或手动修改；地点为空时通知显示「未填写」。
- **明文 HTTP**：为兼容部分老旧教务站点，WebView 允许 HTTP；建议优先使用 HTTPS。
- **APK 体积**：离线 OCR 模型使 release APK 约 45.9 MB。
- **更新源可用性**：优先 GitCode，GitCode 不可用时自动回退 GitHub；两者都不可用或被网络阻断时无法检查更新。
- **应用内更新**：APK 下载到应用私有目录，下载期间需保持应用打开；安装时需允许课岛安装未知应用，最终由 Android 系统安装器校验签名并覆盖升级。
- **自动检查更新**：每天最多一次，在当天首次打开课岛时进行；只在新版本可用时提示，无更新或网络失败时静默。手动「检查更新」随时可用。

## 项目结构

```text
app/src/main/
├── assets/                 # 示例教务页、JS 表格提取脚本、示例课表图片
├── java/com/kedao/timetable/
│   ├── data/               # 模型、时间逻辑、本地 JSON 存储、示例数据
│   ├── parser/             # 教务 / OCR / AI 文本解析
│   ├── ocr/                # ML Kit 中文 OCR 与图片加载
│   ├── ai/                 # OpenAI 兼容视觉识别客户端
│   ├── edu/                # WebView JS 桥接与表格快照解析
│   ├── notify/             # 通知、Live Updates、闹钟调度、后台守护
│   ├── update/             # GitCode 更新清单 + GitHub Releases 备用检查
│   └── ui/                 # Material 3 界面、组件、页面与主题
└── res/                    # 图标、颜色、主题与字符串资源
tools/                      # 示例图片、图标与更新清单脚本
docs/                       # 截图与功能说明
app/src/test/               # JVM 单元测试
```

更多文档：[今日手动日程](docs/AGENDA.md) · [AI 识别](docs/AI_RECOGNITION.md) · [Android Live Updates](docs/ANDROID_LIVE_UPDATES.md) · [提醒与通知可靠性](docs/NOTIFICATION_RELIABILITY.md) · [更新检查与发布](docs/GITHUB_UPDATES.md)。

## 第三方与声明

- Jetpack Compose、Material 3、Navigation、Lifecycle、Coroutines。
- AndroidX Core 1.17.0：Android 16 Live Updates 的 promotion 兼容 API。
- Google ML Kit Text Recognition v2（Chinese），模型随应用打包。
- 界面图标来自 Google Material Symbols；授权见 [LICENSE_MaterialSymbols.txt](app/src/main/assets/LICENSE_MaterialSymbols.txt)。
- 通知可靠性设计参考了 [FunClass v2.1](https://github.com/my-fun-bit/FunClass/releases/tag/v2.1)（MIT License）；许可与说明见 [THIRD_PARTY_NOTICES.md](docs/THIRD_PARTY_NOTICES.md)。

## 许可证

本项目原创部分采用 **[MIT + NO CLAUDE License（MITNC-1.0）](LICENSE)**：对除 Anthropic, PBC 及其关联方以外的任何人，按 MIT 风格条款授予使用、复制、修改、合并、发布、分发、再许可和销售等权利；Anthropic, PBC 及其关联方、代表其行事的人员，以及其运营的爬虫、模型、训练/评测流程和内部研究模型不在授权范围内。完整条款与排除范围以 [LICENSE](LICENSE) 为准。

该许可证属于**源码可用（source-available）**许可，不是 OSI 开源许可证。第三方组件、参考项目与图标资源仍遵循各自许可证，详见 [THIRD_PARTY_NOTICES.md](docs/THIRD_PARTY_NOTICES.md)。

## 参考资料

- [Create live update notifications（Android Developers）](https://developer.android.com/develop/ui/views/notifications/live-update)
- [NotificationCompat.Builder（AndroidX）](https://developer.android.com/reference/androidx/core/app/NotificationCompat.Builder)
- [AlarmManager（Android Developers）](https://developer.android.com/reference/android/app/AlarmManager)
- [Time pickers（Compose Material 3）](https://developer.android.com/develop/ui/compose/components/time-pickers)
- [OpenAI Chat Completions API](https://platform.openai.com/docs/api-reference/chat)
