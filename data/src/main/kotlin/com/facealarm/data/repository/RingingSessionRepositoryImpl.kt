package com.facealarm.data.repository

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.facealarm.data.db.toSession
import com.facealarm.domain.model.AlarmId
import com.facealarm.domain.model.RingingSession
import com.facealarm.domain.model.SessionId
import com.facealarm.domain.model.SessionState
import com.facealarm.domain.repository.RingingSessionRepository

class RingingSessionRepositoryImpl(
    private val db: () -> SQLiteDatabase,
) : RingingSessionRepository {

    override suspend fun activeForAlarm(alarmId: AlarmId): RingingSession? =
        queryOne("alarm_id = ? AND state IN ('TRIGGERED','RINGING_LOCKED','RINGING_UNLOCKED')", arrayOf(alarmId.value.toString()))

    override suspend fun activeAny(): RingingSession? =
        queryOne("state IN ('TRIGGERED','RINGING_LOCKED','RINGING_UNLOCKED')", null)

    override suspend fun create(
        alarmId: AlarmId,
        templateVersion: Int,
        startedWallMs: Long,
    ): RingingSession {
        val values = ContentValues().apply {
            put("alarm_id", alarmId.value)
            put("state", SessionState.TRIGGERED.name)
            put("template_version_at_start", templateVersion)
            put("accumulated_ring_ms", 0L)
            putNull("segment_start_mono_ms")
            put("started_wall_ms", startedWallMs)
            put("last_resume_wall_ms", startedWallMs)
        }
        val id = db().insertOrThrow(TABLE, null, values)
        return RingingSession(
            id = SessionId(id),
            alarmId = alarmId,
            state = SessionState.TRIGGERED,
            templateVersionAtStart = templateVersion,
            accumulatedRingMs = 0L,
            segmentStartMonoMs = null,
            startedWallMs = startedWallMs,
            lastResumeWallMs = startedWallMs,
        )
    }

    override suspend fun updateState(sessionId: SessionId, state: SessionState) {
        val values = ContentValues().apply { put("state", state.name) }
        db().update(TABLE, values, "id = ?", arrayOf(sessionId.value.toString()))
    }

    override suspend fun updateDuration(
        sessionId: SessionId,
        accumulatedMs: Long,
        segmentStartMonoMs: Long?,
    ) {
        val values = ContentValues().apply {
            put("accumulated_ring_ms", accumulatedMs)
            if (segmentStartMonoMs == null) putNull("segment_start_mono_ms") else put("segment_start_mono_ms", segmentStartMonoMs)
        }
        db().update(TABLE, values, "id = ?", arrayOf(sessionId.value.toString()))
    }

    override suspend fun finish(sessionId: SessionId, state: SessionState) {
        val values = ContentValues().apply {
            put("state", state.name)
            putNull("segment_start_mono_ms")
        }
        db().update(TABLE, values, "id = ?", arrayOf(sessionId.value.toString()))
    }

    private fun queryOne(selection: String, args: Array<String>?): RingingSession? =
        db().query(TABLE, null, selection, args, null, null, "id DESC LIMIT 1").use { cursor ->
            if (cursor.moveToFirst()) cursor.toSession() else null
        }

    private companion object {
        const val TABLE = "ringing_session"
    }
}