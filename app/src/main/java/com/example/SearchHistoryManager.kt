package com.example

import android.content.Context
import android.content.SharedPreferences

object SearchHistoryManager {
    private const val PREF_NAME = "search_history_prefs"
    private const val KEY_HISTORY = "search_history"
    private const val MAX_HISTORY = 10

    fun getHistory(context: Context): List<String> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val historyStr = prefs.getString(KEY_HISTORY, "") ?: ""
        return if (historyStr.isEmpty()) emptyList() else historyStr.split("|||")
    }

    fun addSearch(context: Context, query: String) {
        if (query.isBlank()) return
        val current = getHistory(context).toMutableList()
        current.remove(query) // Remove if exists to move to top
        current.add(0, query)
        if (current.size > MAX_HISTORY) {
            current.removeLast()
        }
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_HISTORY, current.joinToString("|||")).apply()
    }
    
    fun removeSearch(context: Context, query: String) {
        val current = getHistory(context).toMutableList()
        if (current.remove(query)) {
            val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_HISTORY, current.joinToString("|||")).apply()
        }
    }
}
