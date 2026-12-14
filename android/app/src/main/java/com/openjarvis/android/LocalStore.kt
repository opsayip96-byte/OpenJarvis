package com.openjarvis.android

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class ChatLine(val role: String, val body: String)
data class SavedItem(val id: Long, val body: String, val done: Boolean = false)

class LocalStore(context: Context) : SQLiteOpenHelper(context, "jarvis_local.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE notes(id INTEGER PRIMARY KEY AUTOINCREMENT, body TEXT NOT NULL, created INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE tasks(id INTEGER PRIMARY KEY AUTOINCREMENT, body TEXT NOT NULL, done INTEGER NOT NULL DEFAULT 0, created INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE chat(id INTEGER PRIMARY KEY AUTOINCREMENT, role TEXT NOT NULL, body TEXT NOT NULL, created INTEGER NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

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
}
