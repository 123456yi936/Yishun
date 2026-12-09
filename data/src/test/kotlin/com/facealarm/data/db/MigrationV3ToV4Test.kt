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
class MigrationV3ToV4Test {

    private fun createV3Database(context: Context, name: String) {
        val helper = object : SQLiteOpenHelper(context, name, null, 3) {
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
                    INSERT INTO face_template (id, singleton, version, created_at, quality_passed, embedding_dim, blob_name, iv, tag)
                    VALUES (1, 1, 3, 1000, 1, 192, 'template_v3.bin', 'AAAA', '')
                    """.trimIndent(),
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        helper.writableDatabase
        helper.close()
    }

    @Test
    fun upgradeAddsFeatureSchemaVersionWithDefaultAndKeepsRow() {
        val context = RuntimeEnvironment.getApplication()
        val name = FaceAlarmDatabase.DB_NAME
        context.deleteDatabase(name)
        createV3Database(context, name)

        val db = FaceAlarmDatabase(context).writableDatabase

        var hasColumn = false
        db.rawQuery("PRAGMA table_info(face_template)", null).use { cursor ->
            while (cursor.moveToNext()) {
                if (cursor.getString(cursor.getColumnIndexOrThrow("name")) == "feature_schema_version") {
                    hasColumn = true
                }
            }
        }
        assertTrue("feature_schema_version 列应存在", hasColumn)

        db.rawQuery("SELECT feature_schema_version, blob_name FROM face_template WHERE id = 1", null).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
            assertEquals("template_v3.bin", cursor.getString(1))
        }
        db.close()
        context.deleteDatabase(name)
    }
}