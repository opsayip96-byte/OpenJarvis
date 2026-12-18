package com.openjarvis.android

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class ChatLine(val role: String, val body: String)
data class SavedItem(val id: Long, val body: String, val done: Boolean = false)
data class MemoryItem(val id: Long, val body: String, val created: Long)
data class AgentRun(val id: Long, val goal: String, val specialist: String, val state: String, val result: String)

class LocalStore(context: Context) : SQLiteOpenHelper(context, "jarvis_local.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE notes(id INTEGER PRIMARY KEY AUTOINCREMENT, body TEXT NOT NULL, created INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE tasks(id INTEGER PRIMARY KEY AUTOINCREMENT, body TEXT NOT NULL, done INTEGER NOT NULL DEFAULT 0, created INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE chat(id INTEGER PRIMARY KEY AUTOINCREMENT, role TEXT NOT NULL, body TEXT NOT NULL, created INTEGER NOT NULL)")
        createIntelligenceTables(db)
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.beginTransaction()
        try {
            if (oldVersion < 2) createIntelligenceTables(db)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    private fun createIntelligenceTables(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS memories(id INTEGER PRIMARY KEY AUTOINCREMENT, body TEXT NOT NULL, created INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS agent_runs(id INTEGER PRIMARY KEY AUTOINCREMENT, goal TEXT NOT NULL, specialist TEXT NOT NULL, state TEXT NOT NULL, result TEXT NOT NULL DEFAULT '', created INTEGER NOT NULL, updated INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_chat_created ON chat(id DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_memories_created ON memories(id DESC)")
    }

    fun addNote(body: String): Long = insert("notes", body)
    fun addTask(body: String): Long = insert("tasks", body)
    private fun insert(table: String, body: String): Long {
        val values = ContentValues().apply { put("body", body); put("created", System.currentTimeMillis()) }
        return writableDatabase.insert(table, null, values)
    }
    fun listNotes(): List<SavedItem> = list("notes", false)
    fun listTasks(): List<SavedItem> = list("tasks", true)
    private fun list(table: String, isTask: Boolean): List<SavedItem> {
        val result = mutableListOf<SavedItem>()
        val doneExpr = if (isTask) "done" else "0"
        readableDatabase.rawQuery("SELECT id, body, $doneExpr FROM $table ORDER BY id DESC LIMIT 100", null).use { c ->
            while (c.moveToNext()) result += SavedItem(c.getLong(0), c.getString(1), c.getInt(2) == 1)
        }
        return result
    }
    fun completeTask(id: Long): Boolean {
        val values = ContentValues().apply { put("done", 1) }
        return writableDatabase.update("tasks", values, "id=?", arrayOf(id.toString())) > 0
    }
    fun deleteNote(id: Long): Boolean = writableDatabase.delete("notes", "id=?", arrayOf(id.toString())) > 0
    fun saveChat(role: String, body: String) {
        val values = ContentValues().apply { put("role", role); put("body", body); put("created", System.currentTimeMillis()) }
        writableDatabase.insert("chat", null, values)
    }
    fun recentChat(limit: Int = 12): List<ChatLine> {
        val rows = mutableListOf<ChatLine>()
        readableDatabase.rawQuery("SELECT role, body FROM chat ORDER BY id DESC LIMIT ?", arrayOf(limit.toString())).use { c ->
            while (c.moveToNext()) rows += ChatLine(c.getString(0), c.getString(1))
        }
        return rows.reversed()
    }
    fun clearChat() { writableDatabase.delete("chat", null, null) }

    /** Only called by an explicit user-facing “remember this” action. */
    fun saveApprovedMemory(body: String): Long {
        val clean = body.trim()
        require(clean.isNotEmpty() && clean.length <= 4_000) { "Memory must contain 1–4000 characters." }
        val values = ContentValues().apply { put("body", clean); put("created", System.currentTimeMillis()) }
        return writableDatabase.insertOrThrow("memories", null, values)
    }

    fun memories(limit: Int = 200): List<MemoryItem> {
        val result = mutableListOf<MemoryItem>()
        readableDatabase.rawQuery("SELECT id, body, created FROM memories ORDER BY id DESC LIMIT ?", arrayOf(limit.coerceIn(1, 500).toString())).use { c ->
            while (c.moveToNext()) result += MemoryItem(c.getLong(0), c.getString(1), c.getLong(2))
        }
        return result
    }

    fun recallMemories(query: String, limit: Int = 3): List<String> {
        val terms = query.lowercase().split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length > 2 }.toSet()
        if (terms.isEmpty()) return emptyList()
        return memories(500).map { item ->
            val bodyTerms = item.body.lowercase().split(Regex("[^\\p{L}\\p{N}]+" )).toSet()
            item.body to terms.count(bodyTerms::contains)
        }.filter { it.second > 0 }.sortedByDescending { it.second }.take(limit.coerceIn(1, 10)).map { it.first }
    }

    fun deleteMemory(id: Long): Boolean = writableDatabase.delete("memories", "id=?", arrayOf(id.toString())) > 0
    fun updateMemory(id: Long, body: String): Boolean {
        val clean = body.trim()
        require(clean.isNotEmpty() && clean.length <= 4_000) { "Memory must contain 1–4000 characters." }
        val values = ContentValues().apply { put("body", clean) }
        return writableDatabase.update("memories", values, "id=?", arrayOf(id.toString())) > 0
    }
    fun clearMemories() { writableDatabase.delete("memories", null, null) }

    fun createAgentRun(goal: String, specialist: String): Long {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("goal", goal.take(4_000)); put("specialist", specialist); put("state", "running")
            put("result", ""); put("created", now); put("updated", now)
        }
        return writableDatabase.insertOrThrow("agent_runs", null, values)
    }

    fun updateAgentRun(id: Long, state: String, result: String = "") {
        require(state in setOf("running", "completed", "failed", "cancelled"))
        val values = ContentValues().apply { put("state", state); put("result", result.take(8_000)); put("updated", System.currentTimeMillis()) }
        writableDatabase.update("agent_runs", values, "id=?", arrayOf(id.toString()))
    }

    fun recentAgentRuns(limit: Int = 50): List<AgentRun> {
        val result = mutableListOf<AgentRun>()
        readableDatabase.rawQuery("SELECT id, goal, specialist, state, result FROM agent_runs ORDER BY id DESC LIMIT ?", arrayOf(limit.coerceIn(1, 200).toString())).use { c ->
            while (c.moveToNext()) result += AgentRun(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4))
        }
        return result
    }
}
