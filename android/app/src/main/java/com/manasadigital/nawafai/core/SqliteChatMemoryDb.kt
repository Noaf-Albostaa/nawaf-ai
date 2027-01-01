package com.manasadigital.nawafai.core

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File

/**
 * Android SQLite schema (WAL + foreign keys) backing future Room/SQLite scale migrations.
 * Currently paired with `PersistentChatMemoryStore` for 100% deterministic JVM & Android parity.
 */
class SqliteChatMemoryDb(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS conversations (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                project_scope TEXT NOT NULL DEFAULT 'global',
                pinned INTEGER NOT NULL DEFAULT 0,
                archived INTEGER NOT NULL DEFAULT 0,
                summary TEXT NOT NULL DEFAULT '',
                last_provider_id TEXT NOT NULL DEFAULT 'local_only',
                created_at_ms INTEGER NOT NULL,
                updated_at_ms INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS messages (
                id TEXT PRIMARY KEY,
                conversation_id TEXT NOT NULL,
                role TEXT NOT NULL,
                content TEXT NOT NULL,
                provider_id TEXT NOT NULL,
                model_id TEXT NOT NULL DEFAULT '',
                status TEXT NOT NULL,
                tool_name TEXT,
                tool_call_id TEXT,
                created_at_ms INTEGER NOT NULL,
                FOREIGN KEY(conversation_id) REFERENCES conversations(id) ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS memory_facts (
                id TEXT PRIMARY KEY,
                kind TEXT NOT NULL,
                scope TEXT NOT NULL DEFAULT 'global',
                slot_key TEXT NOT NULL DEFAULT '',
                text TEXT NOT NULL,
                language TEXT NOT NULL DEFAULT 'ar',
                source TEXT NOT NULL,
                source_message_id TEXT,
                source_conversation_id TEXT,
                status TEXT NOT NULL,
                supersedes_id TEXT,
                expires_at_ms INTEGER,
                created_at_ms INTEGER NOT NULL,
                updated_at_ms INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS tombstones (
                id TEXT PRIMARY KEY,
                deleted_at_ms INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS tasks (
                id TEXT PRIMARY KEY,
                conversation_id TEXT,
                title TEXT NOT NULL,
                goal TEXT NOT NULL,
                status TEXT NOT NULL,
                last_confirmed_step TEXT NOT NULL DEFAULT '',
                requires_user_action TEXT NOT NULL DEFAULT '',
                side_effect INTEGER NOT NULL DEFAULT 0,
                created_at_ms INTEGER NOT NULL,
                updated_at_ms INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS usage_events (
                id TEXT PRIMARY KEY,
                request_id TEXT NOT NULL,
                provider_id TEXT NOT NULL,
                model_id TEXT NOT NULL,
                prompt_tokens INTEGER,
                completion_tokens INTEGER,
                latency_ms INTEGER NOT NULL,
                tool_calls INTEGER NOT NULL,
                failed INTEGER NOT NULL,
                recorded_at_ms INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_conv ON messages(conversation_id, created_at_ms)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_facts_active ON memory_facts(status, kind, scope)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Additive future migrations go here without dropping user data.
    }

    companion object {
        const val DB_NAME = "nawaf_chat_memory.db"
        const val DB_VERSION = 1

        fun defaultStoreFile(filesDir: File): File = File(filesDir, "nawaf_memory_v2.json")
    }
}
