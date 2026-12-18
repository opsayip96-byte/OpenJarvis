package com.openjarvis.android.intelligence

import com.openjarvis.android.LocalStore

class StoreConversationMemory(private val store: LocalStore) : ConversationMemory {
    override fun recentContext(limit: Int): List<Pair<String, String>> =
        store.recentChat((limit + 1).coerceIn(2, 21)).dropLast(1).map { it.role to it.body }

    override fun recall(query: String, limit: Int): List<String> = store.recallMemories(query, limit)

    override fun rememberTurn(user: String, assistant: String) = Unit
}
