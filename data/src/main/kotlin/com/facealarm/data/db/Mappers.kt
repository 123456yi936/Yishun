package com.facealarm.data.db

import android.content.ContentValues
import android.database.Cursor
import com.facealarm.domain.model.Alarm
import com.facealarm.domain.model.AlarmId
import com.facealarm.domain.model.Conclusion
import com.facealarm.domain.model.FailureReason
import com.facealarm.domain.model.FaceTemplate
import com.facealarm.domain.model.LastResult
import com.facealarm.domain.model.RecordId
import com.facealarm.domain.model.RepeatRule
import com.facealarm.domain.model.RingingSession
import com.facealarm.domain.model.SessionId
import com.facealarm.domain.model.SessionState
import com.facealarm.domain.model.TemplateId
import com.facealarm.domain.model.VerificationRecord
import java.time.DayOfWeek

object DaysMask {
    fun toMask(days: Set<DayOfWeek>): Int {
        var mask = 0
        for (day in days) mask = mask or (1 shl (day.value - 1))
        return mask
    }

    fun fromMask(mask: Int): Set<DayOfWeek> =
        DayOfWeek.entries.filter { mask and (1 shl (it.value - 1)) != 0 }.toSet()
}

fun Alarm.toValues(): ContentValues = ContentValues().apply {
    put("hour", hour)
    put("minute", minute)
    put("time_of_day_minutes", timeOfDayMinutes)
    put("label", label)
    when (val rule = repeat) {
        RepeatRule.Once -> {
            put("repeat_type", "ONCE")
            put("days_mask", 0)
        }
        RepeatRule.Daily -> {
            put("repeat_type", "DAILY")
            put("days_mask", 0)
        }
        is RepeatRule.Weekly -> {
            put("repeat_type", "WEEKLY")
            put("days_mask", DaysMask.toMask(rule.days))
        }
    }
    put("enabled", if (enabled) 1 else 0)
    if (nextTriggerAtEpochMs == null) putNull("next_trigger_at") else put("next_trigger_at", nextTriggerAtEpochMs)
    put("last_result", lastResult.name)
    put("template_version", templateVersion)
    if (soundUri == null) putNull("sound_uri") else put("sound_uri", soundUri)
}

fun Cursor.toAlarm(): Alarm {
    val repeatType = getString(getColumnIndexOrThrow("repeat_type"))
    val daysMask = getInt(getColumnIndexOrThrow("days_mask"))
    val repeat = when (repeatType) {
        "ONCE" -> RepeatRule.Once
        "WEEKLY" -> RepeatRule.Weekly(DaysMask.fromMask(daysMask))
        else -> RepeatRule.Daily
    }
    val nextIndex = getColumnIndexOrThrow("next_trigger_at")
    val soundIndex = getColumnIndexOrThrow("sound_uri")
    return Alarm(
        id = AlarmId(getLong(getColumnIndexOrThrow("id"))),
        hour = getInt(getColumnIndexOrThrow("hour")),
        minute = getInt(getColumnIndexOrThrow("minute")),
        label = getString(getColumnIndexOrThrow("label")),
        repeat = repeat,
        enabled = getInt(getColumnIndexOrThrow("enabled")) == 1,
        nextTriggerAtEpochMs = if (isNull(nextIndex)) null else getLong(nextIndex),
        lastResult = runCatching {
            LastResult.valueOf(getString(getColumnIndexOrThrow("last_result")))
        }.getOrDefault(LastResult.NONE),
        templateVersion = getInt(getColumnIndexOrThrow("template_version")),
        soundUri = if (isNull(soundIndex)) null else getString(soundIndex),
    )
}

fun Cursor.toTemplate(): FaceTemplate = FaceTemplate(
    id = TemplateId(getLong(getColumnIndexOrThrow("id"))),
    version = getInt(getColumnIndexOrThrow("version")),
    createdAtEpochMs = getLong(getColumnIndexOrThrow("created_at")),
    qualityPassed = getInt(getColumnIndexOrThrow("quality_passed")) == 1,
    embeddingDim = getInt(getColumnIndexOrThrow("embedding_dim")),
    blobName = getString(getColumnIndexOrThrow("blob_name")),
    featureSchemaVersion = getInt(getColumnIndexOrThrow("feature_schema_version")),
)

fun Cursor.toSession(): RingingSession {
    val segIndex = getColumnIndexOrThrow("segment_start_mono_ms")
    return RingingSession(
        id = SessionId(getLong(getColumnIndexOrThrow("id"))),
        alarmId = AlarmId(getLong(getColumnIndexOrThrow("alarm_id"))),
        state = SessionState.valueOf(getString(getColumnIndexOrThrow("state"))),
        templateVersionAtStart = getInt(getColumnIndexOrThrow("template_version_at_start")),
        accumulatedRingMs = getLong(getColumnIndexOrThrow("accumulated_ring_ms")),
        segmentStartMonoMs = if (isNull(segIndex)) null else getLong(segIndex),
        startedWallMs = getLong(getColumnIndexOrThrow("started_wall_ms")),
        lastResumeWallMs = getLong(getColumnIndexOrThrow("last_resume_wall_ms")),
    )
}

fun Cursor.toRecord(): VerificationRecord {
    val simIndex = getColumnIndexOrThrow("similarity_percent")
    val reasonIndex = getColumnIndexOrThrow("failure_reason")
    val stoppedIndex = getColumnIndexOrThrow("stopped_at")
    return VerificationRecord(
        id = RecordId(getLong(getColumnIndexOrThrow("id"))),
        alarmId = AlarmId(getLong(getColumnIndexOrThrow("alarm_id"))),
        sessionId = SessionId(getLong(getColumnIndexOrThrow("session_id"))),
        occurredAtEpochMs = getLong(getColumnIndexOrThrow("occurred_at")),
        conclusion = Conclusion.valueOf(getString(getColumnIndexOrThrow("conclusion"))),
        similarityPercent = if (isNull(simIndex)) null else getDouble(simIndex),
        failureReason = if (isNull(reasonIndex)) null else FailureReason.valueOf(getString(reasonIndex)),
        ringElapsedMs = getLong(getColumnIndexOrThrow("ring_elapsed_ms")),
        stoppedAtEpochMs = if (isNull(stoppedIndex)) null else getLong(stoppedIndex),
        thresholdPercent = getInt(getColumnIndexOrThrow("threshold_percent")),
    )
}