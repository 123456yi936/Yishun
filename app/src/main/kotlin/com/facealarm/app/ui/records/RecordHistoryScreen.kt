package com.facealarm.app.ui.records

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.facealarm.app.AppContainer
import com.facealarm.app.ui.theme.Dimens
import com.facealarm.domain.model.Conclusion
import com.facealarm.domain.model.VerificationRecord
import com.facealarm.domain.policy.SimilarityScorer
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordHistoryScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val records by container.records.observeRecent(200).collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    var pendingDelete by remember { mutableStateOf<VerificationRecord?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("验证记录") },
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
        if (records.isEmpty()) {
            Column(modifier = Modifier.fillMaxSize().padding(padding).padding(Dimens.ScreenPadding)) {
                Text("暂无验证记录", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "每次停铃与放弃都会留下记录，记录保留 90 天且不可编辑。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = Dimens.ScreenPadding),
                verticalArrangement = Arrangement.spacedBy(Dimens.Space12),
                contentPadding = PaddingValues(vertical = Dimens.Space16),
            ) {
                items(records, key = { it.id.value }) { record ->
                    RecordCard(record = record, onDelete = { pendingDelete = record })
                }
            }
        }
    }

    pendingDelete?.let { record ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除这条记录？") },
            text = { Text("记录删除后不可恢复，其余记录不受影响。") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { container.records.delete(record.id) }
                    pendingDelete = null
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun RecordCard(record: VerificationRecord, onDelete: () -> Unit) {
    val format = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA) }
    val conclusionText = when (record.conclusion) {
        Conclusion.PASSED -> "验证通过"
        Conclusion.REJECTED -> "验证未通过"
        Conclusion.FORCED_CLOSE -> "强制关闭"
        Conclusion.MISSED -> "错过"
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(modifier = Modifier.padding(Dimens.Space16)) {
            Text(text = format.format(Date(record.occurredAtEpochMs)), style = MaterialTheme.typography.titleMedium)
            Text(
                text = conclusionText + " · 相似度 " + SimilarityScorer.percentToDisplay(record.similarityPercent),
                style = MaterialTheme.typography.bodyMedium,
                color = if (record.conclusion == Conclusion.PASSED) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                },
            )
            record.failureReason?.let {
                Text(text = it.message(), style = MaterialTheme.typography.labelSmall)
            }
            Text(
                text = "响铃累计 " + formatDuration(record.ringElapsedMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
                Text("删除这条记录", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

private fun formatDuration(ms: Long): String {
    val total = ms / 1000
    val minutes = total / 60
    val seconds = total % 60
    return "$minutes 分 $seconds 秒"
}