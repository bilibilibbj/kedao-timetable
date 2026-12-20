package com.kedao.timetable.ui.screens

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kedao.timetable.AppViewModel
import com.kedao.timetable.BuildConfig
import com.kedao.timetable.R
import com.kedao.timetable.data.AppSettings
import com.kedao.timetable.data.ScheduleLogic
import com.kedao.timetable.data.StartupTab
import com.kedao.timetable.data.ThemeMode
import com.kedao.timetable.notify.CourseNotifier
import com.kedao.timetable.notify.DeviceReliability
import com.kedao.timetable.notify.LiveUpdates
import com.kedao.timetable.ui.components.IslandMark
import com.kedao.timetable.ui.components.rememberResumeTick
import com.kedao.timetable.update.UpdateChecker
import com.kedao.timetable.update.UpdateDownloader
import com.kedao.timetable.update.UpdateProvider
import com.kedao.timetable.update.UpdateResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    vm: AppViewModel,
    onOpenImport: () -> Unit,
    onOpenPeriods: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenAllCourses: () -> Unit,
) {
    val context = LocalContext.current
    val resumeTick = rememberResumeTick()
    val notificationsAllowed = remember(resumeTick) { CourseNotifier.notificationsEnabled(context) }
    val exactAlarmAllowed = remember(resumeTick) { canScheduleExactAlarms(context) }
    val liveUpdatesSupported = LiveUpdates.isSupported()
    val liveUpdatesAllowed = remember(resumeTick) { LiveUpdates.canPostPromotedNotifications(context) }
    val ignoringBatteryOptimizations = remember(resumeTick) {
        DeviceReliability.isIgnoringBatteryOptimizations(context)
    }
    val liveUpdatesReady = liveUpdatesSupported && vm.settings.liveUpdatesEnabled && liveUpdatesAllowed

    var showDatePicker by remember { mutableStateOf(false) }
    var showWeeksDialog by remember { mutableStateOf(false) }
    var showMinutesDialog by remember { mutableStateOf(false) }
    var showStartupDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showDemoConfirm by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showAiKey by remember { mutableStateOf(false) }
    val aiConfigured = vm.isAiConfigured()

    val scope = rememberCoroutineScope()
    var updateDialog by remember { mutableStateOf<UpdateDialogState?>(null) }
    var repoInput by remember { mutableStateOf("") }
    var repoError by remember { mutableStateOf<String?>(null) }
    var updateDownloadJob by remember { mutableStateOf<Job?>(null) }
    val defaultGitcodeRepo = if (BuildConfig.GITCODE_OWNER.isNotBlank() && BuildConfig.GITCODE_REPO.isNotBlank()) {
        "${BuildConfig.GITCODE_OWNER}/${BuildConfig.GITCODE_REPO}"
    } else {
        ""
    }
    val defaultGithubRepo = if (BuildConfig.GITHUB_OWNER.isNotBlank() && BuildConfig.GITHUB_REPO.isNotBlank()) {
        "${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}"
    } else {
        ""
    }
    val effectiveGitcodeRepo = vm.settings.gitcodeRepo.trim().ifBlank { defaultGitcodeRepo }
    val effectiveGithubRepo = vm.settings.githubRepo.trim().ifBlank { defaultGithubRepo }

    fun cancelUpdateDownload() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
    }

    fun startUpdateDownload(version: String, url: String, releaseUrl: String?) {
        cancelUpdateDownload()
        val target = UpdateDownloader.apkFile(context, version)
        UpdateDownloader.cleanupOld(context, keep = target)
        updateDialog = UpdateDialogState.Downloading(
            version = version,
            url = url,
            releaseUrl = releaseUrl,
            bytes = 0L,
            totalBytes = null,
        )
        updateDownloadJob = scope.launch {
            val result = UpdateDownloader.downloadToFile(url, target) { progress ->
                scope.launch {
                    val current = updateDialog
                    if (current is UpdateDialogState.Downloading && current.url == url) {
                        updateDialog = current.copy(
                            bytes = progress.bytesRead,
                            totalBytes = progress.totalBytes,
                        )
                    }
                }
            }
            result.fold(
                onSuccess = { file ->
                    updateDialog = UpdateDialogState.Downloaded(
                        version = version,
                        url = url,
                        releaseUrl = releaseUrl,
                        filePath = file.absolutePath,
                    )
                },
                onFailure = { error ->
                    updateDialog = UpdateDialogState.DownloadFailed(
                        version = version,
                        url = url,
                        releaseUrl = releaseUrl,
                        message = error.message ?: "下载失败，请重试。",
                    )
                },
            )
        }
    }

    fun runUpdateCheck(gitcodeRepo: String, githubRepo: String) {
        updateDialog = UpdateDialogState.Checking
        scope.launch {
            updateDialog = when (
                val result = UpdateChecker.check(BuildConfig.VERSION_NAME, gitcodeRepo, githubRepo)
            ) {
                is UpdateResult.Available -> {
                    val latest = result.latest
                    val notes = latest.notes.trim().take(2000).ifBlank { "（该版本没有填写更新说明）" }
                    val message = buildString {
                        append("当前版本：").append(result.currentVersion).append('\n')
                        append("最新版本：").append(latest.version)
                        latest.publishedAt?.let { append("（").append(it.take(10)).append(" 发布）") }
                        append("\n\n更新说明：\n").append(notes)
                        if (latest.apkUrl == null) {
                            append("\n\n该版本未提供 APK，将打开发布页。")
                        } else {
                            append("\n\n点击「下载 APK」将在课岛内直接下载。下载完成后点击「安装 APK」打开系统安装器；首次安装需允许课岛安装未知应用。新版本需使用与当前应用相同的签名，才能覆盖升级并保留数据。")
                        }
                        result.fallbackNote?.let { append("\n\n").append(it) }
                    }
                    UpdateDialogState.Info(
                        title = "发现新版本 ${latest.version}",
                        message = message,
                        repo = "${latest.provider.label} · ${latest.repoSlug}",
                        releaseUrl = latest.releaseUrl,
                        primaryLabel = if (latest.apkUrl != null) "下载 APK" else "打开发布页",
                        primaryUrl = latest.apkUrl ?: latest.releaseUrl,
                        downloadVersion = latest.version.takeIf { latest.apkUrl != null },
                    )
                }
                is UpdateResult.UpToDate -> UpdateDialogState.Info(
                    title = "已是最新版本",
                    message = buildString {
                        append("当前版本：").append(result.currentVersion).append('\n')
                        append(result.latest.provider.label).append(" 最新版本：").append(result.latest.version)
                        append("\n\n你正在使用最新版本。")
                        result.fallbackNote?.let { append("\n\n").append(it) }
                    },
                    repo = "${result.latest.provider.label} · ${result.latest.repoSlug}",
                    releaseUrl = result.latest.releaseUrl,
                )
                is UpdateResult.Error -> UpdateDialogState.Info(
                    title = "检查更新失败",
                    message = result.message,
                    canRetry = true,
                )
                UpdateResult.NotConfigured -> UpdateDialogState.RepoEditor(UpdateProvider.GITCODE, current = "")
            }
        }
    }

    LaunchedEffect(vm.updateCheckRequest) {
        if (vm.updateCheckRequest > 0) {
            vm.consumeUpdateCheckRequest()
            runUpdateCheck(effectiveGitcodeRepo, effectiveGithubRepo)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "brand") {
            SettingsBrandCard(vm = vm, onClick = onOpenAllCourses)
        }

        item(key = "semester_title") { SectionLabel("学期与作息") }
        item(key = "semester") {
            SettingsGroup {
                SettingRow(
                    iconRes = R.drawable.ic_calendar_month,
                    title = "学期开始",
                    supporting = "设置每学期第 1 周的周一",
                    value = ScheduleLogic.formatFullDate(vm.settings.semesterStart),
                    onClick = { showDatePicker = true },
                )
                SettingDivider()
                SettingRow(
                    iconRes = R.drawable.ic_event_note,
                    title = "总周数",
                    supporting = "影响周次选择和学期进度",
                    value = "共 ${vm.settings.totalWeeks} 周",
                    onClick = { showWeeksDialog = true },
                )
                SettingDivider()
                SettingRow(
                    iconRes = R.drawable.ic_today,
                    title = "显示周末",
                    supporting = "关闭后课表只显示周一到周五",
                    trailing = {
                        Switch(
                            checked = vm.settings.showWeekend,
                            onCheckedChange = { vm.setShowWeekend(it) },
                        )
                    },
                )
                SettingDivider()
                SettingRow(
                    iconRes = R.drawable.ic_schedule,
                    title = "节次时间",
                    supporting = "调整每节课的开始与结束时间，提醒与倒计时随之更新",
                    value = "${vm.settings.periods.size} 节",
                    onClick = onOpenPeriods,
                )
            }
        }

        item(key = "reminders_title") { SectionLabel("上课提醒") }
        item(key = "reminders") {
            SettingsGroup {
                SettingRow(
                    iconRes = R.drawable.ic_notifications_active,
                    title = "课程与日程提醒",
                    supporting = "在课前、日程开始前提醒，并在上课时保持状态通知",
                    trailing = {
                        Switch(
                            checked = vm.settings.remindersEnabled,
                            onCheckedChange = { vm.setRemindersEnabled(it) },
                        )
                    },
                )
                SettingDivider()
                SettingRow(
                    iconRes = R.drawable.ic_alarm,
                    title = "提前提醒",
                    supporting = "提醒时间会在课前、日程开始前到达",
                    value = "提前 ${vm.settings.reminderMinutes} 分钟",
                    enabled = vm.settings.remindersEnabled,
                    onClick = { showMinutesDialog = true },
                )
                SettingDivider()
                SettingRow(
                    iconRes = R.drawable.ic_schedule,
                    title = "系统实时更新",
                    supporting = when {
                        !liveUpdatesSupported -> "需要 Android 16 及以上系统"
                        !liveUpdatesAllowed -> "Android 16+ Live Updates；还需在下方允许系统的实时更新"
                        else -> "Android 16+ Live Updates：请求系统提升到状态栏与锁屏"
                    },
                    enabled = liveUpdatesSupported && vm.settings.remindersEnabled,
                    trailing = {
                        Switch(
                            checked = vm.settings.liveUpdatesEnabled && liveUpdatesSupported,
                            onCheckedChange = { vm.setLiveUpdatesEnabled(it) },
                            enabled = liveUpdatesSupported && vm.settings.remindersEnabled,
                        )
                    },
                )
                if (liveUpdatesSupported) {
                    SettingDivider()
                    SettingRow(
                        iconRes = R.drawable.ic_shield,
                        title = "实时更新授权",
                        supporting = if (liveUpdatesAllowed) {
                            "系统允许课岛使用 Live Updates"
                        } else {
                            "需在系统设置中允许课岛使用 Live Updates；未允许时仍发送普通通知"
                        },
                        value = if (liveUpdatesAllowed) "已允许" else "未允许",
                        valueColor = if (liveUpdatesAllowed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        onClick = { openLiveUpdatesSettings(context) },
                    )
                }
                SettingDivider()
                SettingRow(
                    iconRes = R.drawable.ic_notifications,
                    title = "通知权限",
                    supporting = "用于上课提醒与系统通知",
                    value = if (notificationsAllowed) "已开启" else "未开启",
                    valueColor = if (notificationsAllowed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    onClick = { openNotificationSettings(context) },
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SettingDivider()
                    SettingRow(
                        iconRes = R.drawable.ic_timer,
                        title = "精准闹钟",
                        supporting = "允许后提醒更准时；未允许时系统可能延迟",
                        value = if (exactAlarmAllowed) "已允许" else "未允许",
                        valueColor = if (exactAlarmAllowed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        onClick = { openExactAlarmSettings(context) },
                    )
                }
                SettingDivider()
                SettingRow(
                    iconRes = R.drawable.ic_phone_android,
                    title = "通知测试与诊断",
                    supporting = "查看 Android 实时更新、权限状态并发送测试通知",
                    value = if (liveUpdatesReady) "实时更新" else "标准通知",
                    valueColor = if (liveUpdatesReady) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    onClick = onOpenDiagnostics,
                )
            }
        }

        item(key = "reliability_title") { SectionLabel("提醒可靠性") }
        item(key = "reliability") {
            SettingsGroup {
                SettingRow(
                    iconRes = R.drawable.ic_shield,
                    title = "电池优化",
                    supporting = "允许课岛在后台运行，减少息屏或后台冻结时提醒被延迟",
                    value = if (ignoringBatteryOptimizations) "已放行" else "未放行",
                    valueColor = if (ignoringBatteryOptimizations) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    onClick = { DeviceReliability.openBatteryOptimizationSettings(context) },
                )
                SettingDivider()
                SettingRow(
                    iconRes = R.drawable.ic_phone_android,
                    title = "自启动 / 后台管理",
                    supporting = "前往系统设置允许课岛自启动与后台运行；部分机型没有独立入口",
                    value = "去设置",
                    onClick = { DeviceReliability.openAutoStartSettings(context) },
                )
                SettingDivider()
                SettingRow(
                    iconRes = R.drawable.ic_notifications_active,
                    title = "后台常驻守护",
                    supporting = "仅在今日还有课时启用静默前台守护，最后一节后自动停止；关闭则只依赖系统闹钟",
                    enabled = vm.settings.remindersEnabled,
                    trailing = {
                        Switch(
                            checked = vm.settings.backgroundGuardEnabled,
                            onCheckedChange = { vm.setBackgroundGuardEnabled(it) },
                            enabled = vm.settings.remindersEnabled,
                        )
                    },
                )
            }
        }

        item(key = "appearance_title") { SectionLabel("启动与外观") }
        item(key = "appearance") {
            SettingsGroup {
                SettingRow(
                    iconRes = R.drawable.ic_today,
                    title = "打开后显示",
                    supporting = "可选课表或今日，打开课岛时直接进入",
                    value = if (vm.settings.startupTab == StartupTab.TODAY) "今日" else "课表",
                    onClick = { showStartupDialog = true },
                )
                SettingDivider()
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painterResource(R.drawable.ic_palette),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(14.dp))
                        Text("主题", style = MaterialTheme.typography.bodyLarge)
                    }
                    Spacer(Modifier.height(12.dp))
                    FlowRow(
                        modifier = Modifier.padding(start = 36.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ThemeChoice("跟随系统", vm.settings.themeMode == ThemeMode.SYSTEM) { vm.setThemeMode(ThemeMode.SYSTEM) }
                        ThemeChoice("浅色", vm.settings.themeMode == ThemeMode.LIGHT) { vm.setThemeMode(ThemeMode.LIGHT) }
                        ThemeChoice("深色", vm.settings.themeMode == ThemeMode.DARK) { vm.setThemeMode(ThemeMode.DARK) }
                    }
                }
                SettingDivider()
                SettingRow(
                    iconRes = R.drawable.ic_brightness_auto,
                    title = "使用系统取色",
                    supporting = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "Material You：从系统壁纸生成配色" else "需要 Android 12 及以上系统",
                    trailing = {
                        Switch(
                            checked = vm.settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                            onCheckedChange = { vm.setDynamicColor(it) },
                            enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                        )
                    },
                )
            }
        }

        item(key = "data_title") { SectionLabel("数据") }
        item(key = "data") {
            SettingsGroup {
                SettingRow(
                    iconRes = R.drawable.ic_upload_file,
                    title = "导入课表",
                    supporting = "教务系统、图片识别或手动添加",
                    onClick = onOpenImport,
                )
                SettingDivider()
                SettingRow(
                    iconRes = R.drawable.ic_auto_awesome,
                    title = "重新载入示例课表",
                    supporting = "会替换当前课程与学期设置",
                    onClick = {
                        if (vm.courses.isEmpty()) vm.loadDemo() else showDemoConfirm = true
                    },
                )
                SettingDivider()
                SettingRow(
                    iconRes = R.drawable.ic_delete_sweep,
                    title = "清空所有课程",
                    supporting = "只删除课程，保留学期与提醒设置",
                    titleColor = MaterialTheme.colorScheme.error,
                    iconTint = MaterialTheme.colorScheme.error,
                    enabled = vm.courses.isNotEmpty(),
                    onClick = { showClearConfirm = true },
                )
            }
        }

        item(key = "ai_title") { SectionLabel("AI 识别") }
        item(key = "ai") {
            SettingsGroup {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painterResource(R.drawable.ic_auto_awesome),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "AI 视觉识别（可选）",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                if (aiConfigured) {
                                    "已配置 · ${vm.settings.aiModel}"
                                } else {
                                    "不配置也能使用本机 OCR；配置后可在识别时选择 AI"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "选择 AI 识别时，课表图片会发送到你填写的服务商；本机 OCR 不会上传图片。支持 OpenAI 兼容的视觉模型接口。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = vm.settings.aiBaseUrl,
                        onValueChange = { vm.setAiBaseUrl(it) },
                        label = { Text("服务商地址（Base URL）") },
                        placeholder = { Text("https://api.openai.com/v1") },
                        supportingText = {
                            Text("通常写到 /v1；应用会请求 /chat/completions")
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Next,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = vm.settings.aiModel,
                        onValueChange = { vm.setAiModel(it) },
                        label = { Text("模型") },
                        placeholder = { Text("例如 gpt-4o-mini / qwen-vl-max") },
                        supportingText = { Text("需要支持图片输入的视觉模型") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = vm.settings.aiApiKey,
                        onValueChange = { vm.setAiApiKey(it) },
                        label = { Text("API Key") },
                        placeholder = { Text("sk-...") },
                        supportingText = {
                            Text("仅保存在本机应用私有存储中；AI 识别时用于请求上述服务商")
                        },
                        singleLine = true,
                        visualTransformation = if (showAiKey) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            TextButton(onClick = { showAiKey = !showAiKey }) {
                                Text(if (showAiKey) "隐藏" else "显示")
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    )
                }
            }
        }

        item(key = "about_title") { SectionLabel("关于") }
        item(key = "about") {
            SettingsGroup {
                SettingRow(
                    iconRes = R.drawable.ic_shield,
                    title = "隐私与数据",
                    supporting = "课程、账号与图片如何处理",
                    onClick = { showPrivacyDialog = true },
                )
                SettingDivider()
                SettingRow(
                    iconRes = R.drawable.ic_info,
                    title = "版本",
                    value = "课岛 ${BuildConfig.VERSION_NAME}",
                )
                SettingDivider()
                SettingRow(
                    iconRes = R.drawable.ic_refresh,
                    title = "检查更新",
                    supporting = "优先 GitCode，失败时自动回退 GitHub",
                    onClick = {
                        if (effectiveGitcodeRepo.isBlank() && effectiveGithubRepo.isBlank()) {
                            repoInput = ""
                            repoError = null
                            updateDialog = UpdateDialogState.RepoEditor(
                                provider = UpdateProvider.GITCODE,
                                current = "",
                            )
                        } else {
                            runUpdateCheck(effectiveGitcodeRepo, effectiveGithubRepo)
                        }
                    },
                )
                SettingDivider()
                SettingRow(
                    iconRes = R.drawable.ic_language,
                    title = "GitCode 更新源",
                    supporting = if (effectiveGitcodeRepo.isBlank()) {
                        "未设置，点击填写用户名/仓库名"
                    } else {
                        effectiveGitcodeRepo
                    },
                    onClick = {
                        repoInput = effectiveGitcodeRepo
                        repoError = null
                        updateDialog = UpdateDialogState.RepoEditor(
                            provider = UpdateProvider.GITCODE,
                            current = effectiveGitcodeRepo,
                        )
                    },
                )
                SettingDivider()
                SettingRow(
                    iconRes = R.drawable.ic_language,
                    title = "GitHub 备用源",
                    supporting = if (effectiveGithubRepo.isBlank()) {
                        "未设置，点击填写用户名/仓库名"
                    } else {
                        effectiveGithubRepo
                    },
                    onClick = {
                        repoInput = effectiveGithubRepo
                        repoError = null
                        updateDialog = UpdateDialogState.RepoEditor(
                            provider = UpdateProvider.GITHUB,
                            current = effectiveGithubRepo,
                        )
                    },
                )
            }
        }

        item(key = "footer") {
            Text(
                "课岛 · 让每一节课都准时出现",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                textAlign = TextAlign.Center,
            )
        }
    }

    if (showDatePicker) {
        val initialMillis = vm.settings.semesterStart.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        vm.setSemesterStart(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    showDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = state, showModeToggle = false)
        }
    }

    if (showWeeksDialog) {
        var weeks by remember { mutableIntStateOf(vm.settings.totalWeeks) }
        AlertDialog(
            onDismissRequest = { showWeeksDialog = false },
            title = { Text("学期总周数") },
            text = {
                Column {
                    Text(
                        "共 $weeks 周",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "课程周次会保留原值；调小总周数后，超出范围的周次在编辑课程时可以重新调整。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Slider(
                        value = weeks.toFloat(),
                        onValueChange = { weeks = it.roundToInt().coerceIn(1, 40) },
                        valueRange = 1f..40f,
                        steps = 38,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.setTotalWeeks(weeks)
                    showWeeksDialog = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showWeeksDialog = false }) { Text("取消") }
            },
        )
    }

    when (val dialog = updateDialog) {
        null -> Unit
        is UpdateDialogState.Checking -> AlertDialog(
            onDismissRequest = {},
            title = { Text("正在检查更新") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("正在读取 GitCode 更新清单（失败时自动回退 GitHub）…", style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {},
        )
        is UpdateDialogState.RepoEditor -> AlertDialog(
            onDismissRequest = { updateDialog = null },
            title = {
                Text(
                    if (dialog.provider == UpdateProvider.GITCODE) "GitCode 更新源" else "GitHub 备用源"
                )
            },
            text = {
                Column {
                    Text(
                        if (dialog.provider == UpdateProvider.GITCODE) {
                            "填写公开仓库的「用户名/仓库名」或 GitCode 仓库地址。应用会优先读取该仓库的 latest.json 更新清单，并从 GitCode Release 下载 APK。"
                        } else {
                            "填写公开仓库的「用户名/仓库名」或 GitHub 仓库地址。GitCode 不可用时，应用会读取该仓库的最新正式 Release 作为备用。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = repoInput,
                        onValueChange = {
                            repoInput = it
                            repoError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("用户名/仓库名") },
                        placeholder = { Text("owner/repo") },
                        singleLine = true,
                        isError = repoError != null,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        shape = RoundedCornerShape(14.dp),
                    )
                    if (repoError != null) {
                        Text(
                            repoError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 6.dp, start = 2.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (dialog.provider == UpdateProvider.GITCODE) {
                            "提示：仓库需要公开，并在 update-manifest 发布中上传 latest.json。"
                        } else {
                            "提示：仓库需要公开，并且已经发布一个正式 Release（标签形如 v1.9.0）。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val repo = UpdateChecker.parseRepo(repoInput, dialog.provider)
                    if (repo == null) {
                        repoError = if (dialog.provider == UpdateProvider.GITCODE) {
                            "格式不正确。请输入「用户名/仓库名」或 GitCode 仓库地址，例如 baibaijun/kedao-timetable。"
                        } else {
                            "格式不正确。请输入「用户名/仓库名」或 GitHub 仓库地址，例如 bilibilibbj/kedao-timetable。"
                        }
                    } else {
                        var nextGitcodeRepo = effectiveGitcodeRepo
                        var nextGithubRepo = effectiveGithubRepo
                        if (dialog.provider == UpdateProvider.GITCODE) {
                            vm.setGitcodeRepo(repo.slug)
                            nextGitcodeRepo = repo.slug
                        } else {
                            vm.setGithubRepo(repo.slug)
                            nextGithubRepo = repo.slug
                        }
                        repoError = null
                        updateDialog = null
                        runUpdateCheck(nextGitcodeRepo, nextGithubRepo)
                    }
                }) { Text("保存并检查") }
            },
            dismissButton = {
                TextButton(onClick = { updateDialog = null }) { Text("取消") }
            },
        )
        is UpdateDialogState.Downloading -> AlertDialog(
            onDismissRequest = {
                cancelUpdateDownload()
                updateDialog = null
            },
            title = { Text("正在下载 ${dialog.version}") },
            text = {
                Column {
                    val total = dialog.totalBytes
                    val fraction = if (total != null && total > 0L) {
                        (dialog.bytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    } else {
                        null
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("正在课岛内下载 APK…", style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(12.dp))
                    if (fraction != null) {
                        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "${formatDownloadBytes(dialog.bytes)} / ${formatDownloadBytes(total ?: 0L)}（${(fraction * 100).roundToInt()}%）",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "已下载 ${formatDownloadBytes(dialog.bytes)}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "下载期间请保持应用打开；取消会删除未完成的文件。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    cancelUpdateDownload()
                    updateDialog = null
                }) { Text("取消下载") }
            },
        )
        is UpdateDialogState.Downloaded -> AlertDialog(
            onDismissRequest = { updateDialog = null },
            title = { Text("下载完成") },
            text = {
                Column {
                    Text(
                        "课岛 ${dialog.version} 已下载到应用私有目录。点击「安装 APK」打开系统安装器。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "首次安装需要允许课岛安装未知应用：若跳转到了系统设置，授权后返回这里再点一次「安装 APK」。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "安装包只保存在本机，不会上传。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    UpdateDownloader.install(context, File(dialog.filePath))
                }) { Text("安装 APK") }
            },
            dismissButton = {
                TextButton(onClick = { updateDialog = null }) { Text("稍后安装") }
            },
        )
        is UpdateDialogState.DownloadFailed -> AlertDialog(
            onDismissRequest = { updateDialog = null },
            title = { Text("下载失败") },
            text = {
                Column {
                    Text(dialog.message, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "未完成的文件已清理，可以重试下载。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    startUpdateDownload(dialog.version, dialog.url, dialog.releaseUrl)
                }) { Text("重试") }
            },
            dismissButton = {
                TextButton(onClick = { updateDialog = null }) { Text("关闭") }
            },
        )
        is UpdateDialogState.Info -> AlertDialog(
            onDismissRequest = { updateDialog = null },
            title = { Text(dialog.title) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 440.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(dialog.message, style = MaterialTheme.typography.bodyMedium)
                    if (dialog.repo != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "更新源：${dialog.repo}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (dialog.releaseUrl != null && dialog.releaseUrl != dialog.primaryUrl) {
                        Spacer(Modifier.height(4.dp))
                        TextButton(onClick = { openExternalUrl(context, dialog.releaseUrl) }) {
                            Text("打开发布页")
                        }
                    }
                }
            },
            confirmButton = {
                when {
                    dialog.primaryLabel != null && dialog.primaryUrl != null -> {
                        TextButton(onClick = {
                            val downloadVersion = dialog.downloadVersion
                            if (downloadVersion != null) {
                                startUpdateDownload(downloadVersion, dialog.primaryUrl, dialog.releaseUrl)
                            } else {
                                openExternalUrl(context, dialog.primaryUrl)
                                updateDialog = null
                            }
                        }) { Text(dialog.primaryLabel) }
                    }
                    dialog.canRetry -> {
                        TextButton(onClick = {
                            runUpdateCheck(effectiveGitcodeRepo, effectiveGithubRepo)
                        }) { Text("重试") }
                    }
                    else -> {
                        TextButton(onClick = { updateDialog = null }) { Text("知道了") }
                    }
                }
            },
            dismissButton = {
                if (dialog.primaryUrl != null || dialog.canRetry) {
                    TextButton(onClick = { updateDialog = null }) { Text("关闭") }
                }
            },
        )
    }

    if (showStartupDialog) {
        AlertDialog(
            onDismissRequest = { showStartupDialog = false },
            title = { Text("打开后显示") },
            text = {
                Column {
                    Text(
                        "从桌面图标打开课岛时直接进入所选页面。点击通知进入时仍会打开「今日」页。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    StartupOption(
                        title = "课表",
                        description = "打开后查看本周课程表",
                        selected = vm.settings.startupTab == StartupTab.TIMETABLE,
                        onClick = {
                            vm.setStartupTab(StartupTab.TIMETABLE)
                            showStartupDialog = false
                        },
                    )
                    Spacer(Modifier.height(4.dp))
                    StartupOption(
                        title = "今日",
                        description = "打开后直接查看当天课程和日程",
                        selected = vm.settings.startupTab == StartupTab.TODAY,
                        onClick = {
                            vm.setStartupTab(StartupTab.TODAY)
                            showStartupDialog = false
                        },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showStartupDialog = false }) { Text("关闭") }
            },
        )
    }

    if (showMinutesDialog) {
        val options = listOf(5, 10, 15, 20, 30, 45, 60)
        AlertDialog(
            onDismissRequest = { showMinutesDialog = false },
            title = { Text("提前多久提醒") },
            text = {
                Column {
                    options.forEach { minutes ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    vm.setReminderMinutes(minutes)
                                    showMinutesDialog = false
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = vm.settings.reminderMinutes == minutes,
                                onClick = {
                                    vm.setReminderMinutes(minutes)
                                    showMinutesDialog = false
                                },
                            )
                            Text("课前 $minutes 分钟", style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMinutesDialog = false }) { Text("关闭") }
            },
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("清空所有课程？") },
            text = { Text("将删除 ${vm.courses.size} 门课程，学期、节次时间和提醒设置会保留。此操作无法撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    vm.clearCourses()
                    showClearConfirm = false
                }) {
                    Text("清空", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("取消") }
            },
        )
    }

    if (showDemoConfirm) {
        AlertDialog(
            onDismissRequest = { showDemoConfirm = false },
            title = { Text("载入示例课表？") },
            text = { Text("示例会替换当前课程，并把学期调整到当前第 15 周。现有课表不会保留。") },
            confirmButton = {
                TextButton(onClick = {
                    vm.loadDemo()
                    showDemoConfirm = false
                }) { Text("载入示例") }
            },
            dismissButton = {
                TextButton(onClick = { showDemoConfirm = false }) { Text("取消") }
            },
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("隐私与数据") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PrivacyPoint("课程与设置只保存在这台设备的本地存储中，课岛没有云端账号，也不会同步课表。")
                    PrivacyPoint("教务导入使用系统 WebView，你直接在学校官方页面登录。课岛不会读取或保存账号密码，也不会上传 Cookie。登录状态由系统 WebView 管理，可清除应用数据或在教务页退出登录。")
                    PrivacyPoint("图片识别默认使用内置的中文 OCR 模型，在设备端完成，不会上传图片。只有你在识别时选择「AI 识别」，图片才会发送到你配置的服务商。")
                    PrivacyPoint("AI 识别的服务商地址、模型和 API Key 保存在本机应用私有存储中；API Key 只会随请求发送给你填写的服务商。课岛没有云端账号。")
                    PrivacyPoint("课岛只申请通知、开机后恢复提醒、精准闹钟等完成功能所需的权限。")
                    PrivacyPoint("点击「检查更新」时，应用只会向 GitHub 请求公开仓库的最新 Release 信息；不会上传课表、日程、账号或设备信息。")
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) { Text("知道了") }
            },
        )
    }
}

@Composable
private fun PrivacyPoint(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .padding(top = 7.dp)
                .size(5.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
        )
        Spacer(Modifier.width(9.dp))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SettingsBrandCard(vm: AppViewModel, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(30.dp),
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(30.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "课岛",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.onPrimaryContainer,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (vm.courses.isEmpty()) {
                        "还没有课程 · 从导入开始"
                    } else {
                        "${vm.courses.size} 门课程 · ${ScheduleLogic.termLabel(vm.settings.semesterStart)}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onPrimaryContainer.copy(alpha = 0.82f),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (vm.isInSemester) "第 ${vm.currentWeek} 周 · 共 ${vm.settings.totalWeeks} 周" else "假期中 · 共 ${vm.settings.totalWeeks} 周",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primary,
                )
            }
            IslandMark(
                modifier = Modifier.size(78.dp),
                islandColor = colors.onPrimaryContainer,
                sunColor = colors.tertiary,
                waveColor = colors.onPrimaryContainer.copy(alpha = 0.4f),
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                painterResource(R.drawable.ic_chevron_right),
                contentDescription = "查看所有课程",
                tint = colors.onPrimaryContainer.copy(alpha = 0.72f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 4.dp, start = 4.dp),
    )
}

@Composable
private fun SettingsGroup(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            content()
        }
    }
}

@Composable
private fun SettingDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 54.dp, end = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
    )
}

@Composable
private fun SettingRow(
    iconRes: Int,
    title: String,
    supporting: String? = null,
    value: String? = null,
    enabled: Boolean = true,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    valueColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .then(
                if (onClick != null) {
                    Modifier.clickable(enabled = enabled, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(iconRes),
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = titleColor,
                fontWeight = FontWeight.Medium,
            )
            if (!supporting.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (value != null) {
            Spacer(Modifier.width(10.dp))
            Text(
                value,
                style = MaterialTheme.typography.labelLarge,
                color = valueColor,
                maxLines = 1,
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(6.dp))
            trailing()
        } else if (onClick != null) {
            Spacer(Modifier.width(4.dp))
            Icon(
                painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun ThemeChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        ),
    )
}

@Composable
private fun StartupOption(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(Modifier.width(4.dp))
        Column {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            )
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private sealed interface UpdateDialogState {
    data object Checking : UpdateDialogState
    data class RepoEditor(val provider: UpdateProvider, val current: String) : UpdateDialogState
    data class Downloading(
        val version: String,
        val url: String,
        val releaseUrl: String?,
        val bytes: Long,
        val totalBytes: Long?,
    ) : UpdateDialogState

    data class Downloaded(
        val version: String,
        val url: String,
        val releaseUrl: String?,
        val filePath: String,
    ) : UpdateDialogState

    data class DownloadFailed(
        val version: String,
        val url: String,
        val releaseUrl: String?,
        val message: String,
    ) : UpdateDialogState

    data class Info(
        val title: String,
        val message: String,
        val repo: String? = null,
        val releaseUrl: String? = null,
        val primaryLabel: String? = null,
        val primaryUrl: String? = null,
        val downloadVersion: String? = null,
        val canRetry: Boolean = false,
    ) : UpdateDialogState
}

private fun formatDownloadBytes(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return if (safe >= 1024L * 1024L) {
        String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
    } else {
        "${(safe / 1024L).coerceAtLeast(1L)} KB"
    }
}

private fun openExternalUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
        Toast.makeText(context, "无法打开链接，请手动访问：$url", Toast.LENGTH_LONG).show()
    }
}

private fun canScheduleExactAlarms(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
    return alarmManager.canScheduleExactAlarms()
}

private fun openLiveUpdatesSettings(context: Context) {
    if (!LiveUpdates.openPromotionSettings(context)) {
        openAppDetails(context)
    }
}

private fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    runCatching { context.startActivity(intent) }.onFailure {
        openAppDetails(context)
    }
}

private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
        data = Uri.parse("package:${context.packageName}")
    }
    runCatching { context.startActivity(intent) }.onFailure {
        openAppDetails(context)
    }
}

private fun openAppDetails(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
    }
    runCatching { context.startActivity(intent) }
}
