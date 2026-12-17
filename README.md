# 课岛 · 课程表

课岛是一款面向大学生的 Android 课程表应用：可以从学校教务系统读取课表，也可以用课表截图做端侧 OCR 识别，或按需使用自己配置的 AI 视觉模型识别；支持手动增删改、周次切换、上课提醒和「今日」手动日程；默认采用 11 节课的作息模板并可调整课程总节数；通知使用 Android 标准通知并支持 Android 16+ 的 Live Updates；并可通过 GitHub Releases 检查新版本。

项目使用 **Kotlin + Jetpack Compose + Material 3** 实现，界面默认采用青绿色岛屿主题，也支持跟随系统深色模式与 Android 12+ 动态取色。

> 通知只使用 Android 标准通知与 Android 16+ Live Updates，不包含任何厂商专属通知通道。是否提升由系统版本、系统授权和用户设置决定；不支持或不允许时会自动回退到普通通知，详见 [Android Live Updates 说明](docs/ANDROID_LIVE_UPDATES.md)。
>
> 当前 release APK 已使用本地 release keystore 签名；keystore 与密码保存在项目本地，不包含在源码包中，请自行备份。

## 界面预览

以下界面预览截图全部重拍自同一台真机：**Xiaomi 14（23127PN0CC，HyperOS 4.0.2.0，1200×2670）**，使用应用内置示例课表；「小组讨论」日程和课程测试通知是为演示提醒而创建/发送的演示数据。通知栏截图均已裁剪，**只保留课岛自己的通知**，不包含其他应用或系统通知。日期、时间、状态栏与系统通知样式以该真机实际显示为准；数据与截图均为演示用途。

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/02-timetable.png?v=20261217" width="250" alt="周课表"><br/>周课表</td>
    <td align="center"><img src="docs/screenshots/04-today.png?v=20261217" width="250" alt="今日与下一节"><br/>今日与下一节</td>
    <td align="center"><img src="docs/screenshots/05-course-detail.png?v=20261217" width="250" alt="课程详情"><br/>课程详情</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/10-edu-review.png?v=20261217" width="250" alt="教务识别结果"><br/>教务系统导入 · 核对</td>
    <td align="center"><img src="docs/screenshots/11-ocr-review.png?v=20261217" width="250" alt="图片识别结果"><br/>图片识别 · 核对</td>
    <td align="center"><img src="docs/screenshots/07-import-hub.png?v=20261217" width="250" alt="导入方式"><br/>三种导入方式</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/06-settings.png?v=20261217" width="250" alt="设置与学期作息"><br/>设置与学期作息</td>
    <td align="center"><img src="docs/screenshots/08-notification-diagnostics.png?v=20261217" width="250" alt="通知测试与诊断"><br/>通知测试与诊断</td>
    <td align="center"><img src="docs/screenshots/09-timetable-dark.png?v=20261217" width="250" alt="深色课表"><br/>深色模式</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/13-period-settings.png?v=20261217" width="250" alt="11 节作息与课程总节数"><br/>11 节作息与课程总节数</td>
    <td align="center"><img src="docs/screenshots/14-today-agenda.png?v=20261217" width="250" alt="今日日程与课程"><br/>今日手动日程</td>
    <td align="center"><img src="docs/screenshots/15-reminder-reliability.png?v=20261217" width="250" alt="提醒可靠性"><br/>电池优化与后台守护</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/20-time-picker.png?v=20261217" width="250" alt="Material 3 时钟时间选择"><br/>时钟/键盘时间选择</td>
    <td align="center"><img src="docs/screenshots/17-ai-settings.png?v=20261217" width="250" alt="AI 识别设置"><br/>AI 识别设置</td>
    <td align="center"><img src="docs/screenshots/18-ai-recognition-method.png?v=20261217" width="250" alt="本地 OCR / AI 识别"><br/>本地 OCR / AI 识别</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/21-agenda-reminder.png?v=20261217" width="360" alt="手动日程提醒通知"><br/>手动日程 · 开始前提醒</td>
    <td align="center"><img src="docs/screenshots/16-add-agenda.png?v=20261217" width="250" alt="添加日程与提醒提示"><br/>添加日程 · 提醒提示</td>
    <td align="center"><img src="docs/screenshots/22-startup-page-setting.png?v=20261217" width="250" alt="打开后显示页面设置"><br/>打开后显示 · 课表 / 今日</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/23-github-update-source.png?v=20261217" width="250" alt="GitHub 更新源设置"><br/>GitHub 更新源与检查更新</td>
    <td></td>
    <td></td>
  </tr>
