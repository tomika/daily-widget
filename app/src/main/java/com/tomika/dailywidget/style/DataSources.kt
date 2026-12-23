package com.tomika.dailywidget.style

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.tomika.dailywidget.BirthdayUtils
import com.tomika.dailywidget.DevicePlace
import com.tomika.dailywidget.DismissedItems
import com.tomika.dailywidget.NameDayStore
import com.tomika.dailywidget.R
import com.tomika.dailywidget.WeatherStore
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.MonthDay
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/** The circumstances of one refresh. Sources leave out the [dismissed] items. */
class LoadRequest(val context: Context, val values: Values, val now: ZonedDateTime, val dismissed: Set<String>) {
    val today: LocalDate = now.toLocalDate()
}

/** One kind of content. New content needs a source here and a style that asks for its [key]. */
interface WidgetDataSource<T : Any> {
    val key: DataKey<T>
    val permission: String?
    fun load(request: LoadRequest): T
}

fun WidgetDataSource<*>.permitted(context: Context) = permission.let {
    it == null || ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}

object WidgetDataLoader {
    fun load(context: Context, settings: WidgetSettings, now: ZonedDateTime = ZonedDateTime.now()): WidgetData {
        val request = LoadRequest(context, settings.resolve(), now, DismissedItems.load(context))
        val content = settings.style.sources(request.values).associate { it.key to it.load(request) }
        val midnight = request.today.plusDays(1).atStartOfDay(now.zone).toInstant()
        return WidgetData(request.today, content,
            content.values.mapNotNull { (it as? Feed.Ready)?.nextChange }.plus(midnight).min())
    }

    /** Shown in the configuration preview, without touching personal data. */
    fun sample(context: Context, settings: WidgetSettings, names: Map<String, String>, today: LocalDate = LocalDate.now()): WidgetData {
        val values = settings.resolve()
        return WidgetData(today, mapOf(
            NameDaySource.key to NameDaySource.days(names, today, values[SharedOptions.nameDayKeep], emptySet()),
            BirthdaySource.key to BirthdaySource.sample(context, values, today),
            EventSource.key to EventSource.sample(context, values, today),
            WeatherSource.key to WeatherSource.sample(today)))
    }
}

object NameDaySource : WidgetDataSource<NameDays> {
    override val key = DataKey<NameDays>("name_day")
    override val permission: String? = null
    fun key(date: LocalDate) = MonthDay.from(date).toString().removePrefix("--")
    override fun load(request: LoadRequest) = days(NameDayStore.load(request.context), request.today,
        request.values[SharedOptions.nameDayKeep], request.dismissed)

    internal fun days(names: Map<String, String>, today: LocalDate, keep: Int, dismissed: Set<String>): NameDays {
        fun day(date: LocalDate) = Upcoming(UpcomingKind.NAME_DAY, date, names[key(date)].orEmpty(), past = date < today, id = "name:$date")
            .takeIf { it.id !in dismissed }
        return NameDays(day(today), (keep downTo 1).mapNotNull { day(today.minusDays(it.toLong())) }.filter { it.title.isNotBlank() })
    }
}

object BirthdaySource : WidgetDataSource<Feed> {
    override val key = DataKey<Feed>("birthdays")
    override val permission = Manifest.permission.READ_CONTACTS

    override fun load(request: LoadRequest): Feed {
        if (!permitted(request.context)) return Feed.PermissionMissing
        val rows = mutableListOf<Upcoming>()
        request.context.contentResolver.query(ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Event.START_DATE, ContactsContract.Data.DISPLAY_NAME, ContactsContract.Data.LOOKUP_KEY),
            "${ContactsContract.Data.MIMETYPE}=? AND ${ContactsContract.CommonDataKinds.Event.TYPE}=?",
            arrayOf(ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE,
                ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY.toString()), null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val day = BirthdayUtils.parseMonthDay(cursor.getString(0) ?: continue) ?: continue
                val name = cursor.getString(1) ?: continue
                item(day, name, cursor.getString(2).orEmpty(), request.today, request.values[SharedOptions.birthdayDays],
                    request.values[SharedOptions.birthdayKeep])?.let { rows += it }
            }
        }
        return Feed.Ready(listed(rows, request.dismissed))
    }

    /** A contact merged from several accounts has its birthday in each of them. */
    internal fun listed(rows: List<Upcoming>, dismissed: Set<String>) =
        rows.filter { it.id !in dismissed }.distinctBy { it.id to it.title }.sortedBy { it.date }

    internal fun item(day: MonthDay, name: String, contact: String, today: LocalDate, ahead: Int, keep: Int): Upcoming? {
        val date = BirthdayUtils.nextOccurrence(day, today.minusDays(keep.toLong()))
        if (date > today.plusDays(ahead.toLong())) return null
        return Upcoming(UpcomingKind.BIRTHDAY, date, name, past = date < today, id = "birthday:$contact@$date",
            origin = Origin.Contact(contact).takeIf { contact.isNotEmpty() })
    }

    /** Enough to fill the larger sizes, because the preview should show how many rows fit. */
    fun sample(context: Context, values: Values, today: LocalDate): Feed {
        fun birthday(date: LocalDate, name: Int) = Upcoming(UpcomingKind.BIRTHDAY, date, context.getString(name), past = date < today)
        val more = context.resources.getStringArray(R.array.sample_birthday_names).zip(listOf(3, 4, 5, 6, 7))
            .map { (name, days) -> Upcoming(UpcomingKind.BIRTHDAY, today.plusDays(days.toLong()), name) }
        return Feed.Ready((more + listOfNotNull(
            birthday(today.minusDays(1), R.string.sample_birthday_name_past).takeIf { values[SharedOptions.birthdayKeep] > 0 },
            birthday(today.plusDays(1), R.string.sample_birthday_name_one),
            birthday(today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).plusDays(1), R.string.sample_birthday_name_two))).sortedBy { it.date })
    }
}

