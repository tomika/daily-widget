package com.tomika.dailywidget

import android.content.Context
import androidx.core.content.edit
import java.time.LocalDate

/** The items that the user removed from the widget. They are independent of the settings and of their draft. */
object DismissedItems {
    private const val PREFS = "dismissed_items"
    /** By then no item can come back: this is longer than any item is listed. */
    private const val KEPT_DAYS = 400

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun load(context: Context): Set<String> = prefs(context).all.keys.toSet()

    fun add(context: Context, id: String, today: LocalDate = LocalDate.now()) {
        val prefs = prefs(context)
        val oldest = today.toEpochDay() - KEPT_DAYS
        prefs.edit {
            prefs.all.forEach { (key, day) -> if (day !is Long || day < oldest) remove(key) }
            putLong(id, today.toEpochDay())
        }
    }

    fun clear(context: Context) = prefs(context).edit { clear() }
}
