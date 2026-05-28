package com.tomika.dailywidget

import android.content.Context
import androidx.core.content.edit

object NameDayStore {
    private const val PREFS = "daily_widget_config"
    private const val KEY_NAME_DAYS = "name_days"

    fun load(context: Context): Map<String, String> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val serialized = prefs.getString(KEY_NAME_DAYS, null) ?: return NameDayProvider.defaultNames
        val imported = deserialize(serialized)
        return if (imported.isEmpty()) NameDayProvider.defaultNames else imported
    }

    fun save(context: Context, names: Map<String, String>) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit { putString(KEY_NAME_DAYS, serialize(names)) }
    }

    fun serialize(names: Map<String, String>): String =
        names.toSortedMap().entries.joinToString("\n") { "${it.key}=${it.value}" }

    fun deserialize(raw: String): Map<String, String> {
        return raw.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.contains("=") }
            .mapNotNull { line ->
                val parts = line.split("=", limit = 2)
                val key = parts[0].trim()
                val value = parts[1].trim()
                if (key.matches(Regex("""\d{2}-\d{2}""")) && value.isNotEmpty()) {
                    key to value
                } else {
                    null
                }
            }
            .toMap()
    }
}
