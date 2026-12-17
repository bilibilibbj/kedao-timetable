# Android 16+ Live Updates 说明

课岛使用 Android 16+ 标准 **Live Updates** 通知路径；在系统未提供或用户未允许 Live Updates 时，会自动退化为普通 Android 通知。项目不包含任何厂商专属通知通道。

手动日程的提醒同样接入这套 Live Updates 路径：使用独立的「日程提醒」频道，在系统允许且设置开启时请求提升，不会覆盖当前课程通知。

> Android 的 Live Updates 不是所有厂商统一外观的“岛”：它是系统对持续通知的 promotion 机制，实际卡片、状态栏 chip、锁屏和 AOD 的展示由系统版本与厂商决定。

## 1. 为什么采用这条路径

- 不依赖厂商开发者平台、专属 AppID、场景审核或设备白名单。
- Android 16 的通知 promotion API 面向“正在进行、用户发起、对时间敏感且有明确结束”的活动；课程提醒从课前倒计时到上课中、再到下课取消，符合这个生命周期。
- 应用仍然只发送普通通知，由系统决定是否把它提升为 Live Updates，因此不会破坏旧版本 Android 的基础提醒体验。

## 2. 实现

| 位置 | 作用 |
| --- | --- |
| `notify/LiveUpdates.kt` | 探测 Android 16+ promotion 能力、系统/用户是否允许，提供纯策略函数和系统设置入口 |
| `notify/CourseNotifier.kt` | 为课程通知设置 ongoing、promotion 请求、短状态文案和原生计时器 |
| `notify/AgendaEventNotifier.kt` | 手动日程的即将开始/正在进行通知、关闭动作、独立频道与 Live Updates 请求 |
| `data/Models.kt`、`TimetableStore.kt` | 持久化 `liveUpdatesEnabled` 应用开关 |
| `ui/screens/SettingsScreen.kt` | “系统实时更新”开关、“实时更新授权”行与系统设置入口 |
| `ui/screens/NotificationDiagnosticsScreen.kt` | 通知测试与诊断、权限状态、实时更新开关、测试通知与说明 |
| `AndroidManifest.xml` | 声明 `android.permission.POST_PROMOTED_NOTIFICATIONS` |
| `app/build.gradle.kts` | `compileSdk 36`、`targetSdk 36`、AndroidX Core `1.17.0` |

### 2.1 通知构造

当 Android 版本、应用开关和系统授权都满足时，课程通知会：

- 设置 `ongoing`（Live Updates 的资格条件之一）。
- 使用 `NotificationCompat.Builder#setRequestPromotedOngoing(true)` 请求 promotion。
- 使用允许的 `BigTextStyle`，同时保留 `contentTitle`。
- 设置 `setShortCriticalText("即将上课"/"正在上课")`。
- 使用系统原生 chronometer：
  - 课前：`setUsesChronometer(true)`、`setChronometerCountDown(true)`，倒计时到上课时间。
  - 上课中：`setUsesChronometer(true)`、`setChronometerCountDown(false)`，从上课时间开始正计时。
- 在课前/上课中阶段切换时复用同一个通知 ID；下课闹钟取消它。
- 通知附带「关闭提醒」动作，只取消当前通知、不删除课程；该动作不会影响 promotion 资格。
- 手动日程的提醒由 `AgendaEventNotifier` 单独发布并使用同一套 promotion 策略：开始前通知请求提升后使用系统原生倒计时，开始后切换为正计时；结束闹钟取消。不满足条件时仍为普通通知。

Android 16 的 `setRequestPromotedOngoing` 和 `setShortCriticalText` 兼容方法由 AndroidX Core `1.17.0` 提供，AndroidX 的 minCompileSdk 为 36，因此项目将 compile/target SDK 提升到了 36。

为了避免文案与原生计时器冲突，Live Update 模式下课前正文使用“即将上课”而不是固定的“N 分钟后”，具体剩余时间由系统计时器显示。关闭应用开关或系统未允许时，文案仍保留原来的“还有 N 分钟”。

### 2.2 Manifest

```xml
<uses-permission android:name="android.permission.POST_PROMOTED_NOTIFICATIONS" />
```

这是一个非运行时权限，安装时授予；用户可以在系统设置中关闭某个应用的 Live Updates。应用内提供“实时更新授权”入口，点击后打开系统设置。没有额外弹出运行时权限对话框。

### 2.3 系统授权检查

```kotlin
NotificationManager.canPostPromotedNotifications()
```

应用只有在系统返回允许、应用内开关开启且版本为 Android 16+ 时，才把基础通知标记为持续通知并请求 promotion。否则保持普通通知的行为，避免把课前通知变成无法划掉的持续通知。

