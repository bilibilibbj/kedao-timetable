# 提醒与通知可靠性

版本 1.2.0 的提醒链路参考了 [FunClass v2.1](https://github.com/my-fun-bit/FunClass/releases/tag/v2.1) 的实现思路（MIT License，详见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)）。目标不是改变“课前提醒 / 上课中 / 下课取消”的提醒语义，而是让本地闹钟在息屏、后台冻结和省电策略下更可靠地执行。1.5.0 起，手动日程也接入同一套闹钟、重排与后台守护链路。

## 1. 触发链路

### 1.1 高优先级系统闹钟（`setAlarmClock`）

- 课程与手动日程的开始前、开始、结束提醒都优先通过 `AlarmManager.setAlarmClock(AlarmClockInfo, PendingIntent)` 调度。
- `AlarmClockInfo` 带一个打开「今日」页的 `showIntent`，系统在状态栏/时钟界面可以看到接下来的提醒。
- 该路径需要「精准闹钟」权限。没有授权时，`setAlarmClock` 失败或抛异常会自动回退到 `setExactAndAllowWhileIdle`，再回退到 `setAndAllowWhileIdle`。
- 因此“精准闹钟”仍是一个需要用户在设置中放行的权限：未放行时提醒仍会发送，但高优先级闹钟通道不可用，系统可能延迟触发。

### 1.2 短时唤醒锁

- `ReminderReceiver` 和 `BootReceiver` 在处理提醒/重排期间获取 20 秒的 `PARTIAL_WAKE_LOCK`，处理结束后在 `finally` 中释放。
- 清单中声明了 `WAKE_LOCK` 权限。
- 主要目的是避免息屏冷启动或后台广播处理到一半时 CPU 休眠，导致通知下发或后续闹钟重排中断。

### 1.3 两小时后台兜底

- 每天 00:05 的维护闹钟已改为每 2 小时一次的滚动兜底：由 `AlarmManager.setAndAllowWhileIdle` 调度，触发后调用 `ReminderScheduler.reschedule` 重排未来 7 天的课程与日程提醒窗口并安排下一次兜底。
- 开机、快速启动、应用更新、系统时间/时区/日期改变，以及精准闹钟权限改变都会触发重排。
- 这个兜底是 AlarmManager 链，不是 WorkManager；它不依赖应用进程常驻。

### 1.4 电池优化与自启动入口

`设置 → 提醒可靠性` 提供两个系统设置快捷入口：

- **电池优化**：如果课岛尚未在电池优化白名单中，会尝试打开系统的“始终允许后台运行”确认框；用户允许后状态变为“已放行”。如果直接请求不可用，则回退到电池优化列表或应用详情。
- **自启动 / 后台管理**：尝试打开 ColorOS/OPPO、HyperOS/MIUI、OriginOS/vivo、EMUI/Honor 等常见 ROM 的自启动管理页；不存在该页面时回退到应用详情。

这两个入口只能把用户送到正确的系统页面，不能代替用户授予权限；`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` 权限已声明。

### 1.5 可选的后台常驻守护

`设置 → 提醒可靠性 → 后台常驻守护` 是默认关闭的可选项：

- 开启后，如果今天还有未结束的课程或日程，并且已经进入当天第一项开始前 30 分钟的时间窗，会启动一个极简静默前台服务。
- 服务使用 `specialUse` 前台服务类型和一个 `IMPORTANCE_MIN` 静默通知，不播放声音、不震动。
- 解锁亮屏时会重新校验闹钟窗口；今日最后一项结束后自动停止，夜间不常驻。
- 今日没有课程和日程、只剩已结束项、或关闭提醒/守护开关时，不会启动或会自动停止。
- 关闭后，应用仍完全依赖系统闹钟；开启它只是进一步降低国产 ROM 后台清理造成漏提醒的概率。

后台守护通知的示例文字为「今日还有 N 项安排，最后一项 HH:mm 结束」；该通知可在通知栏中关闭守护，但不会改变提醒开关本身。

## 2. 通知交互

- 课程通知和日程通知都带有「关闭提醒」动作。点击后只删除当前通知，不会删除课程/日程，也不会取消未来的闹钟。
- 1.3.1 起，展开通知会显示「任课教师：…」「上课地点：…」和上课时间；地点为空时显示「未填写」，方便发现导入时缺失的地点。折叠状态的主文案也会在已知地点时追加 ` · 地点`。
- 课前/上课中/下课的语义保持不变；Android 16+ Live Updates 仍然独立启用，关闭动作不会影响 promotion 资格。
- 手动日程使用独立的「日程提醒」通知频道，展示即将开始、正在进行以及地点/备注；结束闹钟会自动取消。自 1.8.0 起，日程通知与课程使用同一套 Live Updates 判定：在 Android 16+、系统允许且应用开关开启时请求提升，开始前使用系统倒计时、开始后使用正计时；不满足条件时保持普通通知，也不会覆盖课程通知。
- 测试通知同样带关闭动作，20 分钟后自动超时。

## 3. 已验证结果

验证设备：Android 16.1（API 36.1）Google APIs x86_64 模拟器与 Android 12（API 31）Google APIs x86_64 模拟器。提醒可靠性链路在 1.2.0 release 上验证；1.3.1 增加通知内上课地点展示并复验 Live Updates；1.5.0 增加手动日程提醒并端到端验证。

### Android 16.1（API 36.1）

- **精准闹钟未允许时**：`dumpsys alarm` 中的课岛提醒呈现为非精确窗口；这是预期的回退路径。
- **通过系统授权精准闹钟后**：重排后的提醒在 `dumpsys alarm` 中显示 `window=0`、`exactAllowReason=permission`，并带有 `Alarm clock: triggerTime=... showIntent=PendingIntent{... com.kedao.timetable startActivity}`。
- **后台守护**：在今日仍有 2 节课时开启，`dumpsys activity services` 显示 `ReminderGuardService` 以 `specialUse` 前台类型运行；通知 ID 为 4201、静默、`IMPORTANCE_MIN`。把系统时间调到当天最后一节课结束之后，`TIME_SET` 触发重排，服务和守护通知均自动停止。
- **电池优化**：点击「电池优化」弹出系统确认框；选择 Allow 后，设置页状态从“未放行”变为“已放行”，`dumpsys deviceidle whitelist` 包含 `com.kedao.timetable`。
- **关闭动作**：在通知栏点击「关闭提醒」后，通知 ID 4101 消失。
- **Live Updates**：带关闭动作的 release 通知仍被系统标记为 `ONGOING_EVENT|PROMOTED_ONGOING`，extras 保留 promotion 请求。
- **通知地点（1.3.1）**：测试通知的 `android.text` 为 `即将上课 · 时间 · 教A-101`，`android.bigText` 包含 `任课教师：张明`、`上课地点：教A-101`、`即将上课 · 时间`；当前 1.7.0 真机通知特写见 [19-notification-location.png](screenshots/19-notification-location.png)（只包含课岛通知）。
- **日程提醒（1.5.0，无课程、仅一条 04:30–05:30 日程）**：
  - 保存后 `dumpsys alarm` 出现 04:15（提前 15 分钟）、04:30、05:30 三个闹钟；未授权精准闹钟时首个闹钟出现了约 1 分钟窗口，授权后显示 `window=0 exactAllowReason=permission`。
  - 04:15 发出「还有 15 分钟」标准通知：`channel=agenda_reminders_v1`、`android.title=Reminder test`、`android.text=15 分钟后开始 · 04:30 – 05:30`、`flags=0`。
  - 04:30 更新为 `flags=ONGOING_EVENT|ONLY_ALERT_ONCE` 的持续通知，`android.text=日程开始 · 04:30 – 05:30`，`android.subText=正在进行`。
  - 05:30 通知自动取消，`active_keys` 集合清空；1.5.0 当时该通知没有 promotion 标记（1.8.0 起日程通知已接入 Live Updates）。

### Xiaomi 14 真机（HyperOS 4.0.2.0，1.7.0）

- 课程测试通知被系统标记为 `ONGOING_EVENT|PROMOTED_ONGOING`，通知栏显示任课教师、上课地点与上课时间；截图只截取课岛通知卡片，不含系统通知或其他应用通知（见 [12-live-update-notification.png](screenshots/12-live-update-notification.png)、[19-notification-location.png](screenshots/19-notification-location.png)）。
- 13:30–14:30 的「小组讨论」日程在 13:15 发出提前提醒：`android.title=小组讨论`、`android.text=10 分钟后开始 · 13:30 – 14:30`；截图见 [21-agenda-reminder.png](screenshots/21-agenda-reminder.png)（仅截取课岛通知卡片）。

### Android 12（API 31）

- 最终 release APK 安装、启动正常，未出现 `NoClassDefFoundError`、`NoSuchMethodError` 或崩溃。
- 测试通知正常下发，`flags=0`，不请求 Live Updates promotion。
- 演示课表加载后开启后台守护，`ReminderGuardService` 正常启动并显示静默通知。
- 更新后的示例教务页（11 节时间）识别出 18 门课程。

### 未覆盖

- 未在真实 HyperOS/ColorOS/OriginOS 等手机上进行后台杀进程长测。
- 不包含自动勿扰（课岛目前没有勿扰功能），也没有推送服务端。
- 电池优化与自启动页面是否存在、名称和跳转结果由设备 ROM 决定；模拟器无法验证具体厂商页面。

## 4. 相关代码

| 文件 | 作用 |
| --- | --- |
| `notify/ReminderScheduler.kt` | 课程与日程的 7 天滚动窗口、高优先级闹钟回退、2 小时兜底、后台守护启停 |
| `notify/ReminderReceiver.kt` | 处理课程/日程提醒、维护、关闭提醒动作并调用守护同步 |
| `notify/BootReceiver.kt` | 开机/更新/时间变化后的重排 |
| `notify/WakeLockSupport.kt` | 广播处理期间的短时唤醒锁 |
| `notify/DeviceReliability.kt` | 电池优化、自启动与应用详情入口 |
| `notify/ReminderGuardService.kt` | 可选静默前台守护服务 |
| `notify/CourseNotifier.kt` | 标准通知、关闭动作、地点/教师展示与 Live Updates |
| `notify/AgendaEventNotifier.kt` | 手动日程的即将开始/正在进行通知、独立频道、关闭动作与当前通知清理 |
| `notify/AgendaReminderPlanner.kt` | 纯时间计算：日程提前/开始/结束闹钟的触发时间 |
| `notify/LiveUpdates.kt` | Android 16+ Live Updates 探测与系统设置入口 |
| `ui/screens/SettingsScreen.kt` | 可靠性开关与快捷入口 |

## 5. 参考

- [FunClass v2.1 Release](https://github.com/my-fun-bit/FunClass/releases/tag/v2.1)
- [FunClass 源码](https://github.com/my-fun-bit/FunClass)
- [Android AlarmManager](https://developer.android.com/reference/android/app/AlarmManager)
- [Android 前台服务类型](https://developer.android.com/develop/background-work/services/fgs/service-types)
- [Android 16+ Live Updates 说明](ANDROID_LIVE_UPDATES.md)
