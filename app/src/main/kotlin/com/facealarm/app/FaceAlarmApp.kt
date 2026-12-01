package com.facealarm.app

import android.app.Application
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.facealarm.app.ringing.RingingVerifyActivity
import com.facealarm.data.db.FaceAlarmDatabase
import com.facealarm.data.event.EventJournalImpl
import com.facealarm.data.repository.AlarmRepositoryImpl
import com.facealarm.data.repository.FaceTemplateRepositoryImpl
import com.facealarm.data.repository.RingingSessionRepositoryImpl
import com.facealarm.data.repository.ThresholdConfigRepositoryImpl
import com.facealarm.data.repository.VerificationRecordRepositoryImpl
import com.facealarm.data.secure.TemplateCipher
import com.facealarm.data.work.RetentionWorker
import com.facealarm.domain.repository.Clock
import com.facealarm.domain.usecase.AlarmUseCases
import com.facealarm.domain.usecase.SessionFinalizer
import com.facealarm.domain.usecase.ThresholdUseCases
import com.facealarm.platform.PlatformDependencies
import com.facealarm.platform.PlatformGraph
import com.facealarm.platform.alarm.AlarmSchedulerAdapter
import com.facealarm.platform.ml.ModelSelfCheck
import com.facealarm.platform.work.ScheduleGuardWorker
import java.time.ZoneId
import java.util.concurrent.TimeUnit

class AppContainer(val app: Application) {

    val prefs get() = app.getSharedPreferences("face_alarm_prefs", android.content.Context.MODE_PRIVATE)

    val clock: Clock = object : Clock {
        override fun nowEpochMs(): Long = System.currentTimeMillis()
        override fun elapsedRealtimeMs(): Long = android.os.SystemClock.elapsedRealtime()
    }

    val database = FaceAlarmDatabase(app)
    val cipher = TemplateCipher()

    val journal = EventJournalImpl(
        db = { database.writableDatabase },
        clock = { System.currentTimeMillis() },
    )
    val alarms = AlarmRepositoryImpl { database.writableDatabase }
    val templates = FaceTemplateRepositoryImpl(app, { database.writableDatabase }, cipher, clock, journal)
    val sessions = RingingSessionRepositoryImpl { database.writableDatabase }
    val records = VerificationRecordRepositoryImpl { database.writableDatabase }

    val thresholds = ThresholdConfigRepositoryImpl(app)
    val thresholdUseCases = ThresholdUseCases(thresholds, journal, clock)

    val modelAvailable: Boolean by lazy { ModelSelfCheck.hasBundledModel(app) }

    val scheduler = AlarmSchedulerAdapter(app)

    private val zoneProvider: () -> ZoneId = { ZoneId.systemDefault() }

    val finalizer = SessionFinalizer(alarms, sessions, records, scheduler, clock, thresholds, zoneProvider)

    val useCases = AlarmUseCases(alarms, templates, scheduler, clock, journal, records, zoneProvider)

    fun toPlatformDependencies(): PlatformDependencies = PlatformDependencies(
        alarms = alarms,
        templates = templates,
        sessions = sessions,
        records = records,
        journal = journal,
        scheduler = scheduler,
        clock = clock,
        finalizer = finalizer,
        zoneProvider = zoneProvider,
        verifyActivityClass = RingingVerifyActivity::class.java,
    )
}

class FaceAlarmApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        PlatformGraph.install(container.toPlatformDependencies())
        ScheduleGuardWorker.schedule(this)
        scheduleRetention()
    }

    private fun scheduleRetention() {
        val request = PeriodicWorkRequestBuilder<RetentionWorker>(24, TimeUnit.HOURS).build()
        WorkManager.getInstance(this)
            .enqueueUniquePeriodicWork(RetentionWorker.UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}