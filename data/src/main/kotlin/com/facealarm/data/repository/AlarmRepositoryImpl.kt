package com.facealarm.data.repository

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.facealarm.data.db.toAlarm
import com.facealarm.data.db.toValues
import com.facealarm.domain.model.Alarm
import com.facealarm.domain.model.AlarmId
import com.facealarm.domain.model.LastResult
import com.facealarm.domain.repository.AlarmRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

class AlarmRepositoryImpl(
    private val db: () -> SQLiteDatabase,
) : AlarmRepository {

    private val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 16)

    override fun observeAll(): Flow<List<Alarm>> =
        changes.map { queryAll() }.onStart { emit(queryAll()) }.distinctUntilChanged()

    override suspend fun getAll(): List<Alarm> = queryAll()

    override suspend fun getById(id: AlarmId): Alarm? =
        db().query(TABLE, null, "id = ?", arrayOf(id.value.toString()), null, null, null).use { cursor ->
            if (cursor.moveToFirst()) cursor.toAlarm() else null
        }

    override suspend fun insert(alarm: Alarm): AlarmId {
        val rowId = db().insertOrThrow(TABLE, null, alarm.toValues())
        changes.tryEmit(Unit)
        return AlarmId(rowId)
    }

    override suspend fun update(alarm: Alarm) {
        db().update(TABLE, alarm.toValues(), "id = ?", arrayOf(alarm.id.value.toString()))
        changes.tryEmit(Unit)
    }

    override suspend fun delete(id: AlarmId) {
        db().delete(TABLE, "id = ?", arrayOf(id.value.toString()))
        changes.tryEmit(Unit)
    }

    override suspend fun setEnabled(id: AlarmId, enabled: Boolean) {
        val values = ContentValues().apply { put("enabled", if (enabled) 1 else 0) }
        db().update(TABLE, values, "id = ?", arrayOf(id.value.toString()))
        if (!enabled) {
            val clearNext = ContentValues().apply { putNull("next_trigger_at") }
            db().update(TABLE, clearNext, "id = ?", arrayOf(id.value.toString()))
        }
        changes.tryEmit(Unit)
    }

    override suspend fun listEnabled(): List<Alarm> =
        db().query(TABLE, null, "enabled = 1", null, null, null, "next_trigger_at ASC").use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.toAlarm())
            }
        }

    override suspend fun updateLastResult(id: AlarmId, result: LastResult) {
        val values = ContentValues().apply { put("last_result", result.name) }
        db().update(TABLE, values, "id = ?", arrayOf(id.value.toString()))
        changes.tryEmit(Unit)
    }

    override suspend fun bumpTemplateVersionForAll(version: Int) {
        val values = ContentValues().apply { put("template_version", version) }
        db().update(TABLE, values, null, null)
        changes.tryEmit(Unit)
    }

    override suspend fun hasEnabledAt(hour: Int, minute: Int, excludeId: AlarmId?): Boolean {
        val minutes = hour * 60 + minute
        val cursor = db().query(
            TABLE,
            arrayOf("id"),
            "enabled = 1 AND time_of_day_minutes = ? AND id <> ?",
            arrayOf(minutes.toString(), (excludeId?.value ?: -1L).toString()),
            null,
            null,
            null,
        )
        return cursor.use { it.moveToFirst() }
    }

    private fun queryAll(): List<Alarm> =
        db().query(TABLE, null, null, null, null, null, "next_trigger_at ASC, hour ASC, minute ASC").use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.toAlarm())
            }
        }

    private companion object {
        const val TABLE = "alarm"
    }
}