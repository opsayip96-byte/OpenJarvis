package com.openjarvis.android.intelligence

interface ConversationMemory {
    fun recentContext(limit: Int): List<Pair<String, String>>
    fun recall(query: String, limit: Int): List<String>
    fun rememberTurn(user: String, assistant: String)
}