</table>

真机上由 Android Live Updates 提升的课程测试通知（仅截取课岛通知卡片，已裁剪掉其他通知）：

<img src="docs/screenshots/12-live-update-notification.png?v=20261217" width="560" alt="Android Live Updates 测试通知">

展开通知会显示任课教师与上课地点（特写；地点未填写时显示「未填写」）：

<img src="docs/screenshots/19-notification-location.png?v=20261217" width="560" alt="通知显示上课地点">

其他截图：[空状态](docs/screenshots/01-empty.png) · [当前时段课表](docs/screenshots/03-timetable-current.png) · [添加日程表单](docs/screenshots/16-add-agenda.png) · [全部截图](docs/screenshots/)。

## 功能

### 教务系统导入

- 应用内置一个基于系统 `WebView` 的小型浏览器，不接管也不保存学校账号密码；登录、验证码和页面跳转都发生在 WebView 中。
- 打开「学生课表查询」结果页后点击「识别当前页面」，应用会注入本地 JS，递归读取**同源** `iframe` 和嵌套 `table`，再通过多组启发式规则解析星期、节次、周次、单双周、地点和教师。
- 针对 1.3.0 重点适配的**新版正方教务（zftal）**：页面单元格里的字段名前移自图标 tooltip，应用会按字段还原为多行（节/周、上课地点、教师、教学班组成、总学时、学分），不再把整门课拼成一条课程名；同一单元格里的多个 `.timetable_con` 会分别识别为不同课程；跨全部星期列且没有上课时间的「其它课程」页脚行会被跳过。
- 同时兼容导出/截图中的字段顺序 `课程 / 周次 / 地点 / 教师 / 教学班组成 / 选课备注 / 总学时 / 学分`：`/` 分隔、无分隔压缩成一行、或只有时间/节次的情况都有对应兜底；课程名末尾的 `★☆〇■◆` 类型标记会被去掉，`高等数学A（上）` 这类括号不会被误删。
- 识别结果会进入核对页，可逐条勾选、编辑或取消全选；导入时支持「追加到现有课表」或「替换当前课表」。
- 提供了内置的本地示例结果页，无需真实账号即可体验完整导入流程。
- 快捷入口包含海南师范大学的统一身份认证入口作为预设；其他学校可以直接粘贴自己的教务网址。

### 图片识别（本地 OCR / AI 识别）

- 从相册选择 PNG/JPG，或直接使用内置示例图片。
- 识别方式**默认是本地 OCR**：使用打包进 APK 的 **ML Kit 中文文字识别**，不依赖 Google Play 服务，图片不会上传。
- 也可以在图片识别页切换到 **AI 识别**：由你自己填写服务商地址、模型和 API Key，把图片发送到 OpenAI 兼容的视觉模型接口，直接得到结构化课程。不配置 AI 时该选项只显示配置提示，不影响本地 OCR。
- 识别后按星期表头、节次轴和时间轴重建课程，并推断周次；小尺寸图片会先做一次温和的放大处理。
- OCR 可能出现错字（例如把「高等数学」读成「高等教学」）。核对页会列出所有识别结果，并提示未识别到周次的课程；可以在导入前逐条修改。
- 识别结果中如出现「1-163」「3-12/3」这类 OCR 损坏的周次写法，应用会在 OCR 模式下按周次进行宽松还原；正常网页表格仍按严格规则解析。
- 如果截图所在学校的节次时间与课岛当前设置不一致，建议先在「设置 → 节次时间」中对齐；OCR 对只有时间轴、没有显式“第X节”标签的单元格依赖当前节次时间进行映射，否则可能漏读。
- 1.3.1 补充了对无字段标签、被 OCR 压成一行的正方单元格的解析：支持 `实验102 / 外语303 / 信息408-409【…】/ 体育馆【…】` 等带注释地点，也支持 `外语助教11` 这类带数字的教师名；课程名末尾的 `◆(),，` 等解析残片会被清理。

### AI 识别（可选）

