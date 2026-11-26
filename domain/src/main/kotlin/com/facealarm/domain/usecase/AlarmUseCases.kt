package com.facealarm.domain.usecase

import com.facealarm.domain.model.Alarm
import com.facealarm.domain.model.AlarmDraft
import com.facealarm.domain.model.AlarmEvent
import com.facealarm.domain.model.AlarmEventType
import com.facealarm.domain.model.AlarmId
import com.facealarm.domain.model.DomainError
import com.facealarm.domain.model.DomainResult
import com.facealarm.domain.model.RepeatRule
import com.facealarm.domain.model.TemplateState
import com.facealarm.domain.policy.NextTriggerCalculator
import com.facealarm.domain.repository.AlarmRepository
import com.facealarm.domain.repository.AlarmScheduler
import com.facealarm.domain.repository.Clock
import com.facealarm.domain.repository.EventJournal
import com.facealarm.domain.repository.FaceTemplateRepository
import com.facealarm.domain.repository.VerificationRecordRepository
import java.time.ZoneId

class AlarmUseCases(
    private val alarms: AlarmRepository,
    private val templates: FaceTemplateRepository,
    private val scheduler: AlarmScheduler,
    private val clock: Clock,
    private val journal: EventJournal,
    private val records: VerificationRecordRepository,
    private val zoneProvider: () -> ZoneId,
) {

    suspend fun save(draft: AlarmDraft): DomainResult<AlarmId> {
        if (draft.hour !in 0..23 || draft.minute !in 0..59) return DomainResult.Err(DomainError.InvalidTime)
        if (draft.label.isNotBlank() && draft.label.trim().isEmpty()) {
            return DomainResult.Err(DomainError.LabelBlank)
        }
        val label = draft.label.trim()
        if (label.length > 20) return DomainResult.Err(DomainError.LabelTooLong)

        val template = templates.current()
        val templateVersion = when (template) {
            is TemplateState.Available -> template.template.version
            TemplateState.Missing -> return DomainResult.Err(DomainError.TemplateMissing)
            is TemplateState.Unreadable -> return DomainResult.Err(DomainError.TemplateUnreadable)
        }

        if (draft.repeat is RepeatRule.Weekly && draft.repeat.days.isEmpty()) {
            return DomainResult.Err(DomainError.InvalidTime)
        }

        if (alarms.hasEnabledAt(draft.hour, draft.minute, draft.id)) {
            return DomainResult.Err(DomainError.ConflictSameMinute)
        }

        val next = NextTriggerCalculator.next(
            nowEpochMs = clock.nowEpochMs(),
            hour = draft.hour,
            minute = draft.minute,
            rule = draft.repeat,
            zone = zoneProvider(),
        ) ?: return DomainResult.Err(DomainError.ExpiredOneShot)

        val existing = draft.id?.let { alarms.getById(it) }
        val alarm = Alarm(
            id = existing?.id ?: AlarmId(0L),
            hour = draft.hour,
            minute = draft.minute,
            label = label,
            repeat = draft.repeat,
            enabled = true,
            nextTriggerAtEpochMs = next,
            lastResult = existing?.lastResult ?: com.facealarm.domain.model.LastResult.NONE,
            templateVersion = templateVersion,
            soundUri = draft.soundUri,
        )

        var createdId: AlarmId? = null
        var updatedExisting = false
        try {
            if (existing == null) {
                createdId = alarms.insert(alarm)
            } else {
                alarms.update(alarm.copy(id = existing.id))
                updatedExisting = true
            }
            scheduler.schedule(alarm.id.let { if (it.value == 0L) createdId ?: it else it }, next, label)
        } catch (t: Throwable) {
            when {
                createdId != null -> alarms.delete(createdId)
                updatedExisting -> existing?.let { alarms.update(it) }
            }
            return DomainResult.Err(DomainError.ScheduleFailed)
        }

        val finalId = createdId ?: alarm.id
        journal.append(
            AlarmEvent(
                type = if (existing == null) AlarmEventType.ALARM_CREATED else AlarmEventType.ALARM_UPDATED,
                atEpochMs = clock.nowEpochMs(),
                alarmId = finalId.value,
            ),
        )
        return DomainResult.Ok(finalId)
    }

    suspend fun setEnabled(id: AlarmId, enabled: Boolean): DomainResult<Unit> {
        val alarm = alarms.getById(id) ?: return DomainResult.Err(DomainError.ScheduleFailed)
        if (!enabled) {
            alarms.setEnabled(id, false)
            scheduler.cancel(id)
            journal.append(AlarmEvent(AlarmEventType.ALARM_UPDATED, clock.nowEpochMs(), alarmId = id.value))
            return DomainResult.Ok(Unit)
        }

        val template = templates.current()
        if (template !is TemplateState.Available) {
            return DomainResult.Err(
                if (template is TemplateState.Unreadable) DomainError.TemplateUnreadable else DomainError.TemplateMissing,
            )
        }
        if (alarms.hasEnabledAt(alarm.hour, alarm.minute, id)) {
            return DomainResult.Err(DomainError.ConflictSameMinute)
        }
        val next = NextTriggerCalculator.next(
            nowEpochMs = clock.nowEpochMs(),
            hour = alarm.hour,
            minute = alarm.minute,
            rule = alarm.repeat,
            zone = zoneProvider(),
        ) ?: return DomainResult.Err(DomainError.ExpiredOneShot)

        alarms.update(alarm.copy(enabled = true, nextTriggerAtEpochMs = next, templateVersion = template.template.version))
        scheduler.schedule(id, next, alarm.label)
        return DomainResult.Ok(Unit)
    }

    suspend fun delete(id: AlarmId) {
        alarms.delete(id)
        scheduler.cancel(id)
        journal.append(AlarmEvent(AlarmEventType.ALARM_DELETED, clock.nowEpochMs(), alarmId = id.value))
    }

    suspend fun purgeOldRecords(): Int =
        records.purgeOlderThan(com.facealarm.domain.policy.VerificationPolicy.RECORD_RETENTION_DAYS, clock.nowEpochMs())
}