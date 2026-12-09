package com.facealarm.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class MigrationV2ToV3Test {

    private fun createV2Database(context: Context, name: String) {
        val helper = object : SQLiteOpenHelper(context, name, null, 2) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE alarm (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        hour INTEGER NOT NULL, minute INTEGER NOT NULL,
                        time_of_day_minutes INTEGER NOT NULL, label TEXT NOT NULL,
                        repeat_type TEXT NOT NULL, days_mask INTEGER NOT NULL DEFAULT 0,
                        enabled INTEGER NOT NULL DEFAULT 1, next_trigger_at INTEGER,
                        last_result TEXT NOT NULL DEFAULT 'NONE',
                        template_version INTEGER NOT NULL DEFAULT 0, sound_uri TEXT
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE verification_record (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        alarm_id INTEGER NOT NULL, session_id INTEGER NOT NULL,
                        occurred_at INTEGER NOT NULL, conclusion TEXT NOT NULL,
                        similarity_percent REAL, failure_reason TEXT,
                        ring_elapsed_ms INTEGER NOT NULL, stopped_at INTEGER
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE face_template (
                        id INTEGER PRIMARY KEY CHECK(id = 1),
                        singleton INTEGER NOT NULL DEFAULT 1,
                        version INTEGER NOT NULL,
                        created_at INTEGER NOT NULL,
                        quality_passed INTEGER NOT NULL,
                        embedding_dim INTEGER NOT NULL,
                        blob_name TEXT NOT NULL,
                        iv TEXT NOT NULL,
                        tag TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO verification_record
                    (alarm_id, session_id, occurred_at, conclusion, similarity_percent, failure_reason, ring_elapsed_ms, stopped_at)
                    VALUES (1, 1, 1000, 'PASSED', 88.0, NULL, 42000, 1000)
                    """.trimIndent(),
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        helper.writableDatabase
        helper.close()
    }

    @Test
    fun upgradeAddsThresholdColumnWithDefaultForOldRows() {
        val context = RuntimeEnvironment.getApplication()
        val name = FaceAlarmDatabase.DB_NAME
        context.deleteDatabase(name)
        createV2Database(context, name)

        val db = FaceAlarmDatabase(context).writableDatabase

        var hasColumn = false
        db.rawQuery("PRAGMA table_info(verification_record)", null).use { cursor ->
            while (cursor.moveToNext()) {
                if (cursor.getString(cursor.getColumnIndexOrThrow("name")) == "threshold_percent") {
                    hasColumn = true
                }
            }
        }
        assertTrue("threshold_percent 列应存在", hasColumn)

        db.rawQuery("SELECT threshold_percent, similarity_percent FROM verification_record", null).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(80, cursor.getInt(0))
            assertEquals(88.0, cursor.getDouble(1), 1e-6)
        }
        db.close()
        context.deleteDatabase(name)
    }
}