- 设置页新增 **AI 识别** 配置：服务商地址（Base URL）、模型、API Key；配置随输入保存在本机应用私有存储中，API Key 可以显示/隐藏。
- AI 识别目前用于「上传课表图片」流程；教务网页导入继续使用本地表格提取，不走 AI。
- 服务商需兼容 OpenAI 的 `POST {Base URL}/chat/completions` 和 `choices[0].message.content` 响应；模型必须支持图片输入（视觉）。常见 Base URL 示例：`https://api.openai.com/v1`、`https://dashscope.aliyuncs.com/compatible-mode/v1`、`https://ark.cn-beijing.volces.com/api/v3`。
- 识别时会提示当前模型与服务商；如果尚未配置完整或地址无效，会提示并可直接跳转设置。只有选择 AI 识别并开始识别后才上传图片；本地 OCR 不联网。
- AI 返回的 JSON 支持多种字段写法：数字或 `周二`/`星期二`/英文星期，整数或 `3-4节`，整数数组或 `"3-5周,7-10周"` 字符串；缺周次会按总周数补齐并提示，坏条目跳过并在核对页说明。
- 详细配置、隐私说明、错误处理和兼容性见 [AI 识别说明](docs/AI_RECOGNITION.md)。

### 课表与课程管理

- 周课表 / 今日双视图：周课表按周展示全部课程，今日视图显示正在上课的课程、进度和倒计时、当天课程列表，以及当天和即将到来的手动日程。
- 周次导航：上一周 / 下一周、周次选择弹层、「回到本周」；当前周自动高亮。
- 课程支持新增、编辑、删除和详情查看；字段包含名称、教师、地点、星期、起止节、周次、颜色和备注。
- 学期设置：第 1 周周一、总周数、是否显示周末；节次作息默认 11 节（08:00 开始，21:55 结束），可在节次时间页于 1–12 节之间增减总节数，并逐节编辑起止时间。
- 节次总节数受已有课程保护：如果已有课程使用到第 N 节，就不能把总节数减到 N 以下，避免课程从课表中消失。
- 节次与日程的起止时间使用 Material 3 时钟对话框选择（24 小时制），右上角可切换到键盘输入；修改节次时会校验开始时间必须早于结束时间。
- 启动页面：在「设置 → 启动与外观 → 打开后显示」中可选择「课表」或「今日」；每次从桌面图标打开（冷启动或从后台重新打开）都会直接进入所选页面。点击通知进入时仍固定打开「今日」页。
- 主题：跟随系统 / 浅色 / 深色；Android 12+ 可选动态取色。
- 提醒设置：是否开启提醒、提前 5–60 分钟、是否启用系统实时更新、通知权限与精准闹钟入口，以及电池优化、自启动和后台守护入口。

### 今日手动日程

- 在「今日」页顶部或空状态中点击「添加日程」，可以创建与课程分离的本地日程；支持名称、日期、开始/结束时间、地点和备注。
- 新建日程默认使用当前时间向上取整的 30 分钟区间；深夜跨日时默认改为次日 09:00–10:00。新建时不能选择早于今天的日期。
- 今天及未来的日程会分别出现在「今日日程」和「即将到来」；点击日程可以修改或删除，删除带二次确认。
- 日程保存在本地，不进入周课表网格；会按设置中的「提前提醒」时间在开始前通知、开始时更新为进行中，结束时自动收起，并使用独立的「日程提醒」通知频道。
- 日程提醒与课程共用高优先级闹钟、7 天滚动窗口、2 小时兜底重排和「关闭提醒」动作；删除或修改日程会同步取消旧提醒并重排。日程不请求 Android Live Updates 提升，也不会覆盖当前课程通知。
- 详细行为见 [今日手动日程说明](docs/AGENDA.md)。

开始前会按「提前提醒」设置发送日程通知（测试场景）：

<img src="docs/screenshots/21-agenda-reminder.png?v=20261217" width="560" alt="手动日程提醒通知">

### 上课提醒

- 使用 `AlarmManager` 维护未来 7 天的滚动闹钟窗口，每 2 小时做一次后台兜底重排；开机、快速启动、应用更新、系统时间/时区/日期变化和精准闹钟授权变化后会自动重排。
- 课前提醒（默认提前 15 分钟）、上课提醒和下课取消均使用原生 Android 通知；课程结束闹钟会移除正在进行的通知。
- 支持 Android 13+ 通知运行时权限，以及 Android 12+ 的精准闹钟授权。未授权精准闹钟时会回退到非精确闹钟，提醒仍会发送，但可能被系统延迟。
- 点击通知会打开应用并直接进入「今日」页；通知上的「关闭提醒」只取消当前通知，不删除课程。
- 展开通知会显示「任课教师：…」「上课地点：…」和上课时间；地点为空时显示「未填写」，方便发现导入时缺失的地点。
- 提醒触发链路的详细可靠性设计见 [提醒与通知可靠性说明](docs/NOTIFICATION_RELIABILITY.md)。
- 设置中的「课程与日程提醒」开关和「提前提醒」分钟数同时作用于课程和手动日程；手动日程当前没有单独的提醒开关或提前时间。

