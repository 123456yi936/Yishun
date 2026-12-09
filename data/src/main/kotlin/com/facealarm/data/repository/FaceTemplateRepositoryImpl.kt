package com.facealarm.data.repository

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.facealarm.data.db.toTemplate
import com.facealarm.data.secure.EmbeddingCodec
import com.facealarm.data.secure.TemplateCipher
import com.facealarm.domain.model.AlarmEvent
import com.facealarm.domain.model.AlarmEventType
import com.facealarm.domain.model.DomainError
import com.facealarm.domain.model.DomainResult
import com.facealarm.domain.model.FaceTemplate
import com.facealarm.domain.model.TemplateId
import com.facealarm.domain.model.TemplateState
import com.facealarm.domain.policy.CalibrationTable
import com.facealarm.domain.repository.Clock
import com.facealarm.domain.repository.EventJournal
import com.facealarm.domain.repository.FaceTemplateRepository
import java.io.File

class FaceTemplateRepositoryImpl(
    context: Context,
    private val db: () -> SQLiteDatabase,
    private val cipher: TemplateCipher,
    private val clock: Clock,
    private val journal: EventJournal,
) : FaceTemplateRepository {

    private val directory: File = File(context.filesDir, "templates").apply { mkdirs() }

    override suspend fun current(): TemplateState {
        val cursor = db().query(TABLE, null, "id = 1", null, null, null, null)
        val template = cursor.use { if (it.moveToFirst()) it.toTemplate() else null }
            ?: return TemplateState.Missing
        val iv = db().query(TABLE, arrayOf("iv"), "id = 1", null, null, null, null).use {
            if (it.moveToFirst()) it.getString(0) else return TemplateState.Unreadable("missing iv")
        }
        val file = File(directory, template.blobName)
        if (!file.exists()) return TemplateState.Unreadable("template blob missing")
        val plain = cipher.decrypt(file.readBytes(), iv) ?: return TemplateState.Unreadable("template decrypt failed")
        val embedding = runCatching { EmbeddingCodec.decode(plain) }
            .getOrElse { return TemplateState.Unreadable("template decode failed") }
        if (embedding.size < 64) {
            return TemplateState.Unreadable("template dimension ${embedding.size}")
        }
        return TemplateState.Available(template, embedding)
    }

    override suspend fun save(embedding: FloatArray, qualityPassed: Boolean): DomainResult<FaceTemplate> {
        if (!qualityPassed) return DomainResult.Err(DomainError.TemplateQualityFailed)
        if (embedding.size < 64) {
            return DomainResult.Err(DomainError.TemplateQualityFailed)
        }

        val old = db().query(TABLE, arrayOf("id", "version", "blob_name"), "id = 1", null, null, null, null).use {
            if (it.moveToFirst()) Triple(it.getLong(0), it.getInt(1), it.getString(2)) else null
        }
        val nextVersion = (old?.second ?: 0) + 1
        val blobName = "template_v$nextVersion.bin"
        val payload = cipher.encrypt(EmbeddingCodec.encode(embedding))
        val file = File(directory, blobName)
        file.writeBytes(payload.cipherBytes)

        val now = clock.nowEpochMs()
        val database = db()
        database.beginTransaction()
        try {
            val values = ContentValues().apply {
                put("id", 1)
                put("singleton", 1)
                put("version", nextVersion)
                put("created_at", now)
                put("quality_passed", 1)
                put("embedding_dim", embedding.size)
                put("blob_name", blobName)
                put("iv", payload.ivBase64)
                put("tag", "")
                put("feature_schema_version", 2)
            }
            database.insertWithOnConflict(TABLE, null, values, SQLiteDatabase.CONFLICT_REPLACE)
            val bump = ContentValues().apply { put("template_version", nextVersion) }
            database.update("alarm", bump, null, null)
            database.setTransactionSuccessful()
        } finally {
            database.endTransaction()
        }

        old?.third?.let { oldName ->
            if (oldName != blobName) File(directory, oldName).delete()
        }

        journal.append(AlarmEvent(AlarmEventType.TEMPLATE_SAVED, now, numericValue = nextVersion.toLong()))
        return DomainResult.Ok(
            FaceTemplate(
                id = TemplateId(1L),
                version = nextVersion,
                createdAtEpochMs = now,
                qualityPassed = true,
                embeddingDim = embedding.size,
                blobName = blobName,
                featureSchemaVersion = 2,
            ),
        )
    }

    override suspend fun clear(reason: String) {
        val now = clock.nowEpochMs()
        db().delete(TABLE, "id = 1", null)
        directory.listFiles()?.forEach { if (it.name.startsWith("template_v")) it.delete() }
        journal.append(
            AlarmEvent(
                type = AlarmEventType.TEMPLATE_CLEARED,
                atEpochMs = now,
                detail = if (reason.isBlank()) "user_reset" else "user_reset",
            ),
        )
    }

    private companion object {
        const val TABLE = "face_template"
    }
}