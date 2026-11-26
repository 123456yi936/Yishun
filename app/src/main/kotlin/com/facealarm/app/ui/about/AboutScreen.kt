package com.facealarm.app.ui.about

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.facealarm.app.AppContainer
import com.facealarm.app.ui.components.SectionHeader
import com.facealarm.app.ui.theme.Dimens
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var confirmReset by remember { mutableStateOf(false) }
    var resetMessage by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("关于与隐私") },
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
                .padding(horizontal = Dimens.ScreenPadding)
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(Dimens.Space16))
            SectionHeader(
                title = "人脸闹钟",
                subtitle = "版本 1.0.0 · 相似度需达到 80% 才能停铃",
            )
            Spacer(Modifier.height(Dimens.Space24))
            Text("隐私说明", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(Dimens.Space8))
            Text(
                text = "人脸模板仅加密保存在本机私有目录，验证画面在内存中即采即弃。" +
                    "本应用未申请网络权限，因此不存在上传人脸的通道。" +
                    "验证记录保留 90 天，可逐条删除；强制关闭记录不可篡改。",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(Dimens.Space24))
            Text("人脸引擎", style = MaterialTheme.typography.titleMedium)
            Text(
                text = if (container.modelAvailable) {
                    "已加载 MobileFaceNet 深度模型（全端侧推理）"
                } else {
                    "当前为演示模式（未打包深度模型），使用几何纹理特征比对，准确度有限"
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(Dimens.Space24))
            Text("重置人脸模板", style = MaterialTheme.typography.titleMedium)
            Text(
                "重置后全部闹钟将显示「待重新录制人脸」，需要重新采集才能创建或开启闹钟。",
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = { confirmReset = true }) {
                Text("重置人脸模板", color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(Dimens.Space32))
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("重置人脸模板？") },
            text = { Text("全部闹钟将无法正常停铃，直到重新录入本人人脸。此操作会写入事件日志。") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        container.templates.clear("user_reset")
                        resetMessage = "人脸模板已重置"
                    }
                    confirmReset = false
                }) { Text("确认重置", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("取消") } },
        )
    }

    resetMessage?.let { text ->
        AlertDialog(
            onDismissRequest = { resetMessage = null },
            title = { Text("提示") },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { resetMessage = null }) { Text("知道了") } },
        )
    }
}