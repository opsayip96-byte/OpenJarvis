package com.openjarvis.android

import android.content.ContentValues
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocalStoreTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private lateinit var store: LocalStore

    @Before fun setUp() {
        context.deleteDatabase("jarvis_local.db")
        store = LocalStore(context)
    }

    @After fun tearDown() {
        store.close()
        context.deleteDatabase("jarvis_local.db")
    }

    @Test fun approvedMemoriesCanBeRecalledEditedAndDeleted() {
        val id = store.saveApprovedMemory("The project codename is JARVIS")
        assertEquals(listOf("The project codename is JARVIS"), store.recallMemories("project codename", 3))
        assertTrue(store.updateMemory(id, "The project codename is IRIS"))
        assertTrue(store.recallMemories("codename", 3).single().contains("IRIS"))
        assertTrue(store.deleteMemory(id))
        assertTrue(store.recallMemories("codename", 3).isEmpty())
    }

    @Test fun agentRunTransitionsPersistAndRejectUnknownStates() {
        val id = store.createAgentRun("Inspect source", "Software Engineer")
        store.updateAgentRun(id, "completed", "Draft is ready")
        val run = store.recentAgentRuns().single()
        assertEquals("completed", run.state)
        assertEquals("Draft is ready", run.result)
        try {
            store.updateAgentRun(id, "verified")
            fail("Unknown task states must be rejected")
        } catch (_: IllegalArgumentException) { }
    }

    @Test fun conversationsKeepTurnsSeparateAndCanBeDeleted() {
        val first = store.activeConversationId()
        store.saveChat("user", "First thread question")
        store.saveChat("assistant", "First thread answer")
        val second = store.createConversation()
        store.saveChat("user", "Second thread question")

        assertEquals("First thread question", store.recentChat(conversationId = first).first().body)
        assertEquals("Second thread question", store.recentChat(conversationId = second).single().body)
        assertTrue(store.deleteConversation(second))
        assertNotEquals(second, store.activeConversationId())
        assertEquals(2, store.recentChat(conversationId = first).size)
    }

    @Test fun versionOneDatabaseUpgradePreservesExistingUserData() {
        val db = context.openOrCreateDatabase("jarvis_local.db", 0, null)
        db.execSQL("CREATE TABLE notes(id INTEGER PRIMARY KEY AUTOINCREMENT, body TEXT NOT NULL, created INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE tasks(id INTEGER PRIMARY KEY AUTOINCREMENT, body TEXT NOT NULL, done INTEGER NOT NULL DEFAULT 0, created INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE chat(id INTEGER PRIMARY KEY AUTOINCREMENT, role TEXT NOT NULL, body TEXT NOT NULL, created INTEGER NOT NULL)")
        db.insertOrThrow("notes", null, ContentValues().apply { put("body", "Keep this note"); put("created", 1L) })
        db.insertOrThrow("tasks", null, ContentValues().apply { put("body", "Keep this task"); put("created", 2L) })
        db.insertOrThrow("chat", null, ContentValues().apply { put("role", "user"); put("body", "Keep this turn"); put("created", 3L) })
        db.version = 1
        db.close()

        val upgraded = LocalStore(context)
        assertEquals("Keep this note", upgraded.listNotes().single().body)
        assertEquals("Keep this task", upgraded.listTasks().single().body)
        assertEquals("Keep this turn", upgraded.recentChat().single().body)
        assertTrue(upgraded.memories().isEmpty())
        upgraded.close()
    }
}
