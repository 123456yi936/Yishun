package com.facealarm.platform.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.facealarm.platform.PlatformGraph
import com.facealarm.platform.ringing.RingingForegroundService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class RescheduleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                PlatformGraph.require().scheduler.rescheduleAll()
            } finally {
                pending?.finish()
            }
        }
    }
}

class WatchdogReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val deps = PlatformGraph.require()
                val session = deps.sessions.activeAny() ?: return@launch
                if (!RingingForegroundService.isRunning) {
                    RingingForegroundService.start(context, session.alarmId)
                } else {
                    deps.scheduler.scheduleWatchdog()
                }
            } finally {
                pending?.finish()
            }
        }
    }

    companion object {
        const val ACTION = "com.facealarm.action.WATCHDOG_TICK"
    }
}