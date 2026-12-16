package com.kedao.timetable.ui.screens

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedao.timetable.AppViewModel
import com.kedao.timetable.R
import com.kedao.timetable.notify.CourseNotifier
import com.kedao.timetable.notify.LiveUpdates
import com.kedao.timetable.ui.components.KedaoTopBar
import com.kedao.timetable.ui.components.rememberResumeTick

@Composable
fun NotificationDiagnosticsScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val resumeTick = rememberResumeTick()
    var permissionTick by remember { mutableIntStateOf(0) }
    val notificationsAllowed = remember(resumeTick, permissionTick) {
        CourseNotifier.notificationsEnabled(context)
    }
    val exactAlarmsAllowed = remember(resumeTick) { canScheduleExactAlarm(context) }
    val liveUpdatesSupported = LiveUpdates.isSupported()
    val liveUpdatesAllowed = remember(resumeTick) { LiveUpdates.canPostPromotedNotifications(context) }
    val liveUpdatesReady =
        liveUpdatesSupported && vm.settings.liveUpdatesEnabled && liveUpdatesAllowed
    var testResult by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        permissionTick++
    }

    val statusTitle = if (liveUpdatesReady) "Android Live Updates 已就绪" else "使用标准 Android 通知"
    val statusDescription = when {
        !liveUpdatesSupported ->
            "当前系统低于 Android 16，课岛会使用标准 Android 通知。"
        !vm.settings.liveUpdatesEnabled ->
            "系统实时更新开关已关闭，课岛会使用标准 Android 通知。"
        !liveUpdatesAllowed ->
            "系统尚未允许课岛使用实时更新；当前仍显示标准通知，可在上方授权。"
        else ->
            "Android 16+ 系统已允许实时更新。课前倒计时和上课状态会请求系统提升；是否展示由系统决定。"
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            KedaoTopBar(
                title = "通知测试与诊断",
                subtitle = "Android 标准通知 · Live Updates · 测试通知",
                onBack = onBack,
            )
        },
    ) { inner ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "status") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = if (liveUpdatesReady) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    contentColor = if (liveUpdatesReady) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painterResource(
                                    if (liveUpdatesReady) R.drawable.ic_notifications_active
                                    else R.drawable.ic_notifications
                                ),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                statusTitle,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(statusDescription, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            item(key = "live_updates") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Android Live Updates",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    DiagnosticsGroup {
                        DiagnosticRow(
                            "Android 实时更新",
                            if (liveUpdatesSupported) "可用" else "需要 Android 16 及以上",
                        )
                        DiagnosticRow(
                            "实时更新授权",
                            when {
                                !liveUpdatesSupported -> "—"
                                liveUpdatesAllowed -> "系统已允许"
                                else -> "系统未允许"
                            },
                        )
                        DiagnosticRow(
                            "实时更新开关",
                            when {
                                !liveUpdatesSupported -> "不可用"
                                vm.settings.liveUpdatesEnabled -> "已开启"
                                else -> "已关闭"
                            },
                        )
                    }
                    if (liveUpdatesSupported) {
                        OutlinedButton(
                            onClick = {
                                if (!LiveUpdates.openPromotionSettings(context)) {
                                    Toast.makeText(
                                        context,
                                        "无法打开系统实时更新设置，请在系统通知设置中允许",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_notifications_active),
                                contentDescription = null,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(if (liveUpdatesAllowed) "查看系统实时更新设置" else "允许系统实时更新")
                        }
                    }
                }
            }

            item(key = "details") {
                DiagnosticsGroup {
                    DiagnosticRow("通知权限", if (notificationsAllowed) "已开启" else "未开启")
                    DiagnosticRow("精准闹钟", if (exactAlarmsAllowed) "已允许" else "未允许（提醒可能延迟）")
                    DiagnosticRow("当前通知样式", if (liveUpdatesReady) "Android Live Updates" else "标准通知")
                    DiagnosticRow("后台守护", if (vm.settings.backgroundGuardEnabled) "已开启" else "已关闭")
                }
            }

            item(key = "test") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            val sent = vm.sendTestNotification()
                            testResult = when {
                                !sent -> "发送失败，请先开启通知权限。"
                                liveUpdatesReady ->
                                    "测试通知已发送，已请求 Android Live Updates；请下拉通知栏查看系统是否提升。"
                                liveUpdatesSupported && vm.settings.liveUpdatesEnabled ->
                                    "测试通知已发送；系统实时更新尚未获得允许，当前显示标准通知。"
                                else -> "测试通知已发送，当前使用标准 Android 通知。"
                            }
                        },
                        enabled = notificationsAllowed,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_send), contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("发送 10 分钟倒计时测试通知")
                    }
                    if (!notificationsAllowed) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                Button(
                                    onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                ) { Text("允许通知") }
                            }
                            OutlinedButton(
                                onClick = { openNotificationSettings(context) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                            ) { Text("通知设置") }
                        }
                    } else {
                        OutlinedButton(
                            onClick = { openNotificationSettings(context) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(painterResource(R.drawable.ic_notifications), contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("查看系统通知设置")
                        }
                    }
                    testResult?.let { message ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }
                }
            }

            item(key = "howto") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Text("工作方式", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        DiagnosticTip("课岛只使用 Android 标准通知；在 Android 16+ 上可按系统规则请求 Live Updates 提升，不包含厂商专属通道。")
                        DiagnosticTip("展开通知会显示任课教师、上课地点和上课时间；地点为空时显示「未填写」。")
                        DiagnosticTip("系统未提供、未授权或关闭实时更新时，课岛会回退到普通通知，不影响提醒本身。")
                        DiagnosticTip("测试通知同样带「关闭提醒」动作，并会在 20 分钟后自动超时。")
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsGroup(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            content = { content() },
        )
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun DiagnosticTip(text: String) {
    Row(
        modifier = Modifier.padding(top = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            "·",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(12.dp),
        )
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun canScheduleExactAlarm(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    return context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() ?: false
}

private fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    runCatching { context.startActivity(intent) }.onFailure {
        val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        runCatching { context.startActivity(details) }
    }
}
