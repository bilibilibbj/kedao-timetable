package com.kedao.timetable.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kedao.timetable.AppViewModel
import com.kedao.timetable.R
import com.kedao.timetable.ocr.OcrImageLoader
import com.kedao.timetable.ui.components.KedaoTopBar
import kotlinx.coroutines.launch

@Composable
fun OcrImportScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onReviewReady: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var sourceLabel by remember { mutableStateOf("") }
    var loadingImage by remember { mutableStateOf(false) }
    var recognizing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var useAi by rememberSaveable { mutableStateOf(false) }
    val aiConfigured = vm.isAiConfigured()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                loadingImage = true
                error = null
                try {
                    bitmap = OcrImageLoader.loadFromUri(context, uri)
                    sourceLabel = "相册图片"
                } catch (throwable: Throwable) {
                    bitmap = null
                    error = throwable.message ?: "无法读取这张图片，请换一张试试"
                } finally {
                    loadingImage = false
                }
            }
        }
    }

    fun loadSample() {
        scope.launch {
            loadingImage = true
            error = null
            try {
                bitmap = OcrImageLoader.loadFromAsset(context, "sample_timetable.png")
                sourceLabel = "示例课表"
            } catch (throwable: Throwable) {
                bitmap = null
                error = throwable.message ?: "示例图片加载失败"
            } finally {
                loadingImage = false
            }
        }
    }

    fun recognize() {
        val current = bitmap ?: return
        scope.launch {
            recognizing = true
            error = null
            try {
                val result = if (useAi) vm.recognizeImageWithAi(current) else vm.recognizeImage(current)
                val source = if (useAi) "AI 识别" else "图片识别"
                if (vm.beginReview(result, source)) {
                    onReviewReady()
                } else {
                    error = result.warnings.joinToString("\n").ifBlank {
                        "没有识别到课程。请换一张包含完整课表、文字更清晰的截图。"
                    }
                }
            } catch (throwable: Throwable) {
                error = "${if (useAi) "AI 识别失败" else "识别失败"}：${throwable.message ?: "请稍后重试"}"
            } finally {
                recognizing = false
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            KedaoTopBar(
                title = if (useAi) "AI 识别" else "图片识别",
                subtitle = if (useAi) "图片会发送到你配置的服务商" else "本机 OCR · 图片不会上传",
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
                "上传课表截图",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (useAi) {
                    "由你在设置中配置的 AI 视觉模型识别课表并返回结构化课程。图片会发送到该服务商，结果仍可逐门核对。"
                } else {
                    "课岛会在手机上识别文字，再按星期表头和节次位置还原课程。识别结果可以逐门核对。"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))

            Text("识别方式", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = !useAi,
                    onClick = {
                        useAi = false
                        error = null
                    },
                    label = { Text("本地 OCR") },
                    enabled = !recognizing && !loadingImage,
                )
                FilterChip(
                    selected = useAi,
                    onClick = {
                        useAi = true
                        error = null
                    },
                    label = { Text("AI 识别") },
                    enabled = !recognizing && !loadingImage,
                )
            }
            if (useAi) {
                Spacer(Modifier.height(8.dp))
                if (!aiConfigured) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    painterResource(R.drawable.ic_error),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "请先到 设置 → AI 识别 填写服务商地址、模型和 API Key。",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            TextButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.align(Alignment.End),
                            ) {
                                Text("去设置")
                            }
                        }
                    }
                } else {
                    Text(
                        "当前模型：${vm.settings.aiModel} · 服务商：${vm.settings.aiBaseUrl}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(18.dp))

            val currentBitmap = bitmap
            if (currentBitmap == null) {
                val outlineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .drawBehind {
                            drawRoundRect(
                                color = outlineColor,
                                cornerRadius = CornerRadius(24.dp.toPx()),
                                style = Stroke(
                                    width = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12.dp.toPx(), 8.dp.toPx())),
                                ),
                            )
                        }
                        .clickable(enabled = !loadingImage && !recognizing) {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_add_photo_alternate),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .padding(16.dp)
                                    .size(30.dp),
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "从相册选择课表截图",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "支持 PNG / JPG，建议保留完整的星期表头",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box {
                        Image(
                            bitmap = currentBitmap.asImageBitmap(),
                            contentDescription = "已选择的课表图片",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 180.dp, max = 380.dp)
                                .padding(8.dp),
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(12.dp),
                        ) {
                            Text(
                                sourceLabel.ifBlank { "课表图片" },
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !loadingImage && !recognizing,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                ) {
                    Icon(
                        painterResource(R.drawable.ic_photo_library),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("从相册选择", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { loadSample() },
                    enabled = !loadingImage && !recognizing,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                ) {
                    Icon(
                        painterResource(R.drawable.ic_auto_awesome),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("用示例图片", maxLines = 1)
                }
            }

            if (error != null) {
                Spacer(Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(18.dp),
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
                        Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Button(
                onClick = { recognize() },
                enabled = bitmap != null && !recognizing && !loadingImage && (!useAi || aiConfigured),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                if (recognizing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(if (useAi) "AI 正在识别…" else "正在识别文字…")
                } else {
                    Icon(
                        painterResource(R.drawable.ic_document_scanner),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("开始识别")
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
                        Text("提高识别准确率", style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(8.dp))
                    OcrTip("使用清晰、完整的课表截图，避免倾斜和遮挡。")
                    OcrTip("尽量包含“周一 … 周日”表头，以及左侧的节次或时间。")
                    OcrTip("如果截图里的作息时间与设置不同，先把「节次时间」改成一致，可避免漏识别。")
                    OcrTip("识别后可以逐门修改周次、节次和地点，再导入。")
                    OcrTip("选择 AI 识别时，图片会发送到你配置的服务商；选择本地 OCR 则不会上传图片。")
                    OcrTip("AI 识别需要支持图片输入的视觉模型；如果服务商或模型报错，可以切回本地 OCR。")
                }
            }
        }
    }
}

@Composable
private fun OcrTip(text: String) {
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