/** One occurrence of a calendar event, as the calendar provider stores it. */
internal class EventInstance(val event: Long, val begin: Long, val end: Long, val allDay: Boolean, val title: String) {
    /** All-day events are stored as UTC days, so reading them in the local zone would shift them. */
    fun start(zone: ZoneId): ZonedDateTime = Instant.ofEpochMilli(begin).atZone(if (allDay) ZoneOffset.UTC else zone)
    fun end(zone: ZoneId): Instant = Instant.ofEpochMilli(end).let {
        if (allDay) it.atZone(ZoneOffset.UTC).toLocalDate().atStartOfDay(zone).toInstant() else it
    }
}

object EventSource : WidgetDataSource<Feed> {
    override val key = DataKey<Feed>("events")
    override val permission = Manifest.permission.READ_CALENDAR

    override fun load(request: LoadRequest): Feed {
        if (!permitted(request.context)) return Feed.PermissionMissing
        val zone = request.now.zone
        val now = request.now.toInstant()
        val keep = Duration.ofHours(request.values[SharedOptions.eventKeep].toLong())
        val last = request.today.plusDays(request.values[SharedOptions.eventDays].toLong())
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath((now - keep).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli().toString())
            .appendPath(last.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli().toString()).build()
        val instances = mutableListOf<EventInstance>()
        request.context.contentResolver.query(uri, arrayOf(CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.TITLE), null, null,
            CalendarContract.Instances.BEGIN + " ASC")?.use { cursor ->
            while (cursor.moveToNext()) instances += EventInstance(cursor.getLong(0), cursor.getLong(1), cursor.getLong(2),
                cursor.getInt(3) != 0, cursor.getString(4) ?: continue)
        }
        return Feed.Ready(instances.mapNotNull { item(it, zone, now, keep, last) }.filter { it.id !in request.dismissed }
            .sortedWith(compareBy({ it.date }, { it.time })), instances.mapNotNull { nextChange(it, zone, now, keep) }.minOrNull())
    }

    /** Null when the event is too far ahead or has been over for longer than [keep]. */
    internal fun item(instance: EventInstance, zone: ZoneId, now: Instant, keep: Duration, last: LocalDate): Upcoming? {
        val start = instance.start(zone)
        val end = instance.end(zone)
        val today = now.atZone(zone).toLocalDate()
        val first = start.toLocalDate()
        if (first > last || end + keep <= now) return null
        val past = end <= now
        // Events of several days are listed today while they last, and under their last day afterwards.
        val date = if (past) maxOf(first, end.minusMillis(1).atZone(zone).toLocalDate()) else maxOf(first, today)
        return Upcoming(UpcomingKind.EVENT, date, instance.title, if (instance.allDay || date != first) null else start.toLocalTime(),
            past, "event:${instance.event}@${instance.begin}", Origin.Event(instance.event, instance.begin, instance.end))
    }

    /** An event changes when it ends, and again when it disappears. */
    internal fun nextChange(instance: EventInstance, zone: ZoneId, now: Instant, keep: Duration): Instant? =
        instance.end(zone).let { end -> listOf(end, end + keep).filter { it > now }.minOrNull() }

    fun sample(context: Context, values: Values, today: LocalDate): Feed {
        fun event(date: LocalDate, title: Int, hour: Int, minute: Int = 0, past: Boolean = false) =
            Upcoming(UpcomingKind.EVENT, date, context.getString(title), LocalTime.of(hour, minute), past)
        val more = context.resources.getStringArray(R.array.sample_events).zip(listOf(2 to 16, 3 to 10, 5 to 8, 6 to 17, 7 to 19))
            .map { (title, start) -> Upcoming(UpcomingKind.EVENT, today.plusDays(start.first.toLong()), title, LocalTime.of(start.second, 0)) }
        return Feed.Ready((more + listOfNotNull(
            event(today, R.string.sample_event_past, 7, past = true).takeIf { values[SharedOptions.eventKeep] > 0 },
            event(today, R.string.sample_event_one, 17, 30),
            event(today.plusDays(1), R.string.sample_event_two, 18),
            event(today.plusDays(4), R.string.sample_event_three, 9))).sortedWith(compareBy({ it.date }, { it.time })))
    }
}

/** Only reads what WeatherJob has downloaded, so that a refresh never waits for the network. */
object WeatherSource : WidgetDataSource<WeatherState> {
    override val key = DataKey<WeatherState>("weather")
    override val permission: String? = null

    override fun load(request: LoadRequest): WeatherState {
        val place = DevicePlace.current(request.context, request.values)
        if (place == Place.NONE) return if (DevicePlace.active(request.context, request.values)) WeatherState.Locating else WeatherState.PlaceMissing
        return WeatherStore.load(request.context, place, request.now.zone)?.at(request.now.toLocalDateTime()) ?: WeatherState.Waiting
    }

    fun sample(today: LocalDate): WeatherState {
        val skies = listOf(Sky.PARTLY, Sky.RAIN, Sky.CLOUDY, Sky.CLEAR, Sky.SNOW, Sky.CLEAR, Sky.FOG)
        return WeatherState.Ready(WeatherHour(today.atTime(12, 0), 6.2, Sky.PARTLY, false), skies.mapIndexed { index, sky ->
            WeatherDay(today.plusDays(index.toLong()), sky, index % 3 - 1.0, 8.0 - index % 4, if (sky == Sky.RAIN) 80 else 20)
        })
    }
}
