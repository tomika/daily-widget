package com.tomika.dailywidget.style

import java.time.LocalDate
import java.time.LocalTime

class DataKey<T : Any>(val id: String) {
    override fun toString() = id
}

/** Raw values collected for one refresh; styles decide how to word and arrange them. */
class WidgetData(val today: LocalDate, private val content: Map<DataKey<*>, Any>) {
    @Suppress("UNCHECKED_CAST")
    operator fun <T : Any> get(key: DataKey<T>): T? = content[key] as T?
}

enum class UpcomingKind { BIRTHDAY, EVENT }

/** [time] is null for birthdays, all-day events and events that began on an earlier day. */
data class Upcoming(val kind: UpcomingKind, val date: LocalDate, val title: String, val time: LocalTime? = null)

sealed interface Feed {
    data class Ready(val items: List<Upcoming>) : Feed
    data object PermissionMissing : Feed
}

enum class DateShape { FULL, LONG, SHORT_FULL, SHORT }
enum class Message { NO_NAME_DAY, NO_BIRTHDAYS, NO_EVENTS, NOTHING_UPCOMING, CONTACTS_MISSING, CALENDAR_MISSING }

/** Localized wording. The Android implementation reads the string resources. */
interface WidgetTexts {
    fun month(date: LocalDate): String
    fun weekday(date: LocalDate): String
    fun weekdayTitle(date: LocalDate): String
    fun weekdayShort(date: LocalDate): String
    fun date(date: LocalDate, shape: DateShape): String
    /** The original widget's date line, or [pattern] when it is set. */
    fun pattern(date: LocalDate, pattern: String): String
    /** "today", "tomorrow", a weekday, or a short date from a week on. */
    fun near(today: LocalDate, date: LocalDate): String
    /** The same, as a heading for the items of one day. */
    fun dayTitle(today: LocalDate, date: LocalDate): String
    fun numeric(date: LocalDate): String
    /** The wordier relative form of the original widget. */
    fun relative(today: LocalDate, date: LocalDate): String
    fun time(time: LocalTime): String
    fun birthday(name: String): String
    fun message(message: Message): String
}
