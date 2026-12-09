package com.facealarm.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class FaceAlarmDatabase(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DB_NAME,
    null,
    VERSION,
) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE alarm (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                hour INTEGER NOT NULL CHECK(hour BETWEEN 0 AND 23),
                minute INTEGER NOT NULL CHECK(minute BETWEEN 0 AND 59),
                time_of_day_minutes INTEGER NOT NULL CHECK(time_of_day_minutes BETWEEN 0 AND 1439),
                label TEXT NOT NULL,
                repeat_type TEXT NOT NULL,
                days_mask INTEGER NOT NULL DEFAULT 0,
                enabled INTEGER NOT NULL DEFAULT 1,
                next_trigger_at INTEGER,
                last_result TEXT NOT NULL DEFAULT 'NONE',
                template_version INTEGER NOT NULL DEFAULT 0,
                sound_uri TEXT
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX idx_alarm_enabled_next ON alarm(enabled, next_trigger_at)")
        db.execSQL("CREATE UNIQUE INDEX idx_alarm_time_enabled ON alarm(time_of_day_minutes) WHERE enabled = 1")

        db.execSQL(
            """
            CREATE TABLE face_template (
                id INTEGER PRIMARY KEY CHECK(id = 1),
                singleton INTEGER NOT NULL DEFAULT 1 CHECK(singleton = 1),
                version INTEGER NOT NULL CHECK(version >= 1),
                created_at INTEGER NOT NULL,
                quality_passed INTEGER NOT NULL,
                embedding_dim INTEGER NOT NULL,
                blob_name TEXT NOT NULL,
                iv TEXT NOT NULL,
                tag TEXT NOT NULL DEFAULT '',
                feature_schema_version INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE UNIQUE INDEX idx_template_singleton ON face_template(singleton)")

        db.execSQL(
            """
            CREATE TABLE ringing_session (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                alarm_id INTEGER NOT NULL,
                state TEXT NOT NULL,
                template_version_at_start INTEGER NOT NULL,
                accumulated_ring_ms INTEGER NOT NULL DEFAULT 0 CHECK(accumulated_ring_ms >= 0),
                segment_start_mono_ms INTEGER,
                started_wall_ms INTEGER NOT NULL,
                last_resume_wall_ms INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE UNIQUE INDEX idx_session_active
            ON ringing_session(alarm_id)
            WHERE state IN ('TRIGGERED', 'RINGING_LOCKED', 'RINGING_UNLOCKED')
            """.trimIndent(),
        )

        db.execSQL(
            """
            CREATE TABLE verification_record (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                alarm_id INTEGER NOT NULL,
                session_id INTEGER NOT NULL,
                occurred_at INTEGER NOT NULL,
                conclusion TEXT NOT NULL,
                similarity_percent REAL,
                failure_reason TEXT,
                ring_elapsed_ms INTEGER NOT NULL CHECK(ring_elapsed_ms >= 0),
                stopped_at INTEGER,
                threshold_percent INTEGER NOT NULL DEFAULT 80,
                CHECK (conclusion <> 'FORCED_CLOSE' OR ring_elapsed_ms >= 300000)
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX idx_record_occurred ON verification_record(occurred_at DESC)")

        db.execSQL(
            """
            CREATE TABLE alarm_event (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                type TEXT NOT NULL,
                at INTEGER NOT NULL,
                alarm_id INTEGER,
                session_id INTEGER,
                numeric_value INTEGER,
                detail TEXT
            )
            """.trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            // v2 起改用深度模型特征：旧几何模板不可复用，清零版本号并强制重新录入
            db.delete("face_template", null, null)
            val values = android.content.ContentValues().apply { put("template_version", 0) }
            db.update("alarm", values, null, null)
        }
        if (oldVersion < 3) {
            // v3：记录新增“判定阈值”可追溯字段，非破坏加列，旧记录默认 80
            db.execSQL("ALTER TABLE verification_record ADD COLUMN threshold_percent INTEGER NOT NULL DEFAULT 80")
        }
        if (oldVersion < 4) {
            // v4：模板增加特征 schema 版本（5 点对齐+标准归一化为 2），非破坏加列，旧模板默认 1 需重录
            db.execSQL("ALTER TABLE face_template ADD COLUMN feature_schema_version INTEGER NOT NULL DEFAULT 1")
        }
    }

    override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        throw IllegalStateException("不支持数据库降级：$oldVersion -> $newVersion")
    }

    fun reader(): SQLiteDatabase = readableDatabase

    fun writer(): SQLiteDatabase = writableDatabase

    companion object {
        const val DB_NAME = "face_alarm.db"
        const val VERSION = 4
        const val TABLE_ALARM = "alarm"
        const val TABLE_TEMPLATE = "face_template"
        const val TABLE_SESSION = "ringing_session"
        const val TABLE_RECORD = "verification_record"
        const val TABLE_EVENT = "alarm_event"
    }
}