package com.facealarm.platform.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.facealarm.domain.model.AlarmId
import com.facealarm.domain.model.AlarmEvent
import com.facealarm.domain.model.AlarmEventType
import com.facealarm.domain.repository.AlarmScheduler
import com.facealarm.platform.PlatformGraph
import kotlinx.coroutines.runBlocking

class AlarmSchedulerAdapter(
    private val context: Context,
) : AlarmScheduler {

    private val alarmManager: AlarmManager? =
        context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    override fun schedule(alarmId: AlarmId, atEpochMs: Long, label: String) {
        val manager = alarmManager ?: return
        val operation = triggerPendingIntent(alarmId)
        val showIntent = showPendingIntent(alarmId, label)
        val info = AlarmManager.AlarmClockInfo(atEpochMs, showIntent)

        val exactAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            manager.canScheduleExactAlarms()
        } else {
            true
        }

        if (exactAllowed) {
            manager.setAlarmClock(info, operation)
        } else {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atEpochMs, operation)
            recordEvent(AlarmEventType.EXACT_ALARM_UNAVAILABLE, alarmId, atEpochMs)
        }
    }

    override fun cancel(alarmId: AlarmId) {
        alarmManager?.cancel(triggerPendingIntent(alarmId))
    }

    override suspend fun rescheduleAll() {
        val deps = PlatformGraph.require()
        deps.alarms.listEnabled().forEach { alarm ->
            val next = alarm.nextTriggerAtEpochMs ?: return@forEach
            schedule(alarm.id, next, alarm.label)
        }
        recordEvent(AlarmEventType.SCHEDULE_REPAIRED, null, null)
    }

    override fun scheduleWatchdog() {
        val manager = alarmManager ?: return
        val at = System.currentTimeMillis() + 60_000L
        val operation = PendingIntent.getBroadcast(
            context,
            WATCHDOG_REQUEST,
            Intent(context, WatchdogReceiver::class.java).setAction(WatchdogReceiver.ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        manager.setAlarmClock(AlarmManager.AlarmClockInfo(at, operation), operation)
    }

    override fun cancelWatchdog() {
        alarmManager?.cancel(
            PendingIntent.getBroadcast(
                context,
                WATCHDOG_REQUEST,
                Intent(context, WatchdogReceiver::class.java).setAction(WatchdogReceiver.ACTION),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
    }

    fun triggerPendingIntent(alarmId: AlarmId): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            (alarmId.value * 31).toInt(),
            Intent(context, AlarmTriggerReceiver::class.java)
                .setAction(AlarmTriggerReceiver.ACTION_TRIGGER)
                .putExtra(AlarmTriggerReceiver.EXTRA_ALARM_ID, alarmId.value)
                .setData(Uri.parse("facealarm://trigger/${alarmId.value}")),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun showPendingIntent(alarmId: AlarmId, label: String): PendingIntent =
        PendingIntent.getActivity(
            context,
            (alarmId.value * 37).toInt(),
            Intent(context, PlatformGraph.require().verifyActivityClass)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("alarm_id", alarmId.value)
                .putExtra("alarm_label", label),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun recordEvent(type: AlarmEventType, alarmId: AlarmId?, at: Long?) {
        val journal = PlatformGraph.require().journal
        runBlocking {
            journal.append(
                AlarmEvent(
                    type = type,
                    atEpochMs = System.currentTimeMillis(),
                    alarmId = alarmId?.value,
                    numericValue = at,
                ),
            )
        }
    }

    private companion object {
        const val WATCHDOG_REQUEST = 901
    }
}