package com.facealarm.data.repository

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.facealarm.data.db.toRecord
import com.facealarm.domain.model.Conclusion
import com.facealarm.domain.model.DomainError
import com.facealarm.domain.model.DomainResult
import com.facealarm.domain.model.RecordId
import com.facealarm.domain.model.VerificationRecord
import com.facealarm.domain.policy.VerificationPolicy
import com.facealarm.domain.repository.VerificationRecordRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

class VerificationRecordRepositoryImpl(
    private val db: () -> SQLiteDatabase,
) : VerificationRecordRepository {

    private val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 16)

    override fun observeRecent(limit: Int): Flow<List<VerificationRecord>> =
        changes.map { queryRecent(limit) }.onStart { emit(queryRecent(limit)) }

    override suspend fun append(record: VerificationRecord): DomainResult<RecordId> {
        if (record.conclusion == Conclusion.FORCED_CLOSE &&
            record.ringElapsedMs < VerificationPolicy.FORCE_CLOSE_AFTER_MS
        ) {
            return DomainResult.Err(DomainError.ForceCloseNotAllowed)
        }
        val similarity = record.similarityPercent
        val reason = record.failureReason
        val stoppedAt = record.stoppedAtEpochMs
        val values = ContentValues().apply {
            put("alarm_id", record.alarmId.value)
            put("session_id", record.sessionId.value)
            put("occurred_at", record.occurredAtEpochMs)
            put("conclusion", record.conclusion.name)
            if (similarity == null) putNull("similarity_percent") else put("similarity_percent", similarity)
            if (reason == null) putNull("failure_reason") else put("failure_reason", reason.name)
            put("ring_elapsed_ms", record.ringElapsedMs)
            if (stoppedAt == null) putNull("stopped_at") else put("stopped_at", stoppedAt)
            put("threshold_percent", record.thresholdPercent)
        }
        val id = db().insertOrThrow(TABLE, null, values)
        changes.tryEmit(Unit)
        return DomainResult.Ok(RecordId(id))
    }

    override suspend fun delete(id: RecordId) {
        db().delete(TABLE, "id = ?", arrayOf(id.value.toString()))
        changes.tryEmit(Unit)
    }

    override suspend fun purgeOlderThan(days: Int, nowEpochMs: Long): Int {
        val cutoff = nowEpochMs - days.toLong() * 24 * 60 * 60 * 1000
        val removed = db().delete(TABLE, "occurred_at < ?", arrayOf(cutoff.toString()))
        if (removed > 0) changes.tryEmit(Unit)
        return removed
    }

    override suspend fun count(): Int =
        db().rawQuery("SELECT COUNT(*) FROM $TABLE", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }

    private fun queryRecent(limit: Int): List<VerificationRecord> =
        db().query(TABLE, null, null, null, null, null, "occurred_at DESC LIMIT $limit").use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.toRecord())
            }
        }

    private companion object {
        const val TABLE = "verification_record"
    }
}