## 3. 用户控制

在 `设置 → 上课提醒` 中：

- **课程与日程提醒**：总开关，控制课程和手动日程的全部提醒；关闭后课程闹钟、日程闹钟和当前通知都会取消。
- **提前提醒**：设置提前分钟数，同时作用于课程和手动日程。
- **系统实时更新**：控制课程与日程通知是否请求 Android Live Updates。低于 Android 16 的设备上该开关显示为不可用。
- **实时更新授权**：显示系统是否允许课岛使用 Live Updates，点击打开系统设置（不可用时回退到应用通知设置或系统应用详情）。
- **通知测试与诊断**：显示 Android Live Updates、系统授权、应用开关、通知权限和精准闹钟状态，并可发送一条 10 分钟倒计时测试通知。

提醒触发本身的可靠性（高优先级闹钟、唤醒锁、两小时兜底、后台守护和电池优化入口）见 [提醒与通知可靠性说明](NOTIFICATION_RELIABILITY.md)。

## 4. 已验证结果

验证设备为 Android 16.1（API 36.1）Google APIs x86_64 模拟器，1080×2400；以及 Android 12（API 31）模拟器用于旧系统回退测试。

### Android 16.1 模拟器

- `canPostPromotedNotifications()`：返回 `true`。
- 应用内「实时更新授权」显示「已允许」。
- 发送测试通知后，`adb shell dumpsys notification --noredact` 中：
  - `flags=ONGOING_EVENT|PROMOTED_ONGOING`
  - extras 包含 `android.requestPromotedOngoing=Boolean (true)`
  - 抬头显示“课岛 · 距上课 · 09:57”，倒计时随时间递减。
- 关闭应用内「系统实时更新」后发送同一测试通知：
  - `flags=0`
  - 不再请求 promotion，回退为标准通知，正文仍是静态“N 分钟后上课”。
- Release（R8 + 资源压缩）构建也在 Android 16.1 上重现了 `PROMOTED_ONGOING`；1.3.1–1.7.0 release 的课程测试通知仍带有 `PROMOTED_ONGOING`。
- 自 1.8.0 起，手动日程通知复用同一套 `LiveUpdates.shouldRequestPromotion` 判定与 promotion builder 字段；本次 1.8.0 构建通过编译和单元测试，日程通知的运行时 promotion 标记未在真机或模拟器上复验。

### Android 12 模拟器

- 应用正常启动，设置中「系统实时更新」显示为不可用。
- 「通知增强诊断与测试」正常打开，Android Live Updates 区域显示“需要 Android 16 及以上”。
- 发送测试通知成功，`flags=0`，没有 `NoClassDefFoundError`、`NoSuchMethodError` 或崩溃。
- 旧版本 release 下更新后的教务示例页导入（18 门课程）也通过。

### 未验证

- Android 16.0 基础版本上的 promotion 行为（本次仅在 36.1 上验证）。
- 具体厂商（小米、三星、OPPO 等）对标准 Android Live Updates 的最终视觉呈现。
- Android 16+ 真机和锁屏/AOD 的完整展示。

## 5. 局限与注意事项

- 标准 Live Updates 的实际视觉（状态栏 chip、锁屏、AOD、通知卡片）由 Android 系统和厂商实现决定，不是应用可以完全控制的固定样式。
- 系统可能需要用户显式允许该应用的 Live Updates；官方文档要求先调用 `canPostPromotedNotifications()`，应用已按此实现。
- 通知仍需 Android 13+ 的运行时通知权限。
- 倒计时/正计时不使用轮询刷新；使用系统原生 chronometer，正文只在阶段切换（课前 → 上课中 → 结束）时更新。1.2.0 的可选「后台常驻守护」前台服务只用于提升提醒触发可靠性，不驱动每秒刷新。
- 基础 Android 16 与 Android 16 QPR/厂商版本对 promotion 的支持可能不同；以 `canPostPromotedNotifications()` 和系统设置页面为准。
- 应用不接入任何推送通道，不依赖任何服务器。Live Updates 仍由本地的闹钟触发通知。

## 6. 参考

- [Create live update notifications — Android Developers](https://developer.android.com/develop/ui/views/notifications/live-update)
- [NotificationCompat.Builder — AndroidX](https://developer.android.com/reference/androidx/core/app/NotificationCompat.Builder)
- [AndroidX Core release notes（1.17.0）](https://developer.android.com/jetpack/androidx/releases/core)
- [Progress-centric notifications — Android 16](https://developer.android.com/about/versions/16/features/progress-centric-notifications)
- [Notification.ProgressStyle](https://developer.android.com/reference/android/app/Notification.ProgressStyle)