### 通知可靠性与国产 ROM 适配

以下能力参考了 [FunClass v2.1](https://github.com/my-fun-bit/FunClass/releases/tag/v2.1)（MIT License）的提醒可靠性思路，并按课岛的数据结构和 Live Updates 实现进行了适配：

- 课前/上课/下课提醒优先使用高优先级的 `AlarmManager.setAlarmClock`；没有精准闹钟权限时自动回退到 `setExactAndAllowWhileIdle` / `setAndAllowWhileIdle`。
- 提醒接收器和开机重排接收器在广播处理期间持有 20 秒短时 `PARTIAL_WAKE_LOCK`，防止息屏时链式重排中断。
- 后台维护闹钟改为每 2 小时一次，取代原来的每日 00:05 维护；它继续延长 7 天提醒窗口。
- 设置中提供「电池优化」和「自启动 / 后台管理」快捷入口；可在电池优化白名单中放行课岛，或进入 ROM 的自启动管理页。
- 可选「后台常驻守护」默认关闭：仅在今天还有课程且接近第一节课时启用静默前台服务，解锁亮屏时补查闹钟，最后一节结束后自动停止。
- 应用新增了 `WAKE_LOCK`、`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE` 和 `VIBRATE` 权限；后台守护是唯一会额外显示静默通知的功能，且需用户显式开启。

### Android 16+ 系统实时更新（Live Updates）

- 在 Android 16+ 上，课程通知会请求系统把持续的课前/上课通知提升为 Live Updates；开启前显示倒计时、上课中显示正计时，下课自动取消。
- 使用 `POST_PROMOTED_NOTIFICATIONS` 和 `ongoing` 条件，调用 AndroidX Core 1.17.0 的 promotion 请求；只有系统返回允许时才启用提升，避免在未授权设备上产生不必要的持续通知。
- 课前/上课正文改为不随时间过期的“即将上课 / 正在上课”，具体剩余时间或已上课时间由系统原生 chronometer 更新。
- 通知附带「关闭提醒」动作，手动关闭后不删除课程；关闭动作不会影响 promotion 资格。
- 设置中提供“系统实时更新”开关和“实时更新授权”系统设置入口；低于 Android 16 的设备会显示该功能不可用。
- 标准 Android Live Updates 由系统决定实际展示（通知卡片、状态栏 chip、锁屏等）；不同 Android 版本和厂商实现可能存在差异。

### GitHub Releases 检查更新

- 打开 `设置 → 关于 → 检查更新`，应用请求公开仓库的 `GET https://api.github.com/repos/<owner>/<repo>/releases/latest`，读取最新正式 Release。
- 更新源有两种设置方式：在应用内 `设置 → 关于 → GitHub 更新源` 填写（仅当前设备生效），或在构建前把 `owner` / `repo` 写入根目录的 `github.properties`，让所有用户默认使用同一仓库。
- 应用把 Release 的 `tag_name`（推荐 `v1.7.1`）与当前 `versionName` 按数字版本比较；只有最新版本更高时显示「发现新版本」及更新说明，否则显示「已是最新版本」。
- 点击「下载 APK」会通过浏览器打开 Release 中第一个 `.apk` 附件；没有 APK 附件时按钮为「打开发布页」。更新说明较长时可在对话框内滚动，也可点击「在 GitHub 打开发布页」查看完整内容。
- 只支持公开仓库；不携带 Token，未认证 API 每小时 60 次（按出口 IP）；不自动下载、不自动安装，也不做静默校验。安装时仍由 Android 校验签名，覆盖升级必须使用同一把 release keystore。
- 上传仓库、配置更新源、发 Release、版本规则和排错步骤见 [上传 GitHub 与检查更新](docs/GITHUB_UPDATES.md)。

## 直接安装

- 发布包位于本工作区：`dist/kedao-timetable-1.7.0-release.apk`。
- 包名：`com.kedao.timetable`。
- 版本：`1.7.0`（`versionCode 10`）。
- 支持 Android 8.0 及以上（`minSdk 26`，`targetSdk 36`）。
- 大小：45,935,644 字节（约 43.8 MiB）。
- SHA-256：`5EC2AFECDA8EC90D74F4F40D14CDB48E2D142EF3380E0C365907D8D76ED333D4`。
- 该 release 包已使用本地 release 证书签名（`CN=Kedao, OU=Kedao, O=Kedao, L=Haikou, ST=Hainan, C=CN`）：
  - SHA-256：`F5:B0:7C:A3:84:86:0E:C1:81:F8:44:C3:4E:6C:63:EF:53:D4:78:80:64:B4:36:9B:42:0C:33:87:3D:BF:0C:98`
  - SHA-1：`AB:11:28:78:FC:9D:7A:A4:BD:FA:2E:61:D7:0B:9F:22:AA:05:D7:ED`
  - MD5：`EC:B0:72:D1:0E:49:24:D1:AA:FA:BD:6D:48:D5:0F:28`
- keystore 位于本工作区 `signing/kedao-release.jks`，别名 `kedao`，密码在项目根目录 `keystore.properties`；这两个位置都被 `.gitignore` 忽略，也不在源码包内。**请立即备份这两个文件；丢失后无法给已安装用户升级。**
- 若设备上已安装由其他证书签名的旧版本，需先卸载；同一签名证书下的升级会保留数据。

## 从源码构建

环境要求：

- JDK 17
- Android SDK Platform 36、Build-Tools 36.0.0
- Gradle 通过仓库自带 Wrapper 获取（8.11.1）
- `compileSdk 36`、`targetSdk 36`；AndroidX Core 1.17.0 用于提供 Android 16 Live Updates 的 promotion 兼容 API

```bash
# 在项目根目录
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleRelease
```

Windows 使用 `gradlew.bat`。仓库里没有提交 `local.properties`；如果未设置 `ANDROID_HOME`，请自行配置 SDK 路径。

依赖仓库在 `settings.gradle.kts` 和 `gradle-wrapper.properties` 中使用了阿里云 / 腾讯镜像；在海外网络环境中可按需替换为官方源。

### GitHub 更新源（可选）

编辑根目录的 `github.properties`，把公开仓库名写入 `owner` 和 `repo`，再重新构建 release，APK 就会默认使用该仓库检查更新：

```properties
owner=你的GitHub用户名
repo=kedao-timetable
```

当前仓库已把 `owner=bilibilibbj`、`repo=kedao-timetable` 写入 `github.properties`，因此 1.7.0 APK 默认检查这个仓库；应用内仍可在 `设置 → 关于 → GitHub 更新源` 临时覆盖。完整发布流程见 [上传 GitHub 与检查更新](docs/GITHUB_UPDATES.md)。

### 发布签名

仓库根目录的 `keystore.properties` 指向本地 keystore：

```properties
storeFile=signing/kedao-release.jks
storePassword=...
keyAlias=kedao
keyPassword=...
```

存在该文件时，`./gradlew :app:assembleRelease` 会自动使用 release 证书签名；没有该文件的源码构建会回退到 Debug 证书。keystore、密码和 `signing/` 均不包含在源码包 / git 中；请自行安全备份。

## 已验证内容

验证环境：Android 12（API 31）Google APIs x86_64 模拟器（1080×1920）和 Android 16.1（API 36.1）Google APIs x86_64 模拟器（1080×2400）。系统语言为英文，验证了应用内强制中文资源的效果。另在 Xiaomi 14 真机（23127PN0CC，HyperOS 4.0.2.0，1200×2670）上重拍全部界面预览，并复验 Live Updates、通知地点与日程提醒。

- 54 项 JVM 单元测试全部通过（`ScheduleLogicTest` 5 项、`ParserTest` 25 项、`LiveUpdatesTest` 2 项、`PeriodAndAgendaTest` 4 项、`AiCourseParserTest` 5 项、`AgendaReminderPlannerTest` 5 项、`StartupTabTest` 3 项、`UpdateCheckerTest` 5 项）。
- Debug 与 Release（R8 + 资源压缩）均构建成功；最终 1.7.0 release APK 已使用同一把 release 证书签名，并在 Android 16.1 上从 1.6.0 直接覆盖升级、启动和数据验证通过。
- 节次作息：默认 11 节（08:00–08:45 至 21:10–21:55）与旧版默认 12 节模板的升级迁移已生效；可在 1–12 节之间增减总节数，增加到 12 节时出现 22:00–22:45 的第 12 节；已有课程使用到第 10 节时，无法把总节数减到 9 节，提示会说明原因。
- 今日手动日程：创建、必填校验、默认时间（当前时间后一个 30 分钟区间）、时间选择、修改、删除确认和持久化均已验证；示例日程「小组讨论」在重启后仍显示在今日。
- 提醒可靠性：在 Android 16.1 上验证了精准闹钟未允许时的回退、授权后 `AlarmManager.setAlarmClock` 的高优先级闹钟条目、2 小时兜底重排、后台守护前台服务的启动与下课停止、电池优化放行入口，以及「关闭提醒」动作。
- Android 16.1 上的 Live Updates：系统返回允许后，测试通知被系统标记为 `ONGOING_EVENT|PROMOTED_ONGOING`；1.5.0 release 的课程测试通知仍保留 promotion 标记。关闭应用内“系统实时更新”后，通知标记恢复为 0。
- Android 12 回退：设置中实时更新显示为不可用；测试通知正常发送且 `flags=0`，后台守护服务可以启动，未出现 `NoClassDefFoundError`/`NoSuchMethodError` 或崩溃。
- 教务示例页导入：1.2.0 release 上内置示例页识别出 18 门课程；1.3.0 对表格解析的改动由单元测试和真实页面集成验证覆盖。
- 正方教务页面：用导出的「个人课表查询」HTML 做页面提取脚本 + 本地解析的集成验证，得到 20 门课程、0 条警告；课程名、周次、地点、教师均正确，页脚「其它课程」没有混入。
- 示例图片 OCR：1.3.0 构建上本地 OCR 仍识别出 14 门课程（含“节次由位置推断”的提示）；示例课程名中的个别 OCR 错字属于正常现象，可在核对页修改。
- 通知地点：1.3.1 在 Android 16.1 上发送测试通知后，`dumpsys notification` 的 `android.text` 为 `即将上课 · 时间 · 教A-101`，`android.bigText` 包含 `任课教师：张明`、`上课地点：教A-101`、`即将上课 · 时间`；当前真机通知特写见 [19-notification-location.png](docs/screenshots/19-notification-location.png)。
- 时间选择：1.4.0 在 Android 16.1 上验证了节次时间行的开始/结束时间按钮、Material 3 时钟对话框、键盘切换、取消/确定以及“开始时间必须早于结束时间”的校验；截图见 [20-time-picker.png](docs/screenshots/20-time-picker.png)。
- 手动日程提醒（1.5.0，无课程、仅有日程的模拟器历史验证）：仅保存一条 04:30–05:30 的测试日程后，`dumpsys alarm` 出现 04:15（提前 15 分钟）、04:30、05:30 三个日程闹钟；04:15 收到「还有 15 分钟」通知，04:30 更新为 ongoing 的「正在进行」通知，05:30 通知自动消失且活动日程通知集合清空。通知频道为 `agenda_reminders_v1`，`android.title=Reminder test`、`android.text` 分别包含提前分钟数/时间与「日程开始」。
- 真机界面与通知（1.7.0，Xiaomi 14 / HyperOS 4.0.2.0）：全部 23 张界面预览统一改为真机重拍；发送课程测试通知后系统 flags 为 `ONGOING_EVENT|PROMOTED_ONGOING`，真机通知显示「任课教师：张明」「上课地点：教A-101」；保存 13:30–14:30 的「小组讨论」日程后，13:15 收到「还有 10 分钟」的日程提醒（`android.text=10 分钟后开始 · 13:30 – 14:30`）。两条通知截图都只截取课岛自己的通知卡片，不含系统通知或其他应用通知；截图见 [12-live-update-notification.png](docs/screenshots/12-live-update-notification.png) 与 [21-agenda-reminder.png](docs/screenshots/21-agenda-reminder.png)。
- 启动页面（1.6.0）：首次升级沿用默认值「课表」；在设置 → 启动与外观 → 打开后显示中选「今日」后，强制停止并重新启动会直接进入「今日」页；停在设置页时按 Home 再从桌面图标重新打开，也会进入「今日」页；切回「课表」后冷启动与桌面重开都回到周课表。`startupTab` 写入设置的 JSON 持久化；携带 `kedao_open_tab=today` 的通知意图在冷启动和运行中均优先打开「今日」，验证了通知入口不受启动页面设置影响。截图见 [22-startup-page-setting.png](docs/screenshots/22-startup-page-setting.png)。
- GitHub 更新检查（1.7.0）：在 Android 16.1 设置中填写公开测试仓库 `2dust/v2rayNG` 后，真实请求 GitHub API，发现最新正式版本 2.3.15（当前 1.7.0），正确展示版本号、发布日期、更新说明与「下载 APK / 在 GitHub 打开发布页」；点击「下载 APK」后 Chrome 打开的地址为 `https://github.com/2dust/v2rayNG/releases/download/2.3.15/v2rayNG_2.3.15-fdroid_arm64-v8a.apk`。未设置更新源时会先弹出配置弹窗，保存后 `githubRepo` 持久化并在之后直接检查。
- 移除厂商专属通知：1.4.0 的 `dumpsys notification` 不再包含 `miui.focus.*` 扩展，通知仅使用 Android 标准构建；测试通知仍为 `ONGOING_EVENT|PROMOTED_ONGOING`。
- AI 识别：在 Android 16.1 上用本地 mock 的 OpenAI 兼容服务验证了配置保存、本地 OCR / AI 模式切换、`POST /v1/chat/completions` 请求、Bearer Key、base64 图片、课程 JSON 解析、周次/星期/节次规范化，以及 3 门课程的核对页展示。
- 手动新增课程、周次选择、日期选择、节次时间编辑、删除确认、清空课程等流程已手工验证。
- 通知测试（Debug 与 Release 构建）：验证了课前 10 分钟倒计时测试通知、普通通知展示、通知点击后跳转到「今日」页，以及标准 Live Updates 的 promotion 请求和原生计时器。
- 标准 Live Updates 在系统界面上的具体视觉（状态栏 chip、锁屏、AOD）因系统/厂商而异；本次确认了系统 promotion 标记、普通通知/抬头展示和原生计时器，未遍历所有厂商表面。

## 已知限制

- **只使用 Android 标准通知**：本版本不包含任何厂商专属通知通道或超级岛协议；在支持 Android 16+ Live Updates 的设备上由系统决定是否提升，其他设备保持普通通知。
- **Android Live Updates 的系统展示因系统/厂商而异**：本次在 Android 16.1 模拟器上确认了系统 promotion 标记与倒计时；Android 16.0 基础版本、各厂商皮肤以及锁屏/AOD 等表面未全部覆盖。系统未提供或用户未允许时，应用会自动退化为普通通知。具体权限、状态栏/锁屏呈现和系统设置名称以设备为准，详见 [Android Live Updates 说明](docs/ANDROID_LIVE_UPDATES.md)。
- **没有推送服务端**：当前只实现了本地通知与闹钟方式，没有接入任何推送服务端下发。
- **FunClass 参考范围**：1.2.0 起主要参考了 FunClass v2.1 的高优先级闹钟、唤醒锁、两小时兜底、电池/自启动入口、后台守护和通知关闭动作；课岛没有引入自动勿扰（课岛本身不提供该功能），也没有复制 FunClass 的完整 UI 或数据模型。
- **提醒可靠性仍受系统约束**：高优先级 `setAlarmClock` 要求用户允许「精准闹钟」；未允许时会回退到普通精确/非精确闹钟，仍可能被延迟。电池优化与自启动页面是否存在、后台守护能否长期存活取决于 ROM；后台守护是可选功能，开启后会多一条低优先级静默通知。
- **手动日程的当前边界**：日程不显示在周课表网格；提醒使用全局「课程与日程提醒」开关和提前分钟数，没有单条日程独立的提醒开关/提前时间；本版本没有「全部日程/历史日程」管理页，日期早于今天的日程不会出现在今日或即将到来中，也没有活动冲突检测。
- **课程总节数上限为 12**：默认 11 节模板没有第 13 节及以后的默认时间。
- **教务系统差异**：网页导入面向 HTML 表格结果页；1.3.0 对正方（zftal）表格和「课程/周次/地点/教师/…」字段格式做了适配，但 Canvas 绘制、跨域 iframe、需要额外交互或强依赖特定页面结构的教务系统仍可能无法自动识别，此时可以手动添加或改用图片识别。
- **OCR 不是百分之百准确**：识别结果需要核对，尤其是课程名、地点和周次。
- **AI 识别取决于服务商和模型**：只支持 OpenAI 兼容的 `/chat/completions` 视觉接口，不提供内置模型或额度；需要自备 API Key 并自行承担服务商费用。图片、提示词和 API Key 会发送到你配置的服务商；API Key 存在应用私有 SharedPreferences 中，当前未单独做加密。模型可能漏课或读错，结果仍以核对页为准。
- **不直接解析 PDF**：可以把 PDF 页面渲染为图片/截图后使用本地 OCR 或 AI 识别；课岛不直接读取 PDF 文件。
- **旧数据不会自动重新解析**：1.3.0 起的导入修复只影响之后重新导入的课程。旧版本已经存下来的课程标题、教师或地点如果残缺（例如标题里带 `◆(),，`、地点为空），需要重新导入，或打开课程详情手动修改；地点为空时通知会显示「未填写」。
- **系统限制**：部分厂商的省电策略可能延迟或拦截闹钟；需要通知权限、精确闹钟权限，建议放行电池优化并允许自启动/后台运行；`后台常驻守护` 可作为额外保护，但不能保证不被系统清理。
- **明文 HTTP**：为了兼容部分老旧教务站点，应用允许 WebView 访问 HTTP 地址；建议只在可信校园网络中使用，并优先使用 HTTPS。AI 识别也建议使用 HTTPS 的服务商地址。
- **APK 体积**：为离线 OCR 打包了中文识别模型，release APK 约 45.9 MB。
- **目标 SDK**：1.7.0 的 `targetSdk` 为 36；Android 16 的部分系统行为变化（如更严格的后台/通知策略）仍可能因厂商实现而异。

## 项目结构

```text
app/src/main/
├── assets/                 # 示例教务页、JS 表格提取脚本、示例课表图片
├── java/com/kedao/timetable/
│   ├── data/               # 课程模型、时间逻辑、本地 JSON 存储、示例数据
│   ├── parser/             # 教务表格解析、OCR 文本解析、AI 结果解析、字段与周次规则
│   ├── ocr/                # ML Kit 中文 OCR 与图片加载
│   ├── ai/                 # OpenAI 兼容视觉识别客户端（图片编码、HTTP、错误处理）
│   ├── edu/                # WebView JS 桥接与表格快照解析
│   ├── notify/             # Android 标准通知、Live Updates、闹钟调度、唤醒锁、后台守护与设备可靠性入口
│   ├── update/             # GitHub Releases 更新检查（仓库解析、HTTP、版本比较、APK 资产选择）
│   └── ui/                 # Material 3 界面、组件、各页面与主题
└── res/                    # 图标、颜色、主题与字符串资源
tools/                      # 示例图片与 Material Symbols 图标生成脚本
docs/                       # 截图、Live Updates、提醒可靠性、手动日程、AI 识别与 GitHub 发布说明
app/src/test/               # 解析、AI 结果解析、时间/启动页、节次/日程、提醒策略与更新检查单元测试
```

## 第三方与声明

- Jetpack Compose、Material 3、Navigation、Lifecycle、Coroutines。
- AndroidX Core 1.17.0：提供 Android 16 Live Updates 的兼容 promotion API。
- Google ML Kit Text Recognition v2（Chinese），模型随应用打包。
- `org.json:json`：仅 JVM 单元测试使用，不随 APK 分发；运行时使用 Android 内置的 `org.json`。
- 界面图标来自 Google Material Symbols；授权文件见 [LICENSE_MaterialSymbols.txt](app/src/main/assets/LICENSE_MaterialSymbols.txt)。
- 通知可靠性设计参考了 [FunClass v2.1](https://github.com/my-fun-bit/FunClass/releases/tag/v2.1)（MIT License）；完整说明与许可文本见 [THIRD_PARTY_NOTICES.md](docs/THIRD_PARTY_NOTICES.md)。

## 参考资料

- [Create live update notifications（Android Developers）](https://developer.android.com/develop/ui/views/notifications/live-update)
- [NotificationCompat.Builder（AndroidX）](https://developer.android.com/reference/androidx/core/app/NotificationCompat.Builder)
- [AndroidX Core 1.17.0 release notes](https://developer.android.com/jetpack/androidx/releases/core)
- [Progress-centric notifications（Android 16）](https://developer.android.com/about/versions/16/features/progress-centric-notifications)
- [AlarmManager（Android Developers）](https://developer.android.com/reference/android/app/AlarmManager)
- [前台服务类型（Android Developers）](https://developer.android.com/develop/background-work/services/fgs/service-types)
- [FunClass v2.1（通知可靠性参考）](https://github.com/my-fun-bit/FunClass/releases/tag/v2.1)
- [OpenAI Chat Completions API（AI 识别兼容的请求格式）](https://platform.openai.com/docs/api-reference/chat)
- [Time pickers（Compose Material 3）](https://developer.android.com/develop/ui/compose/components/time-pickers)
