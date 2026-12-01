package com.facealarm.app.ui.ringing

import androidx.camera.view.PreviewView
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.facealarm.app.AppContainer
import com.facealarm.app.ui.components.LowEmphasisAction
import com.facealarm.app.ui.components.PrimaryButton
import com.facealarm.app.ui.theme.Dimens
import com.facealarm.domain.model.Alarm
import com.facealarm.domain.model.AlarmId
import com.facealarm.domain.model.Conclusion
import com.facealarm.domain.model.TemplateState
import com.facealarm.domain.policy.SimilarityScorer
import com.facealarm.domain.policy.VerificationPolicy
import com.facealarm.domain.repository.VerificationOutcome
import com.facealarm.platform.camera.CameraController
import com.facealarm.platform.ml.ModelSelfCheck
import com.facealarm.platform.ringing.RingingForegroundService
import com.facealarm.platform.verify.FaceVerificationServiceImpl
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun RingingVerifyScreen(
    container: AppContainer,
    alarmId: AlarmId,
    onFinished: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var alarm by remember { mutableStateOf<Alarm?>(null) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var outcome by remember { mutableStateOf<VerificationOutcome?>(null) }
    var verifying by remember { mutableStateOf(false) }
    var showForceClose by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf("请正对镜头，完成活体验证") }
    var liveSimilarity by remember { mutableStateOf<Double?>(null) }
    var templateEmbedding by remember { mutableStateOf<FloatArray?>(null) }

    val controller = remember { CameraController(context, ModelSelfCheck.createEmbedder(context)) }
    DisposableEffect(Unit) {
        onDispose { controller.stop() }
    }

    LaunchedEffect(Unit) {
        alarm = container.alarms.getById(alarmId)
        while (isActive) {
            elapsed = RingingForegroundService.instance?.currentElapsedMs()
                ?: container.sessions.activeForAlarm(alarmId)?.accumulatedRingMs
                ?: elapsed
            if (alarm == null) alarm = container.alarms.getById(alarmId)
            delay(1_000)
        }
    }

    LaunchedEffect(Unit) {
        val state = container.templates.current()
        if (state is TemplateState.Available) templateEmbedding = state.embedding
        controller.warmUp()
        while (isActive) {
            val target = templateEmbedding
            val embedding = controller.peekLatestUsable()?.embedding
            liveSimilarity = if (target != null && embedding != null) {
                runCatching {
                    SimilarityScorer.scorePercent(SimilarityScorer.cosine(target, embedding))
                }.getOrNull()
            } else {
                null
            }
            delay(180)
        }
    }

    val unlocked = elapsed >= VerificationPolicy.FORCE_CLOSE_AFTER_MS

    val finishWith: (Conclusion, VerificationOutcome?) -> Unit = { conclusion, result ->
        scope.launch {
            val currentAlarm = alarm ?: container.alarms.getById(alarmId)
            val session = container.sessions.activeForAlarm(alarmId)
            if (currentAlarm != null && session != null) {
                container.finalizer.finish(currentAlarm, session.id, conclusion, result, elapsed)
            }
            RingingForegroundService.stop(context)
            onFinished()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = Dimens.ScreenPadding, vertical = Dimens.Space48),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top,
    ) {
        Text(
            text = alarm?.displayTime ?: "--:--",
            style = MaterialTheme.typography.displayLarge,
            textAlign = TextAlign.Center,
        )
        Text(
            text = (alarm?.displayLabel ?: "闹钟") + " · 已响铃 ${formatElapsed(elapsed)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Dimens.Space16))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(Dimens.Radius28)),
        ) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).also { preview -> controller.start(lifecycleOwner, preview) }
                },
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(44.dp)
                    .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(Dimens.Radius28)),
            )
        }

        Spacer(Modifier.height(Dimens.Space12))
        Text(
            text = "实时相似度：" + SimilarityScorer.percentToDisplay(liveSimilarity),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = hint,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )

        outcome?.let { result ->
            Spacer(Modifier.height(Dimens.Space8))
            val scoreText = "相似度 " + SimilarityScorer.percentToDisplay(result.similarityPercent) +
                "（阈值 ${result.thresholdPercent}%）"
            Text(
                text = if (result.passed) "$scoreText · 验证通过" else "$scoreText · ${
                    result.failureReason?.message() ?: "验证未通过"
                }",
                style = MaterialTheme.typography.titleMedium,
                color = if (result.passed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(Modifier.height(Dimens.Space16))
        PrimaryButton(
            text = if (verifying) "验证中…" else "开始验证",
            enabled = !verifying,
            onClick = {
                scope.launch {
                    verifying = true
                    outcome = null
                    hint = "请正对镜头并轻微转动头部"
                    controller.clear()
                    val session = container.sessions.activeForAlarm(alarmId)
                    val gateway = FaceVerificationServiceImpl(
                        controller,
                        container.templates,
                        container.clock,
                        container.thresholds,
                    )
                    val result = gateway.verify(session?.templateVersionAtStart ?: 0)
                    outcome = result
                    hint = if (result.passed) "验证通过" else "请重新验证"
                    verifying = false
                    if (result.passed) {
                        finishWith(Conclusion.PASSED, result)
                    }
                }
            },
        )

        if (unlocked) {
            Spacer(Modifier.height(Dimens.Space12))
            LowEmphasisAction(
                text = "放弃本次唤醒",
                onClick = { showForceClose = true },
            )
        } else {
            Spacer(Modifier.height(Dimens.Space12))
            Text(
                text = "响铃满 5 分钟后可选择放弃本次唤醒",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showForceClose) {
        AlertDialog(
            onDismissRequest = { showForceClose = false },
            title = { Text("放弃本次唤醒？") },
            text = { Text("本次唤醒将记为失败并保存记录，且无法撤销。确定放弃？") },
            confirmButton = {
                TextButton(onClick = {
                    showForceClose = false
                    if (elapsed >= VerificationPolicy.FORCE_CLOSE_AFTER_MS) {
                        finishWith(Conclusion.FORCED_CLOSE, null)
                    }
                }) { Text("确定放弃", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showForceClose = false }) { Text("继续验证") }
            },
        )
    }
}

private fun formatElapsed(ms: Long): String {
    val total = ms / 1000
    val minutes = total / 60
    val seconds = total % 60
    return "$minutes 分 $seconds 秒"
}