package com.facealarm.domain.repository

import com.facealarm.domain.model.Alarm
import com.facealarm.domain.model.AlarmEvent
import com.facealarm.domain.model.AlarmId
import com.facealarm.domain.model.DomainResult
import com.facealarm.domain.model.FaceTemplate
import com.facealarm.domain.model.FailureReason
import com.facealarm.domain.model.LastResult
import com.facealarm.domain.model.RecordId
import com.facealarm.domain.model.RingingSession
import com.facealarm.domain.model.SessionId
import com.facealarm.domain.model.SessionState
import com.facealarm.domain.model.TemplateState
import com.facealarm.domain.model.VerificationRecord
import kotlinx.coroutines.flow.Flow

interface AlarmRepository {
    fun observeAll(): Flow<List<Alarm>>
    suspend fun getAll(): List<Alarm>
    suspend fun getById(id: AlarmId): Alarm?
    suspend fun insert(alarm: Alarm): AlarmId
    suspend fun update(alarm: Alarm)
    suspend fun delete(id: AlarmId)
    suspend fun setEnabled(id: AlarmId, enabled: Boolean)
    suspend fun listEnabled(): List<Alarm>
    suspend fun updateLastResult(id: AlarmId, result: LastResult)
    suspend fun bumpTemplateVersionForAll(version: Int)
    suspend fun hasEnabledAt(hour: Int, minute: Int, excludeId: AlarmId?): Boolean
}

interface FaceTemplateRepository {
    suspend fun current(): TemplateState
    suspend fun save(embedding: FloatArray, qualityPassed: Boolean): DomainResult<FaceTemplate>
    suspend fun clear(reason: String)
}

interface RingingSessionRepository {
    suspend fun activeForAlarm(alarmId: AlarmId): RingingSession?
    suspend fun activeAny(): RingingSession?
    suspend fun create(alarmId: AlarmId, templateVersion: Int, startedWallMs: Long): RingingSession
    suspend fun updateState(sessionId: SessionId, state: SessionState)
    suspend fun updateDuration(sessionId: SessionId, accumulatedMs: Long, segmentStartMonoMs: Long?)
    suspend fun finish(sessionId: SessionId, state: SessionState)
}

interface VerificationRecordRepository {
    fun observeRecent(limit: Int): Flow<List<VerificationRecord>>
    suspend fun append(record: VerificationRecord): DomainResult<RecordId>
    suspend fun delete(id: RecordId)
    suspend fun purgeOlderThan(days: Int, nowEpochMs: Long): Int
    suspend fun count(): Int
}

interface AlarmScheduler {
    fun schedule(alarmId: AlarmId, atEpochMs: Long, label: String)
    fun cancel(alarmId: AlarmId)
    suspend fun rescheduleAll()
    fun cancelWatchdog()
    fun scheduleWatchdog()
}

interface Clock {
    fun nowEpochMs(): Long
    fun elapsedRealtimeMs(): Long
}

interface EventJournal {
    suspend fun append(event: AlarmEvent)
}

/** 停铃阈值的运行时配置源（默认 80、范围 60–95）。 */
interface ThresholdConfigRepository {
    fun observe(): Flow<Int>
    suspend fun current(): Int
    suspend fun update(value: Int): DomainResult<Int>
}

data class VerificationOutcome(
    val passed: Boolean,
    val similarityPercent: Double?,
    val failureReason: FailureReason?,
    val latencyMs: Long,
    val thresholdPercent: Int = 80,
)

interface FaceVerificationGateway {
    suspend fun verify(sessionTemplateVersion: Int): VerificationOutcome
}