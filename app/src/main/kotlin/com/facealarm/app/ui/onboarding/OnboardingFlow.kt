package com.facealarm.app.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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

    var status by remember { mutableStateOf(gateway.status()) }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = Dimens.ScreenPadding, vertical = Dimens.Space48),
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
                    subtitle = "全应用只维护一份本人模板，所有闹钟共享。更换模板会立即作用于全部闹钟。",
                )
                Spacer(Modifier.height(Dimens.Space16))
                Text(
                    "请回到主界面点击「录入本人人脸」，正对镜头完成采集。模板将加密保存在本机，不会上传。",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(Dimens.Space24))
                PrimaryButton(text = "我已完成录入", onClick = { step = 2 })
            }

            else -> {
                SectionHeader(
                    title = "创建第一个闹钟",
                    subtitle = "响铃后完成人脸验证（相似度 ≥80%）即可停铃。",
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

        Spacer(Modifier.weight(1f))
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
            confirmButton = { TextButton(onClick = { message = null; step = 1 }) { Text("去录入") } },
            dismissButton = { TextButton(onClick = { message = null }) { Text("取消") } },
        )
    }
}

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