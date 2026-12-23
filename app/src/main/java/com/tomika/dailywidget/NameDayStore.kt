package com.tomika.dailywidget

import android.content.Context
import androidx.core.content.edit

enum class NameDayImportProblem { BAD_ROW, DUPLICATE, MISSING_NAME, EMPTY }

class NameDayImportException(val problem: NameDayImportProblem, val line: Int = 0, val date: String = "") :
    IllegalArgumentException(problem.name) {
    fun displayMessage(context: Context): String = when (problem) {
        NameDayImportProblem.BAD_ROW -> context.getString(R.string.import_bad_row, line)
        NameDayImportProblem.DUPLICATE -> context.getString(R.string.import_duplicate, line, date)
        NameDayImportProblem.MISSING_NAME -> context.getString(R.string.import_missing_name, line)
        NameDayImportProblem.EMPTY -> context.getString(R.string.import_empty)
    }
}

object NameDayStore {
    private const val PREFS = "daily_widget_config"
    private const val KEY_NAME_DAYS = "name_days"

    fun load(context: Context): Map<String, String> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val serialized = prefs.getString(KEY_NAME_DAYS, null) ?: return NameDayProvider.defaultNames
        val imported = deserialize(serialized)
        return imported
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
                if (validDate(key) && value.isNotEmpty()) {
                    key to value
                } else {
                    null
                }
            }
            .toMap()
    }

    private fun validDate(key: String): Boolean = try {
        key.matches(Regex("""\d{2}-\d{2}""")) && java.time.MonthDay.parse("--$key") != null
    } catch (_: java.time.DateTimeException) { false }

    /** File import is strict: never silently discard malformed or duplicate rows. */
    fun importFile(raw: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        raw.removePrefix("\uFEFF").lines().forEachIndexed { index, line ->
            val trimmed = line.trim()
            if (trimmed.isNotEmpty()) {
                val parts = trimmed.split("=", limit = 2)
                if (!(parts.size == 2 && validDate(parts[0].trim()) &&
                    parts[1].isNotBlank() && parts[1].length <= 500 && !parts[1].contains("="))) {
                    throw NameDayImportException(NameDayImportProblem.BAD_ROW, index + 1)
                }
                val key = parts[0].trim()
                if (result.containsKey(key)) throw NameDayImportException(NameDayImportProblem.DUPLICATE, index + 1, key)
                result[key] = parts[1].split(",").map(String::trim).filter(String::isNotEmpty)
                    .distinct().joinToString(", ")
                if (result[key]!!.isBlank()) throw NameDayImportException(NameDayImportProblem.MISSING_NAME, index + 1)
            }
        }
        if (result.isEmpty()) throw NameDayImportException(NameDayImportProblem.EMPTY)
        return result
    }
}
