package com.facealarm.domain.usecase

import com.facealarm.domain.model.AlarmEvent
import com.facealarm.domain.model.AlarmEventType
import com.facealarm.domain.model.DomainError
import com.facealarm.domain.model.DomainResult
import com.facealarm.domain.policy.VerificationThresholdPolicy
import com.facealarm.domain.repository.Clock
import com.facealarm.domain.repository.EventJournal
import com.facealarm.domain.repository.ThresholdConfigRepository

class ThresholdUseCases(
    private val thresholds: ThresholdConfigRepository,
    private val journal: EventJournal,
    private val clock: Clock,
) {

    suspend fun readCurrent(): Int = thresholds.current()

    suspend fun change(newValue: Int, confirmed: Boolean): DomainResult<Int> {
        if (!confirmed) return DomainResult.Err(DomainError.ThresholdChangeUnconfirmed)
        if (VerificationThresholdPolicy.requireInRange(newValue) is DomainResult.Err) {
            return DomainResult.Err(DomainError.InvalidThreshold)
        }
        val old = thresholds.current()
        val result = thresholds.update(newValue)
        if (result is DomainResult.Ok<*>) {
            journal.append(
                AlarmEvent(
                    type = AlarmEventType.THRESHOLD_CHANGED,
                    atEpochMs = clock.nowEpochMs(),
                    numericValue = newValue.toLong(),
                    detail = "$old->$newValue",
                ),
            )
        }
        return result
    }
}