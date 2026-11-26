package com.facealarm.data.event

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.facealarm.domain.model.AlarmEvent
import com.facealarm.domain.model.AlarmEventType
import com.facealarm.domain.repository.EventJournal

class EventJournalImpl(
    private val db: () -> SQLiteDatabase,
    private val clock: () -> Long,
) : EventJournal {

    override suspend fun append(event: AlarmEvent) {
        val detail = event.detail
        if (detail != null && Redactor.isSensitive(detail)) {
            write(AlarmEventType.LOG_REDACTION_HIT, clock(), null, null, null, "redacted")
            return
        }
        write(event.type, event.atEpochMs, event.alarmId, event.sessionId, event.numericValue, detail)
    }

    private fun write(
        type: AlarmEventType,
        at: Long,
        alarmId: Long?,
        sessionId: Long?,
        numeric: Long?,
        detail: String?,
    ) {
        val values = ContentValues().apply {
            put("type", type.name)
            put("at", at)
            if (alarmId == null) putNull("alarm_id") else put("alarm_id", alarmId)
            if (sessionId == null) putNull("session_id") else put("session_id", sessionId)
            if (numeric == null) putNull("numeric_value") else put("numeric_value", numeric)
            if (detail == null) putNull("detail") else put("detail", detail)
        }
        db().insert("alarm_event", null, values)
    }
}

object Redactor {

    private val sensitiveKeys = listOf("image", "bitmap", "path", "feature", "embedding", "frame", "jpeg")

    fun isSensitive(value: String): Boolean {
        val lower = value.lowercase()
        return sensitiveKeys.any { lower.contains(it) }
    }

    fun filter(values: Map<String, String>): Map<String, String> =
        values.filterKeys { key -> !isSensitive(key) }
}