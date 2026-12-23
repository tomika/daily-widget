package com.tomika.dailywidget.style

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class DataKey<T : Any>(val id: String) {
    override fun toString() = id
}

/**
 * Raw values collected for one refresh; styles decide how to word and arrange them.
 * They are out of date from [nextChange] on.
 */
class WidgetData(val today: LocalDate, private val content: Map<DataKey<*>, Any>, val nextChange: Instant? = null) {
    @Suppress("UNCHECKED_CAST")
    operator fun <T : Any> get(key: DataKey<T>): T? = content[key] as T?
}

enum class UpcomingKind { BIRTHDAY, EVENT, NAME_DAY }

/**
 * [time] is null for birthdays, name days, all-day events and events that began on an earlier day.
 * [past] items are over but still shown for a while. [id] identifies the item when it is dismissed;
 * it stays the same between refreshes and is blank for items that cannot be dismissed. [origin] is null when there is nothing to open.
 */
data class Upcoming(val kind: UpcomingKind, val date: LocalDate, val title: String, val time: LocalTime? = null,
                    val past: Boolean = false, val id: String = "", val origin: Origin? = null)

/** What an item stands for in the calendar or the contacts, to be opened there. */
sealed interface Origin {
    /** [begin] and [end] tell the occurrences of a repeated event apart. */
    data class Event(val id: Long, val begin: Long, val end: Long) : Origin
    data class Contact(val lookupKey: String) : Origin
}

/** The first [count] items, but past ones may not push out what is still to come: they get at most half of the places. */
fun List<Upcoming>.fitting(count: Int): List<Upcoming> {
    val past = count { it.past }
    var surplus = past - maxOf(count / 2, count - (size - past))
    return filterNot { it.past && surplus-- > 0 }.take(count)
}

/** Today's name day, null once it is dismissed and with a blank title when the day has no entry, and earlier ones still shown. */
data class NameDays(val today: Upcoming?, val past: List<Upcoming> = emptyList())

sealed interface Feed {
    /** The list changes by itself at [nextChange], for example because an event ends. */
    data class Ready(val items: List<Upcoming>, val nextChange: Instant? = null) : Feed
    data object PermissionMissing : Feed
}

enum class DateShape { FULL, LONG, SHORT_FULL, SHORT }
enum class Message { NO_NAME_DAY, NO_BIRTHDAYS, NO_EVENTS, NOTHING_UPCOMING, CONTACTS_MISSING, CALENDAR_MISSING, WEATHER_PLACE_MISSING, WEATHER_LOCATING, WEATHER_WAITING }

/** Localized wording. The Android implementation reads the string resources. */
interface WidgetTexts {
    fun month(date: LocalDate): String
    fun weekday(date: LocalDate): String
    fun weekdayTitle(date: LocalDate): String
    fun weekdayShort(date: LocalDate): String
    fun date(date: LocalDate, shape: DateShape): String
    /** The original widget's date line, or [pattern] when it is set. */
    fun pattern(date: LocalDate, pattern: String): String
    /** "yesterday", "today", "tomorrow", a weekday, or a short date further away. */
    fun near(today: LocalDate, date: LocalDate): String
    /** The same, as a heading for the items of one day. */
    fun dayTitle(today: LocalDate, date: LocalDate): String
    fun numeric(date: LocalDate): String
    /** The wordier relative form of the original widget. */
    fun relative(today: LocalDate, date: LocalDate): String
    fun time(time: LocalTime): String
    fun birthday(name: String): String
    fun nameDay(name: String): String
    fun message(message: Message): String
    fun sky(sky: Sky, night: Boolean): String
}
