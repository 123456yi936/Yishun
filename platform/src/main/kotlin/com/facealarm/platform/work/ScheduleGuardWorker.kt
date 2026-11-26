package com.facealarm.platform.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.facealarm.domain.model.AlarmEvent
import com.facealarm.domain.model.AlarmEventType
import com.facealarm.platform.PlatformGraph
import com.facealarm.platform.ringing.RingingForegroundService
import java.util.concurrent.TimeUnit

class ScheduleGuardWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val deps = PlatformGraph.require()
        val now = deps.clock.nowEpochMs()
        val enabled = deps.alarms.listEnabled()
        var repaired = 0

        for (alarm in enabled) {
            val next = alarm.nextTriggerAtEpochMs ?: continue
            if (now >= next && deps.sessions.activeForAlarm(alarm.id) == null) {
                val late = now - next
                if (late <= com.facealarm.domain.policy.VerificationPolicy.MISSED_TRIGGER_AFTER_MS) {
                    RingingForegroundService.start(applicationContext, alarm.id)
                } else {
                    val recomputed = com.facealarm.domain.policy.NextTriggerCalculator.next(
                        nowEpochMs = now + 1_000L,
                        hour = alarm.hour,
                        minute = alarm.minute,
                        rule = alarm.repeat,
                        zone = deps.zoneProvider(),
                    )
                    deps.alarms.update(alarm.copy(nextTriggerAtEpochMs = recomputed))
                    if (recomputed != null) deps.scheduler.schedule(alarm.id, recomputed, alarm.label)
                }
                repaired++
            }
        }

        if (repaired > 0) {
            deps.journal.append(
                AlarmEvent(
                    type = AlarmEventType.SCHEDULE_REPAIRED,
                    atEpochMs = now,
                    numericValue = repaired.toLong(),
                ),
            )
        }
        return Result.success()
    }

    companion object {
        private const val UNIQUE_NAME = "schedule-guard"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ScheduleGuardWorker>(15, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}