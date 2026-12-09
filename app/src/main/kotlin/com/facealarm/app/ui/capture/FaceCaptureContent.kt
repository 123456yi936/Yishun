package com.facealarm.app.ui.capture

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.facealarm.app.AppContainer
import com.facealarm.app.ui.components.PrimaryButton
import com.facealarm.app.ui.theme.Dimens
import com.facealarm.domain.model.DomainResult
import com.facealarm.domain.model.FailureReason
import com.facealarm.domain.model.TemplateState
import com.facealarm.domain.policy.QualityGate
import com.facealarm.domain.policy.QualityVerdict
import com.facealarm.domain.policy.SimilarityScorer
import com.facealarm.domain.policy.VerificationPolicy
import com.facealarm.platform.camera.CameraController
import com.facealarm.platform.ml.ModelSelfCheck
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * 可复用的人脸采集内容：权限 + 预览 + 采集引导（质量状态+进度，不展示实时相似度）。
 * 供 OnboardingFlow 内嵌使用（无 Scaffold，可放入任意容器）。
 */
@Composable
fun FaceCaptureContent(
    container: AppContainer,
    onCaptured: () -> Unit,
    modifier: Modifier = Modifier,
    previewHeight: Int = 320,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var status by remember { mutableStateOf("请正对镜头，保持面部完整入镜") }
    var saving by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var templateState by remember { mutableStateOf<TemplateState>(TemplateState.Missing) }

    LaunchedEffect(Unit) {
        templateState = container.templates.current()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> hasPermission = granted }

    LaunchedEffect(hasPermission) {
        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val controller = remember { CameraController(context, ModelSelfCheck.createEmbedder(context)) }
    DisposableEffect(Unit) {
        onDispose { controller.stop() }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = status,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(Dimens.Space12))

        if (!hasPermission) {
            Text(
                text = "需要相机权限才能录入人脸，请前往系统设置开启",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.height(Dimens.Space12))
            PrimaryButton(text = "请求相机权限", onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) })
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(previewHeight.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(Dimens.Radius28)),
            ) {
                AndroidView(
                    factory = { ctx -> PreviewView(ctx).also { preview -> controller.start(lifecycleOwner, preview) } },
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(40.dp)
                        .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(Dimens.Radius28)),
                )
            }

            Spacer(Modifier.height(Dimens.Space8))
            Text(
                text = "采集方式：${controller.embedderName}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Dimens.Space12))

            PrimaryButton(
                text = if (saving) "采集中… ${(progress * 100).toInt()}%" else if (templateState is TemplateState.Available) "重新录入本人人脸" else "开始录入人脸",
                enabled = !saving,
                onClick = {
                    scope.launch {
                        saving = true
                        progress = 0f
                        status = "请正对镜头并轻微转头，采集约 5 秒…"
                        controller.clear()
                        controller.warmUp()
                        val total = VerificationPolicy.CAPTURE_WINDOW_MS
                        var elapsed = 0L
                        val step = 200L
                        while (elapsed < total) {
                            delay(step)
                            elapsed += step
                            progress = (elapsed.toFloat() / total).coerceIn(0f, 1f)
                            controller.peekLatestQuality()?.let { quality ->
                                when (val verdict = QualityGate.check(quality)) {
                                    is QualityVerdict.Ok ->
                                        status = "请保持正对镜头（${(progress * 100).toInt()}%）"
                                    is QualityVerdict.Rejected -> status = verdict.reason.message()
                                }
                            }
                        }
                        val frames = controller.snapshotAndClear()
                        val usable = frames.filter { it.quality == QualityVerdict.Ok && it.embedding != null }
                        if (usable.size < 3) {
                            val reason = (frames.lastOrNull()?.quality as? QualityVerdict.Rejected)?.reason
                                ?: FailureReason.FaceNotDetected
                            status = "采集失败：" + reason.message()
                            saving = false
                            return@launch
                        }
                        val spoofCount = usable.count { it.liveness?.spoofSuspected == true }
                        if (spoofCount * 2 >= usable.size) {
                            status = "疑似照片或屏幕翻拍，请用本人面部真实拍摄"
                            saving = false
                            return@launch
                        }
                        val embeddings = usable.mapNotNull { it.embedding }
                        val coherent = embeddings.zipWithNext().all { (a, b) ->
                            runCatching { SimilarityScorer.cosine(a, b) }.getOrDefault(0.0) > 0.55
                        }
                        if (!coherent) {
                            status = "画面中的人脸不一致，请保持本人独自入镜"
                            saving = false
                            return@launch
                        }
                        when (val result = container.templates.save(average(embeddings), qualityPassed = true)) {
                            is DomainResult.Ok<*> -> {
                                status = "模板已加密保存"
                                onCaptured()
                            }
                            is DomainResult.Err -> status = result.error.message
                        }
                        saving = false
                    }
                },
            )
            Spacer(Modifier.height(Dimens.Space8))
            Text(
                text = "人脸模板仅加密保存在本机，采集画面不落盘、不上传。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun average(vectors: List<FloatArray>): FloatArray {
    val dim = vectors.first().size
    val sum = DoubleArray(dim)
    vectors.forEach { v -> for (i in 0 until dim) sum[i] += v[i].toDouble() }
    val avg = FloatArray(dim) { i -> (sum[i] / vectors.size).toFloat() }
    var norm = 0.0
    avg.forEach { norm += it.toDouble() * it }
    norm = sqrt(norm).coerceAtLeast(1e-8)
    return FloatArray(dim) { i -> (avg[i] / norm).toFloat() }
}