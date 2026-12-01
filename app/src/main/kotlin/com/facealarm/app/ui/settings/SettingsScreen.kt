package com.facealarm.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.facealarm.app.AppContainer
import com.facealarm.app.ui.components.PrimaryButton
import com.facealarm.app.ui.theme.Dimens
import com.facealarm.domain.model.DomainResult
import com.facealarm.domain.policy.VerificationPolicy
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var current by remember { mutableIntStateOf(VerificationPolicy.DEFAULT_STOP_THRESHOLD_PERCENT) }
    var sliderValue by remember { mutableFloatStateOf(VerificationPolicy.DEFAULT_STOP_THRESHOLD_PERCENT.toFloat()) }
    var confirmPending by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val value = container.thresholdUseCases.readCurrent()
        current = value
        sliderValue = value.toFloat()
        loaded = true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = Dimens.ScreenPadding),
        ) {
            Spacer(Modifier.height(Dimens.Space16))
            Text("停铃相似度阈值", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(Dimens.Space8))
            Text(
                text = "当前生效：${current}%（可调范围 ${VerificationPolicy.MIN_STOP_THRESHOLD_PERCENT}–${VerificationPolicy.MAX_STOP_THRESHOLD_PERCENT}%）",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = "调低阈值会让验证更容易通过，但也会降低安全性。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Dimens.Space16))
            Text(
                text = "${sliderValue.roundToInt()}%",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Slider(
                value = sliderValue,
                onValueChange = { sliderValue = it },
                valueRange = VerificationPolicy.MIN_STOP_THRESHOLD_PERCENT.toFloat()..
                    VerificationPolicy.MAX_STOP_THRESHOLD_PERCENT.toFloat(),
                steps = VerificationPolicy.MAX_STOP_THRESHOLD_PERCENT - VerificationPolicy.MIN_STOP_THRESHOLD_PERCENT - 1,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(Dimens.Space24))
            PrimaryButton(
                text = "保存阈值",
                enabled = loaded,
                onClick = { confirmPending = true },
            )
            Spacer(Modifier.height(Dimens.Space32))
        }
    }

    if (confirmPending) {
        val target = sliderValue.roundToInt()
        AlertDialog(
            onDismissRequest = { confirmPending = false },
            title = { Text("确认修改停铃阈值？") },
            text = {
                Text(
                    "将把停铃相似度阈值从 $current% 调整为 $target%。\n" +
                        "调低阈值会更容易通过验证，但可能降低安全性；此变更会记入日志。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmPending = false
                    scope.launch {
                        when (val result = container.thresholdUseCases.change(target, confirmed = true)) {
                            is DomainResult.Ok<*> -> {
                                current = target
                                message = "阈值已更新为 $target%"
                            }
                            is DomainResult.Err -> message = result.error.message
                        }
                    }
                }) { Text("确认修改", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmPending = false }) { Text("取消") } },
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