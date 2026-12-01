package com.facealarm.domain.usecase

import com.facealarm.domain.model.Alarm
import com.facealarm.domain.model.Conclusion
import com.facealarm.domain.model.LastResult
import com.facealarm.domain.model.RecordId
import com.facealarm.domain.model.SessionId
import com.facealarm.domain.model.SessionState
import com.facealarm.domain.model.VerificationRecord
import com.facealarm.domain.model.getOrNull
import com.facealarm.domain.policy.NextTriggerCalculator
import com.facealarm.domain.repository.AlarmRepository
import com.facealarm.domain.repository.AlarmScheduler
import com.facealarm.domain.repository.Clock
import com.facealarm.domain.repository.RingingSessionRepository
import com.facealarm.domain.repository.ThresholdConfigRepository
import com.facealarm.domain.repository.VerificationOutcome
import com.facealarm.domain.repository.VerificationRecordRepository
import java.time.ZoneId

class SessionFinalizer(
    private val alarms: AlarmRepository,
    private val sessions: RingingSessionRepository,
    private val records: VerificationRecordRepository,
    private val scheduler: AlarmScheduler,
    private val clock: Clock,
    private val thresholds: ThresholdConfigRepository,
    private val zoneProvider: () -> ZoneId,
) {

    suspend fun finish(
        alarm: Alarm,
        sessionId: SessionId,
        conclusion: Conclusion,
        outcome: VerificationOutcome?,
        ringElapsedMs: Long,
    ): RecordId? {
        val now = clock.nowEpochMs()
        val threshold = thresholds.current()
        val state = when (conclusion) {
            Conclusion.PASSED -> SessionState.VERIFIED
            Conclusion.FORCED_CLOSE -> SessionState.FORCE_CLOSED
            Conclusion.REJECTED -> SessionState.CANCELLED
            Conclusion.MISSED -> SessionState.CANCELLED
        }
        sessions.finish(sessionId, state)

        val record = VerificationRecord(
            id = RecordId(0L),
            alarmId = alarm.id,
            sessionId = sessionId,
            occurredAtEpochMs = now,
            conclusion = conclusion,
            similarityPercent = outcome?.similarityPercent,
            failureReason = outcome?.failureReason,
            ringElapsedMs = ringElapsedMs,
            stoppedAtEpochMs = now,
            thresholdPercent = threshold,
        )
        val recordId = records.append(record).getOrNull()

        val lastResult = when (conclusion) {
            Conclusion.PASSED -> LastResult.PASSED
            Conclusion.FORCED_CLOSE -> LastResult.FORCED_CLOSE
            Conclusion.REJECTED -> LastResult.REJECTED
            Conclusion.MISSED -> LastResult.MISSED
        }

        if (alarm.repeat is com.facealarm.domain.model.RepeatRule.Once) {
            alarms.update(alarm.copy(enabled = false, nextTriggerAtEpochMs = null, lastResult = lastResult))
        } else {
            val next = NextTriggerCalculator.next(now + 1_000L, alarm.hour, alarm.minute, alarm.repeat, zoneProvider())
            alarms.update(alarm.copy(enabled = next != null, nextTriggerAtEpochMs = next, lastResult = lastResult))
            if (next != null) scheduler.schedule(alarm.id, next, alarm.label) else scheduler.cancel(alarm.id)
        }
        scheduler.cancelWatchdog()
        return recordId
    }
}