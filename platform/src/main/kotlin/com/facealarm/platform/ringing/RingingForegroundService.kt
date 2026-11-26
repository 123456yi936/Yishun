package com.facealarm.platform.ringing

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import com.facealarm.domain.model.Alarm
import com.facealarm.domain.model.AlarmId
import com.facealarm.domain.model.AlarmEvent
import com.facealarm.domain.model.AlarmEventType
import com.facealarm.domain.model.SessionId
import com.facealarm.domain.model.SessionState
import com.facealarm.domain.policy.RingDurationTracker
import com.facealarm.domain.policy.VerificationPolicy
import com.facealarm.platform.PlatformGraph
import com.facealarm.platform.audio.AudioVibrateGateway
import com.facealarm.platform.notification.RingingNotificationGateway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class RingingForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var audio: AudioVibrateGateway
    private lateinit var notifier: RingingNotificationGateway
    private var tracker: RingDurationTracker? = null
    private var sessionId: SessionId? = null
    private var alarm: Alarm? = null
    private var tickJob: Job? = null
    private var lastPersistedMs = 0L
    private var unlockedAnnounced = false

    override fun onCreate() {
        super.onCreate()
        audio = AudioVibrateGateway(this)
        notifier = RingingNotificationGateway(this)
        isRunning = true
        instance = this
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val alarmId = AlarmId(intent?.getLongExtra(EXTRA_ALARM_ID, -1L) ?: -1L)
        if (alarmId.value <= 0L) {
            stopSelf()
            return START_NOT_STICKY
        }

        val placeholder = notifier.build(alarmId, "--:--", "闹钟", unlocked = false, elapsedText = "0 秒")
        startForeground(
            RingingNotificationGateway.NOTIFICATION_ID,
            placeholder,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )

        if (tickJob == null) {
            scope.launch { begin(alarmId) }
        }
        return START_REDELIVER_INTENT
    }

    private suspend fun begin(alarmId: AlarmId) {
        val deps = PlatformGraph.require()
        val loaded = deps.alarms.getById(alarmId)
        if (loaded == null) {
            stopSelf()
            return
        }
        alarm = loaded

        val session = deps.sessions.activeForAlarm(alarmId)
            ?: deps.sessions.create(alarmId, loaded.templateVersion, deps.clock.nowEpochMs())
        sessionId = session.id

        tracker = RingDurationTracker(session.accumulatedRingMs, session.segmentStartMonoMs).apply {
            resume(deps.clock.elapsedRealtimeMs())
        }
        deps.sessions.updateState(session.id, SessionState.RINGING_LOCKED)
        deps.journal.append(
            AlarmEvent(
                type = AlarmEventType.RINGING_STARTED,
                atEpochMs = deps.clock.nowEpochMs(),
                alarmId = alarmId.value,
                sessionId = session.id.value,
            ),
        )

        if (!audio.start()) {
            scope.launch {
                var attempts = 0
                while (attempts < 3 && !audio.isPlaying) {
                    delay(2_000)
                    audio.start()
                    attempts++
                }
            }
        }
        deps.scheduler.scheduleWatchdog()
        startTicking()
    }

    private fun startTicking() {
        val deps = PlatformGraph.require()
        tickJob = scope.launch {
            while (isActive) {
                val mono = deps.clock.elapsedRealtimeMs()
                val elapsed = tracker?.elapsedMs(mono) ?: 0L
                val unlocked = elapsed >= VerificationPolicy.FORCE_CLOSE_AFTER_MS
                val current = alarm ?: break

                notifier.build(
                    alarmId = current.id,
                    timeText = current.displayTime,
                    label = current.displayLabel,
                    unlocked = unlocked,
                    elapsedText = formatElapsed(elapsed),
                ).let { notification ->
                    val manager = getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager
                    manager.notify(RingingNotificationGateway.NOTIFICATION_ID, notification)
                }

                if (unlocked && !unlockedAnnounced) {
                    unlockedAnnounced = true
                    sessionId?.let { deps.sessions.updateState(it, SessionState.RINGING_UNLOCKED) }
                }

                if (elapsed - lastPersistedMs >= 10_000L) {
                    lastPersistedMs = elapsed
                    sessionId?.let { deps.sessions.updateDuration(it, elapsed, tracker?.segmentStart()) }
                }

                delay(1_000)
            }
        }
    }

    fun currentElapsedMs(): Long = tracker?.elapsedMs(PlatformGraph.require().clock.elapsedRealtimeMs()) ?: 0L

    fun currentSessionId(): SessionId? = sessionId

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (sessionId == null) stopSelf()
    }

    override fun onDestroy() {
        tickJob?.cancel()
        audio.stop()
        notifier.cancel()
        scope.cancel()
        isRunning = false
        instance = null
        super.onDestroy()
    }

    private fun formatElapsed(ms: Long): String {
        val totalSeconds = ms / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return "$minutes 分 $seconds 秒"
    }

    companion object {
        const val EXTRA_ALARM_ID = "alarm_id"
        @Volatile
        var isRunning: Boolean = false
            private set
        @Volatile
        var instance: RingingForegroundService? = null
            private set

        fun start(context: Context, alarmId: AlarmId) {
            val intent = Intent(context, RingingForegroundService::class.java)
                .putExtra(EXTRA_ALARM_ID, alarmId.value)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, RingingForegroundService::class.java))
        }
    }
}