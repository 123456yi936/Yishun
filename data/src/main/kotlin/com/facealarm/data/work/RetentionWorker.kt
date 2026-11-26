package com.facealarm.data.work

import android.content.Context
import android.content.ContentValues
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.facealarm.data.db.FaceAlarmDatabase
import com.facealarm.domain.policy.VerificationPolicy
import java.io.File

class RetentionWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val db = FaceAlarmDatabase(applicationContext).writableDatabase
        val now = System.currentTimeMillis()
        val cutoff = now - VerificationPolicy.RECORD_RETENTION_DAYS.toLong() * 24 * 60 * 60 * 1000

        val removed = db.delete("verification_record", "occurred_at < ?", arrayOf(cutoff.toString()))

        val templateDir = File(applicationContext.filesDir, "templates")
        val activeBlob = db.rawQuery("SELECT blob_name FROM face_template WHERE id = 1", null).use {
            if (it.moveToFirst()) it.getString(0) else null
        }
        var purgedBlobs = 0
        templateDir.listFiles()?.forEach { file ->
            if (file.name != activeBlob) {
                if (file.delete()) purgedBlobs++
            }
        }

        if (removed > 0 || purgedBlobs > 0) {
            val values = ContentValues().apply {
                put("type", "RETENTION_PURGED")
                put("at", now)
                put("numeric_value", removed.toLong())
                put("detail", "blobs=$purgedBlobs")
            }
            db.insert("alarm_event", null, values)
        }
        return Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "retention-worker"
    }
}