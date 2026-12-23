package com.tomika.dailywidget.style

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.tomika.dailywidget.BirthdayUtils
import com.tomika.dailywidget.NameDayStore
import com.tomika.dailywidget.R
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.MonthDay
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters

/** One kind of content. New content needs a source here and a style that asks for its [key]. */
interface WidgetDataSource<T : Any> {
    val key: DataKey<T>
    val permission: String?
    fun load(context: Context, values: Values, today: LocalDate): T
    /** Shown in the configuration preview, without touching personal data. */
    fun sample(context: Context, today: LocalDate): T
}

fun WidgetDataSource<*>.permitted(context: Context) = permission.let {
    it == null || ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}

object WidgetDataLoader {
    fun load(context: Context, settings: WidgetSettings, today: LocalDate = LocalDate.now()): WidgetData {
        val values = settings.resolve()
        return WidgetData(today, settings.style.sources(values).associate { it.key to it.load(context, values, today) })
    }

    fun sample(context: Context, names: Map<String, String>, today: LocalDate = LocalDate.now()) = WidgetData(today, mapOf(
        NameDaySource.key to names[NameDaySource.key(today)].orEmpty(),
        BirthdaySource.key to BirthdaySource.sample(context, today),
        EventSource.key to EventSource.sample(context, today)))
}

/** Blank when the day has no entry. */
object NameDaySource : WidgetDataSource<String> {
    override val key = DataKey<String>("name_day")
    override val permission: String? = null
    fun key(date: LocalDate) = MonthDay.from(date).toString().removePrefix("--")
    override fun load(context: Context, values: Values, today: LocalDate) = NameDayStore.load(context)[key(today)].orEmpty()
    override fun sample(context: Context, today: LocalDate) = load(context, WidgetSettings(ClassicStyle.id).resolve(), today)
}

object BirthdaySource : WidgetDataSource<Feed> {
    override val key = DataKey<Feed>("birthdays")
    override val permission = Manifest.permission.READ_CONTACTS

    override fun load(context: Context, values: Values, today: LocalDate): Feed {
        if (!permitted(context)) return Feed.PermissionMissing
        val last = today.plusDays(values[SharedOptions.birthdayDays].toLong())
        val rows = mutableListOf<Upcoming>()
        context.contentResolver.query(ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Event.START_DATE, ContactsContract.Data.DISPLAY_NAME),
            "${ContactsContract.Data.MIMETYPE}=? AND ${ContactsContract.CommonDataKinds.Event.TYPE}=?",
            arrayOf(ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE,
                ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY.toString()), null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val day = BirthdayUtils.parseMonthDay(cursor.getString(0) ?: continue) ?: continue
                val name = cursor.getString(1) ?: continue
                val next = BirthdayUtils.nextOccurrence(day, today)
                if (!next.isAfter(last)) rows += Upcoming(UpcomingKind.BIRTHDAY, next, name)
            }
        }
        return Feed.Ready(rows.sortedBy { it.date })
    }

    override fun sample(context: Context, today: LocalDate): Feed = Feed.Ready(listOf(
        Upcoming(UpcomingKind.BIRTHDAY, today.plusDays(1), context.getString(R.string.sample_birthday_name_one)),
        Upcoming(UpcomingKind.BIRTHDAY, today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).plusDays(1),
            context.getString(R.string.sample_birthday_name_two))))
}

object EventSource : WidgetDataSource<Feed> {
    override val key = DataKey<Feed>("events")
    override val permission = Manifest.permission.READ_CALENDAR

    override fun load(context: Context, values: Values, today: LocalDate): Feed {
        if (!permitted(context)) return Feed.PermissionMissing
        val zone = ZoneId.systemDefault()
        val last = today.plusDays(values[SharedOptions.eventDays].toLong())
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(today.atStartOfDay(zone).toInstant().toEpochMilli().toString())
            .appendPath(last.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli().toString()).build()
        val rows = mutableListOf<Upcoming>()
        context.contentResolver.query(uri, arrayOf(CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.TITLE), null, null,
            CalendarContract.Instances.BEGIN + " ASC")?.use { cursor ->
            while (cursor.moveToNext()) {
                val title = cursor.getString(3) ?: continue
                item(cursor.getLong(0), cursor.getLong(1), cursor.getInt(2) != 0, title, zone, today, last)?.let { rows += it }
            }
        }
        return Feed.Ready(rows.sortedWith(compareBy({ it.date }, { it.time })))
    }

    /** All-day events are stored as UTC days, so reading them in the local zone would shift them. */
    internal fun item(begin: Long, end: Long, allDay: Boolean, title: String, zone: ZoneId, today: LocalDate, last: LocalDate): Upcoming? {
        val start = Instant.ofEpochMilli(begin).atZone(if (allDay) ZoneOffset.UTC else zone)
        val date = start.toLocalDate()
        if (date.isAfter(last)) return null
        if (allDay && date.isBefore(today) && !Instant.ofEpochMilli(end).atZone(ZoneOffset.UTC).toLocalDate().isAfter(today)) return null
        return if (date.isBefore(today)) Upcoming(UpcomingKind.EVENT, today, title)
        else Upcoming(UpcomingKind.EVENT, date, title, if (allDay) null else start.toLocalTime())
    }

    override fun sample(context: Context, today: LocalDate): Feed = Feed.Ready(listOf(
        Upcoming(UpcomingKind.EVENT, today, context.getString(R.string.sample_event_one), LocalTime.of(17, 30)),
        Upcoming(UpcomingKind.EVENT, today.plusDays(1), context.getString(R.string.sample_event_two), LocalTime.of(18, 0)),
        Upcoming(UpcomingKind.EVENT, today.plusDays(4), context.getString(R.string.sample_event_three), LocalTime.of(9, 0))))
}
