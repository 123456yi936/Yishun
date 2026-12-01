package com.facealarm.app.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.facealarm.app.AppContainer
import com.facealarm.app.ui.capture.FaceCaptureContent
import com.facealarm.app.ui.components.PrimaryButton
import com.facealarm.app.ui.components.SectionHeader
import com.facealarm.app.ui.theme.Dimens
import com.facealarm.domain.model.AlarmDraft
import com.facealarm.domain.model.DomainResult
import com.facealarm.domain.model.RepeatRule
import com.facealarm.platform.permission.PermissionGateway
import kotlinx.coroutines.launch

@Composable
fun OnboardingFlow(
    container: AppContainer,
    onFinished: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val gateway = remember { PermissionGateway(context) }
    var step by remember { mutableIntStateOf(0) }
    var showSkipConfirm by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var threshold by remember { mutableIntStateOf(container.thresholdUseCasesValue()) }

    var status by remember { mutableStateOf(gateway.status()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.ScreenPadding, vertical = Dimens.Space32),
    ) {
        Text("第 ${step + 1} / 3 步", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(Dimens.Space16))

        when (step) {
            0 -> {
                SectionHeader(
                    title = "授予必要权限",
                    subtitle = "闹钟需要在锁屏与静音状态下响铃，并打开相机完成人脸验证。",
                )
                Spacer(Modifier.height(Dimens.Space16))
                PermissionRow("相机", status.cameraGranted)
                PermissionRow("通知", status.notificationsGranted)
                PermissionRow("精确闹钟", status.exactAlarmGranted)
                PermissionRow("全屏通知", status.fullScreenGranted)
                PermissionRow("忽略电池优化", status.batteryOptimizationIgnored)
                Spacer(Modifier.height(Dimens.Space16))
                TextButton(onClick = {
                    runCatching { context.startActivity(gateway.appSettingsIntent()) }
                    status = gateway.status()
                }) { Text("前往系统设置授权") }
                Spacer(Modifier.height(Dimens.Space16))
                PrimaryButton(text = "下一步", onClick = { status = gateway.status(); step = 1 })
            }

            1 -> {
                SectionHeader(
                    title = "录入本人人脸",
                    subtitle = "全应用只维护一份本人模板，所有闹钟共享。可直接在下方开始录入，无需退出引导。",
                )
                Spacer(Modifier.height(Dimens.Space16))
                FaceCaptureContent(
                    container = container,
                    onCaptured = {
                        message = "录入完成，可以继续下一步"
                        step = 2
                    },
                )
                Spacer(Modifier.height(Dimens.Space16))
                TextButton(onClick = { step = 2 }) { Text("稍后录入，先继续") }
            }

            else -> {
                SectionHeader(
                    title = "创建第一个闹钟",
                    subtitle = "响铃后完成人脸验证（相似度需达到当前阈值 $threshold%）即可停铃。",
                )
                Spacer(Modifier.height(Dimens.Space16))
                PrimaryButton(text = "创建 7:00 示例闹钟", onClick = {
                    scope.launch {
                        val result = container.useCases.save(
                            AlarmDraft(hour = 7, minute = 0, label = "起床", repeat = RepeatRule.Daily),
                        )
                        when (result) {
                            is DomainResult.Ok<*> -> onFinished()
                            is DomainResult.Err -> message = result.error.message
                        }
                    }
                })
                Spacer(Modifier.height(Dimens.Space12))
                TextButton(onClick = { onFinished() }) { Text("稍后再说，直接进入") }
            }
        }

        Spacer(Modifier.height(Dimens.Space24))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { showSkipConfirm = true }) { Text("跳过引导") }
        }
    }

    if (showSkipConfirm) {
        AlertDialog(
            onDismissRequest = { showSkipConfirm = false },
            title = { Text("跳过引导？") },
            text = { Text("跳过引导将无法保证闹钟正常响铃与人脸验证，确定继续？") },
            confirmButton = {
                TextButton(onClick = { showSkipConfirm = false; onFinished() }) { Text("仍然跳过") }
            },
            dismissButton = { TextButton(onClick = { showSkipConfirm = false }) { Text("继续引导") } },
        )
    }

    message?.let { text ->
        AlertDialog(
            onDismissRequest = { message = null },
            title = { Text("提示") },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("知道了") } },
        )
    }
}

private fun AppContainer.thresholdUseCasesValue(): Int =
    kotlinx.coroutines.runBlocking { thresholdUseCases.readCurrent() }

@Composable
private fun PermissionRow(name: String, granted: Boolean) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            text = if (granted) "已授予" else "未授予",
            style = MaterialTheme.typography.bodyMedium,
            color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
    }
}