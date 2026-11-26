package com.facealarm.platform.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.facealarm.domain.model.AlarmEvent
import com.facealarm.domain.model.AlarmEventType
import com.facealarm.domain.model.AlarmId
import com.facealarm.domain.model.LastResult
import com.facealarm.domain.policy.VerificationPolicy
import com.facealarm.platform.PlatformGraph
import com.facealarm.platform.ringing.RingingForegroundService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = AlarmId(intent.getLongExtra(EXTRA_ALARM_ID, -1L))
        if (alarmId.value <= 0L) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                handle(context, alarmId)
            } finally {
                pending?.finish()
            }
        }
    }

    private suspend fun handle(context: Context, alarmId: AlarmId) {
        val deps = PlatformGraph.require()
        val alarm = deps.alarms.getById(alarmId) ?: return
        val planned = alarm.nextTriggerAtEpochMs
        if (!alarm.enabled || planned == null) {
            deps.scheduler.cancel(alarmId)
            return
        }

        val now = deps.clock.nowEpochMs()
        val lateMs = now - planned
        if (lateMs > VerificationPolicy.MISSED_TRIGGER_AFTER_MS) {
            deps.alarms.updateLastResult(alarmId, LastResult.MISSED)
            deps.journal.append(
                AlarmEvent(
                    type = AlarmEventType.MISSED_TRIGGER,
                    atEpochMs = now,
                    alarmId = alarmId.value,
                    numericValue = lateMs,
                ),
            )
            val rescheduled = com.facealarm.domain.policy.NextTriggerCalculator.next(
                nowEpochMs = now + 1_000L,
                hour = alarm.hour,
                minute = alarm.minute,
                rule = alarm.repeat,
                zone = deps.zoneProvider(),
            )
            deps.alarms.update(
                alarm.copy(
                    nextTriggerAtEpochMs = rescheduled,
                    lastResult = LastResult.MISSED,
                ),
            )
            if (rescheduled != null) deps.scheduler.schedule(alarmId, rescheduled, alarm.label)
            return
        }

        val existing = deps.sessions.activeForAlarm(alarmId)
        if (existing == null) {
            RingingForegroundService.start(context, alarmId)
        }
    }

    companion object {
        const val ACTION_TRIGGER = "com.facealarm.action.ALARM_TRIGGER"
        const val EXTRA_ALARM_ID = "alarm_id"
    }
}