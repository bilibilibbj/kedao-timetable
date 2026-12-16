package com.kedao.timetable.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.kedao.timetable.AppViewModel
import com.kedao.timetable.R
import com.kedao.timetable.edu.EduBrowserExtractor
import com.kedao.timetable.parser.ScheduleParser
import com.kedao.timetable.ui.components.KedaoTopBar

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

// Public entry point of Hainan Normal University's unified authentication → new Zhengfang
// timetable portal. It is only a convenience preset; users can enter any school URL.
private const val HAINAN_NORMAL_AUTH_URL =
    "https://auth.hainnu.edu.cn:9443/cas/login?service=https%3A%2F%2Fehall.hainnu.edu.cn%3A4430%2Fsso%2Flogin%3Fredirect_uri%3Dhttps%253A%252F%252Fehall.hainnu.edu.cn%253A4430%252Fportal%26x_client%3Dcas"

@Composable
fun EduImportScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onReviewReady: () -> Unit,
) {
    val context = LocalContext.current
    var browsing by rememberSaveable { mutableStateOf(false) }
    var demoMode by rememberSaveable { mutableStateOf(false) }
    var urlInput by rememberSaveable { mutableStateOf(vm.settings.lastEduUrl) }
    var configError by remember { mutableStateOf<String?>(null) }
    var desktopMode by rememberSaveable { mutableStateOf(false) }

    fun openUrl(raw: String) {
        val normalized = normalizeEduUrl(raw)
        if (normalized == null) {
            configError = "请输入有效的教务系统网址，例如 https://jwxt.example.edu.cn"
            return
        }
        configError = null
        urlInput = normalized
        vm.setLastEduUrl(normalized)
        demoMode = false
        browsing = true
    }

    if (!browsing) {
        EduConfigContent(
            urlInput = urlInput,
            onUrlChange = {
                urlInput = it
                configError = null
            },
            error = configError,
            onBack = onBack,
            onOpen = { openUrl(urlInput) },
            onOpenUrl = { openUrl(HAINAN_NORMAL_AUTH_URL) },
            onDemo = {
                demoMode = true
                browsing = true
            },
        )
    } else {
        EduBrowserContent(
            vm = vm,
            initialUrl = urlInput,
            demoMode = demoMode,
            desktopMode = desktopMode,
            onDesktopModeChange = { desktopMode = it },
            onReviewReady = onReviewReady,
            onClose = {
                browsing = false
                demoMode = false
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EduConfigContent(
    urlInput: String,
    onUrlChange: (String) -> Unit,
    error: String?,
    onBack: () -> Unit,
    onOpen: () -> Unit,
    onOpenUrl: () -> Unit,
    onDemo: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            KedaoTopBar(
                title = "教务导入",
                subtitle = "内置浏览器 · 登录后一键识别",
                onBack = onBack,
            )
        },
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                "从教务系统导入",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "登录仍在学校官方网页中完成。课岛只读取你打开的课表页面，不会接触你的账号密码。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    StepRow("1", "打开学校教务系统，在官方页面登录")
                    StepRow("2", "进入「学生课表查询」或「我的课表」，显示整学期周课表")
                    StepRow("3", "点击底部「识别当前页面」，核对后导入")
                }
            }

            Spacer(Modifier.height(20.dp))
            OutlinedTextField(
                value = urlInput,
                onValueChange = onUrlChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("教务系统网址") },
                placeholder = { Text("https://jwxt.example.edu.cn") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_language), contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { onOpen() }),
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AssistChip(
                    onClick = onOpenUrl,
                    label = { Text("海南师范大学 · 新正方") },
                    leadingIcon = {
                        Icon(
                            painterResource(R.drawable.ic_school),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onOpen,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(painterResource(R.drawable.ic_language), contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("打开教务系统")
            }
            TextButton(
                onClick = onDemo,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    painterResource(R.drawable.ic_auto_awesome),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("没有现成网址？先打开示例课表页试试")
            }

            if (error != null) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_error),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painterResource(R.drawable.ic_info),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("识别提示", style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(8.dp))
                    TipRow("适合新版正方、强智等以表格展示课表的教务系统。")
                    TipRow("如果识别不到，请确认已打开「学生课表查询」的结果页，并试试页面底部的「电脑版」。")
                    TipRow("部分系统默认只显示当前周，请切换到“全部周次”或完整学期视图。")
                }
            }
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_shield),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "账号安全：课岛不会读取或保存你的密码。登录状态由系统 WebView 管理；在识别页面的右上角可以随时清除登录数据。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun StepRow(number: String, text: String) {
    Row(
        modifier = Modifier.padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                number,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun TipRow(text: String) {
    Row(
        modifier = Modifier.padding(top = 5.dp),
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

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EduBrowserContent(
    vm: AppViewModel,
    initialUrl: String,
    demoMode: Boolean,
    desktopMode: Boolean,
    onDesktopModeChange: (Boolean) -> Unit,
    onReviewReady: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var pageTitle by remember { mutableStateOf(if (demoMode) "示例教务" else "教务系统") }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var extracting by remember { mutableStateOf(false) }
    var extractionError by remember { mutableStateOf<String?>(null) }
    var showInfo by remember { mutableStateOf(false) }
    var sslHandler by remember { mutableStateOf<SslErrorHandler?>(null) }
    var sslMessage by remember { mutableStateOf<String?>(null) }

    val fallbackTitle = if (demoMode) "示例教务" else Uri.parse(initialUrl).host ?: "教务系统"

    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.setSupportMultipleWindows(true)
            settings.userAgentString = if (desktopMode) DESKTOP_USER_AGENT else WebSettings.getDefaultUserAgent(context)
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    isLoading = true
                    loadError = null
                    super.onPageStarted(view, url, favicon)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    isLoading = false
                    if (!demoMode) {
                        val title = view?.title?.trim().orEmpty()
                        if (title.isNotEmpty() && title != "about:blank") pageTitle = title
                    }
                    super.onPageFinished(view, url)
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    if (request?.isForMainFrame == true) {
                        isLoading = false
                        loadError = "页面加载失败（${error?.errorCode ?: "网络错误"}）：${error?.description ?: "请检查网络连接"}"
                    }
                    super.onReceivedError(view, request, error)
                }

                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?,
                ) {
                    isLoading = false
                    if (handler == null) return
                    sslHandler = handler
                    sslMessage = "该网站的安全证书存在问题（${error?.url ?: "未知地址"}）。继续访问可能泄露你的登录信息，请确认这是学校官方地址。"
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean {
                    val scheme = request?.url?.scheme?.lowercase()
                    return scheme != "http" && scheme != "https"
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: Message?,
                ): Boolean {
                    val main = view ?: return false
                    val temporary = WebView(main.context)
                    temporary.webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            v: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val target = request?.url?.toString() ?: return true
                            if (target.startsWith("http://", ignoreCase = true) ||
                                target.startsWith("https://", ignoreCase = true)
                            ) {
                                main.loadUrl(target)
                            }
                            v?.destroy()
                            return true
                        }
                    }
                    val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                    transport.webView = temporary
                    resultMsg.sendToTarget()
                    return true
                }
            }
        }
    }

    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.destroy()
        }
    }

    LaunchedEffect(webView) {
        if (demoMode) {
            val html = runCatching {
                context.assets.open("edu_demo.html").bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrElse { throwable ->
                loadError = "示例页面加载失败：${throwable.message ?: "未知错误"}"
                isLoading = false
                return@LaunchedEffect
            }
            webView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
        } else {
            webView.loadUrl(initialUrl)
        }
    }

    fun browserBack() {
        if (webView.canGoBack()) webView.goBack() else onClose()
    }

    BackHandler { browserBack() }

    fun extractCurrentPage() {
        if (extracting) return
        val script = runCatching { EduBrowserExtractor.loadScript(context) }.getOrNull()
        if (script == null) {
            extractionError = "识别脚本缺失，请重新安装应用"
            return
        }
        extracting = true
        extractionError = null
        webView.evaluateJavascript(script) { value ->
            extracting = false
            val snapshot = EduBrowserExtractor.parseJavascriptResult(value)
            if (snapshot.error != null) {
                extractionError = snapshot.error
                return@evaluateJavascript
            }
            if (snapshot.tables.isEmpty()) {
                extractionError = ScheduleParser.WARNING_NO_TABLE
                return@evaluateJavascript
            }
            val result = vm.parseWebTables(snapshot.tables)
            if (vm.beginReview(result, "教务系统")) {
                onReviewReady()
            } else {
                extractionError = result.warnings.joinToString("\n").ifBlank {
                    ScheduleParser.WARNING_NO_TABLE
                }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            KedaoTopBar(
                title = if (demoMode) "示例教务" else pageTitle.ifBlank { fallbackTitle },
                subtitle = if (demoMode) "学生课表查询 · 本地示例页" else fallbackTitle,
                onBack = { browserBack() },
                actions = {
                    IconButton(
                        onClick = {
                            loadError = null
                            extractionError = null
                            webView.reload()
                        },
                    ) {
                        Icon(painterResource(R.drawable.ic_refresh), contentDescription = "刷新页面")
                    }
                    IconButton(onClick = { showInfo = true }) {
                        Icon(painterResource(R.drawable.ic_info), contentDescription = "识别帮助")
                    }
                },
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    if (extractionError != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_error),
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    extractionError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!demoMode) {
                            FilledTonalButton(
                                onClick = {
                                    val next = !desktopMode
                                    onDesktopModeChange(next)
                                    webView.settings.userAgentString =
                                        if (next) DESKTOP_USER_AGENT else WebSettings.getDefaultUserAgent(context)
                                    webView.reload()
                                },
                                enabled = !isLoading,
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_language),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (desktopMode) "手机版" else "电脑版")
                            }
                        }
                        Button(
                            onClick = { extractCurrentPage() },
                            enabled = !isLoading && loadError == null && !extracting,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            if (extracting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(17.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("识别中…")
                            } else {
                                Icon(
                                    painterResource(R.drawable.ic_document_scanner),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("识别当前页面")
                            }
                        }
                    }
                }
            }
        },
    ) { inner ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner),
        ) {
            AndroidView(
                factory = { webView },
                modifier = Modifier.fillMaxSize(),
            )
            if (isLoading && loadError == null) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (loadError != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_cloud_off),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(52.dp),
                        )
                        Spacer(Modifier.height(16.dp))
                        Text("页面加载失败", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            loadError.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(18.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    loadError = null
                                    webView.reload()
                                },
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Icon(painterResource(R.drawable.ic_refresh), contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("重试")
                            }
                            OutlinedButton(
                                onClick = onClose,
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text("修改网址")
                            }
                        }
                    }
                }
            }
        }
    }

    if (sslHandler != null) {
        AlertDialog(
            onDismissRequest = {
                sslHandler?.cancel()
                sslHandler = null
                sslMessage = null
                loadError = "已取消访问不安全的网站。"
            },
            title = { Text("网站证书不受信任") },
            text = { Text(sslMessage.orEmpty()) },
            confirmButton = {
                TextButton(onClick = {
                    sslHandler?.proceed()
                    sslHandler = null
                    sslMessage = null
                }) { Text("继续访问", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = {
                    sslHandler?.cancel()
                    sslHandler = null
                    sslMessage = null
                    loadError = "已取消访问不安全的网站。"
                }) { Text("取消") }
            },
        )
    }

    if (showInfo) {
        ModalBottomSheet(
            onDismissRequest = { showInfo = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
            ) {
                Text("识别帮助", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(10.dp))
                TipRow("登录后进入「学生课表查询 / 我的课表」结果页，再点底部「识别当前页面」。")
                TipRow("识别到的是当前页面的表格。若教务系统默认只显示当前周，请切换到全部周次。")
                TipRow("若页面里的课表在另一个网站的 iframe 中，课岛可能读不到；请在完整页面中打开课表，或使用图片识别。")
                TipRow("切换到电脑版后，部分表格页面会更完整。登录状态会保留。")
                Spacer(Modifier.height(14.dp))
                OutlinedButton(
                    onClick = {
                        clearEduLoginData(context, webView)
                        showInfo = false
                        Toast.makeText(context, "已清除教务登录数据", Toast.LENGTH_SHORT).show()
                        onClose()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_delete_sweep), contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("清除教务登录数据")
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "会清除本应用 WebView 中的 Cookie、网页存储和缓存，不会影响其他浏览器。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = { showInfo = false },
                    modifier = Modifier.align(Alignment.End),
                ) { Text("关闭") }
            }
        }
    }
}

private fun normalizeEduUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val candidate = if (trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true)
    ) {
        trimmed
    } else {
        "https://$trimmed"
    }
    val uri = runCatching { Uri.parse(candidate) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase()
    val host = uri.host
    if (scheme != "http" && scheme != "https") return null
    if (host.isNullOrBlank()) return null
    if (!host.contains('.') && host != "localhost") return null
    return candidate
}

private fun clearEduLoginData(context: android.content.Context, webView: WebView) {
    runCatching { CookieManager.getInstance().removeAllCookies(null) }
    runCatching { CookieManager.getInstance().flush() }
    runCatching { WebStorage.getInstance().deleteAllData() }
    runCatching { webView.clearCache(true) }
    runCatching { webView.clearHistory() }
}
