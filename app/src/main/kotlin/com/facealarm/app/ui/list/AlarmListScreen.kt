package com.facealarm.app.ui.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.facealarm.app.AppContainer
import com.facealarm.app.ui.components.AlarmCard
import com.facealarm.app.ui.components.EmptyState
import com.facealarm.app.ui.components.InlineTextAction
import com.facealarm.app.ui.theme.Dimens
import com.facealarm.domain.model.Alarm
import com.facealarm.domain.model.DomainResult
import com.facealarm.domain.model.TemplateState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmListScreen(
    container: AppContainer,
    onCreate: () -> Unit,
    onEdit: (Long) -> Unit,
    onCapture: () -> Unit,
    onRecords: () -> Unit,
    onAbout: () -> Unit,
    onSettings: () -> Unit,
) {
    val alarms by container.alarms.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    var templateState by remember { mutableStateOf<TemplateState>(TemplateState.Missing) }
    var message by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var threshold by remember { mutableStateOf(80) }

    LaunchedEffect(Unit) {
        templateState = container.templates.current()
        threshold = container.thresholdUseCases.readCurrent()
        loading = false
    }

    val templateUsable = templateState is TemplateState.Available

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(text = "我的闹钟", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            text = "验证相似度需达到 $threshold% 才能停铃",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    InlineTextAction(text = "记录", onClick = onRecords)
                    InlineTextAction(text = "设置", onClick = onSettings)
                    InlineTextAction(text = "关于", onClick = onAbout)
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onCreate,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Filled.Add, contentDescription = "新建闹钟")
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = Dimens.ScreenPadding),
        ) {
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.padding(Dimens.Space24))
                return@Column
            }

            if (!templateUsable) {
                TemplateBanner(status = templateState, onCapture = onCapture)
                Spacer(Modifier.height(Dimens.Space16))
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    InlineTextAction(text = "更换本人模板", onClick = onCapture)
                }
            }

            if (alarms.isEmpty()) {
                EmptyState(
                    title = "还没有闹钟",
                    hint = "创建第一个闹钟，用本人人脸才能停止铃声",
                    actionText = "新建闹钟",
                    onAction = onCreate,
                    modifier = Modifier.padding(top = Dimens.Space32),
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(Dimens.Space12),
                    contentPadding = PaddingValues(top = Dimens.Space8, bottom = 96.dp),
                ) {
                    items(alarms, key = { it.id.value }) { alarm ->
                        AlarmListItem(
                            alarm = alarm,
                            templateUsable = templateUsable,
                            onToggle = { checked ->
                                scope.launch {
                                    when (val result = container.useCases.setEnabled(alarm.id, checked)) {
                                        is DomainResult.Err -> message = result.error.message
                                        is DomainResult.Ok<*> -> Unit
                                    }
                                }
                            },
                            onClick = { onEdit(alarm.id.value) },
                        )
                    }
                }
            }
        }
    }

    if (message != null) {
        AlertDialog(
            onDismissRequest = { message = null },
            confirmButton = { TextButton(onClick = { message = null }) { Text("知道了") } },
            title = { Text("提示") },
            text = { Text(message ?: "") },
        )
    }
}

@Composable
private fun AlarmListItem(
    alarm: Alarm,
    templateUsable: Boolean,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    AlarmCard(
        alarm = alarm,
        templateUsable = templateUsable,
        onToggle = onToggle,
        onClick = onClick,
    )
}

@Composable
private fun TemplateBanner(status: TemplateState, onCapture: () -> Unit) {
    val text = when (status) {
        TemplateState.Missing -> "尚未录入本人人脸，闹钟无法创建"
        is TemplateState.Unreadable -> "人脸模板已损坏，请重新录入"
        is TemplateState.Available -> ""
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        InlineTextAction(text = "录入本人人脸", onClick = onCapture)
    }
}