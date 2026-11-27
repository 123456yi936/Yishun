package com.facealarm.app.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.facealarm.app.AppContainer
import com.facealarm.app.ui.components.PrimaryButton
import com.facealarm.app.ui.components.SectionHeader
import com.facealarm.app.ui.theme.Dimens
import com.facealarm.domain.model.AlarmDraft
import com.facealarm.domain.model.AlarmId
import com.facealarm.domain.model.DomainError
import com.facealarm.domain.model.DomainResult
import com.facealarm.domain.model.RepeatRule
import kotlinx.coroutines.launch
import java.time.DayOfWeek

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditorScreen(
    container: AppContainer,
    alarmId: Long?,
    onDone: () -> Unit,
    onNeedTemplate: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf(false) }
    var hour by remember { mutableIntStateOf(7) }
    var minute by remember { mutableIntStateOf(0) }
    var label by remember { mutableStateOf("") }
    var repeatChoice by remember { mutableIntStateOf(1) }
    var days by remember { mutableStateOf(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)) }
    var message by remember { mutableStateOf<String?>(null) }
    var needTemplate by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (alarmId != null) {
            val alarm = container.alarms.getById(AlarmId(alarmId))
            if (alarm != null) {
                hour = alarm.hour
                minute = alarm.minute
                label = alarm.label
                val repeat = alarm.repeat
                repeatChoice = when (repeat) {
                    RepeatRule.Once -> 0
                    RepeatRule.Daily -> 1
                    is RepeatRule.Weekly -> 2
                }
                if (repeat is RepeatRule.Weekly) days = repeat.days
            }
        }
        loaded = true
    }

    val title = if (alarmId == null) "新建闹钟" else "编辑闹钟"

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        if (!loaded) {
            Box(modifier = Modifier.fillMaxSize().padding(padding))
            return@Scaffold
        }

        val timeState = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = true)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.ScreenPadding),
        ) {
            SectionHeader(
                title = title,
                subtitle = "保存后立即生效，需本人人脸才能停止响铃",
            )
            Spacer(Modifier.height(Dimens.Space24))

            TimePicker(state = timeState)

            Spacer(Modifier.height(Dimens.Space16))
            Text("重复", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(Dimens.Space8))
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space8)) {
                FilterChip(selected = repeatChoice == 0, onClick = { repeatChoice = 0 }, label = { Text("仅一次") })
                FilterChip(selected = repeatChoice == 1, onClick = { repeatChoice = 1 }, label = { Text("每天") })
                FilterChip(selected = repeatChoice == 2, onClick = { repeatChoice = 2 }, label = { Text("自定义") })
            }

            if (repeatChoice == 2) {
                Spacer(Modifier.height(Dimens.Space8))
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.Space4)) {
                    DayOfWeek.entries.forEach { day ->
                        val name = when (day) {
                            DayOfWeek.MONDAY -> "一"
                            DayOfWeek.TUESDAY -> "二"
                            DayOfWeek.WEDNESDAY -> "三"
                            DayOfWeek.THURSDAY -> "四"
                            DayOfWeek.FRIDAY -> "五"
                            DayOfWeek.SATURDAY -> "六"
                            DayOfWeek.SUNDAY -> "日"
                        }
                        FilterChip(
                            selected = day in days,
                            onClick = { days = if (day in days) days - day else days + day },
                            label = { Text(name) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(Dimens.Space16))
            OutlinedTextField(
                value = label,
                onValueChange = { if (it.length <= 20) label = it },
                label = { Text("标签（可选，最多 20 字）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(Dimens.Space24))
            PrimaryButton(
                text = "保存闹钟",
                onClick = {
                    scope.launch {
                        val repeat = when (repeatChoice) {
                            0 -> RepeatRule.Once
                            1 -> RepeatRule.Daily
                            else -> RepeatRule.Weekly(days)
                        }
                        val result = container.useCases.save(
                            AlarmDraft(
                                id = alarmId?.let { AlarmId(it) },
                                hour = timeState.hour,
                                minute = timeState.minute,
                                label = label,
                                repeat = repeat,
                            ),
                        )
                        when (result) {
                            is DomainResult.Ok<*> -> onDone()
                            is DomainResult.Err -> {
                                message = result.error.message
                                needTemplate = result.error == DomainError.TemplateMissing ||
                                    result.error == DomainError.TemplateUnreadable
                            }
                        }
                    }
                },
            )

            if (alarmId != null) {
                Spacer(Modifier.height(Dimens.Space12))
                TextButton(
                    onClick = {
                        scope.launch {
                            container.useCases.delete(AlarmId(alarmId))
                            onDone()
                        }
                    },
                ) {
                    Text("删除这个闹钟", color = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.height(Dimens.Space32))
        }
    }

    if (message != null) {
        AlertDialog(
            onDismissRequest = { message = null },
            confirmButton = {
                TextButton(onClick = {
                    val goCapture = needTemplate
                    message = null
                    needTemplate = false
                    if (goCapture) onNeedTemplate()
                }) { Text(if (needTemplate) "去录入" else "知道了") }
            },
            dismissButton = { TextButton(onClick = { message = null }) { Text("取消") } },
            title = { Text("提示") },
            text = { Text(message ?: "") },
        )
    }
}