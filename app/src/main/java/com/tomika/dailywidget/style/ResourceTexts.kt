package com.tomika.dailywidget.style

import android.content.Context
import android.text.format.DateFormat
import com.tomika.dailywidget.DatePatterns
import com.tomika.dailywidget.R
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

class ResourceTexts(private val context: Context) : WidgetTexts {
    private val locale = context.resources.configuration.locales[0]
    private fun LocalDate.with(pattern: String) = format(DateTimeFormatter.ofPattern(pattern, locale))
    private fun String.title() = replaceFirstChar { it.titlecase(locale) }

    override fun month(date: LocalDate) = date.with("LLLL")
    override fun weekday(date: LocalDate) = date.with("EEEE")
    override fun weekdayShort(date: LocalDate) = date.with("EEE")
    override fun weekdayTitle(date: LocalDate) = weekday(date).title()
    override fun date(date: LocalDate, shape: DateShape) = date.with(context.getString(when (shape) {
        DateShape.FULL -> R.string.weekday_date_pattern
        DateShape.LONG -> R.string.month_day_pattern
        DateShape.SHORT_FULL -> R.string.short_weekday_date_pattern
        DateShape.SHORT -> R.string.short_month_day_pattern
    })).let { if (shape == DateShape.LONG || shape == DateShape.SHORT) it else it.title() }
    override fun pattern(date: LocalDate, pattern: String) =
        DatePatterns.format(date, pattern, context.getString(R.string.default_date_pattern), locale)

    override fun near(today: LocalDate, date: LocalDate) = when (ChronoUnit.DAYS.between(today, date)) {
        -2L -> context.getString(R.string.relative_day_before_yesterday)
        -1L -> context.getString(R.string.relative_yesterday)
        0L -> context.getString(R.string.relative_today)
        1L -> context.getString(R.string.relative_tomorrow)
        in 2L..6L -> context.resources.getStringArray(R.array.relative_weekdays)[date.dayOfWeek.value - 1]
        else -> date(date, DateShape.SHORT)
    }
    override fun dayTitle(today: LocalDate, date: LocalDate) =
        (if (ChronoUnit.DAYS.between(today, date) in 2L..6L) weekday(date) else near(today, date)).title()
    override fun numeric(date: LocalDate) = date.with(context.getString(R.string.short_date_pattern))

    override fun relative(today: LocalDate, date: LocalDate): String {
        val days = ChronoUnit.DAYS.between(today, date)
        if (days < -2) return numeric(date)
        if (days < 2) return near(today, date)
        if (days == 2L) return context.getString(R.string.relative_day_after_tomorrow)
        val weekday = context.resources.getStringArray(R.array.relative_weekdays)[date.dayOfWeek.value - 1]
        fun monday(day: LocalDate) = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return when (val weeks = ChronoUnit.WEEKS.between(monday(today), monday(date)).toInt()) {
            0 -> context.getString(R.string.relative_this_week, weekday)
            1 -> context.getString(R.string.relative_next_week, weekday)
            else -> context.resources.getQuantityString(R.plurals.relative_weeks_later, weeks, weeks, weekday)
        }
    }

    override fun time(time: LocalTime): String =
        time.format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm a", locale))
    override fun birthday(name: String): String = context.getString(R.string.birthday_of, name)
    override fun nameDay(name: String): String = context.getString(R.string.name_day_of, name)
    override fun message(message: Message): String = context.getString(when (message) {
        Message.NO_NAME_DAY -> R.string.no_name_day
        Message.NO_BIRTHDAYS -> R.string.no_birthdays
        Message.NO_EVENTS -> R.string.no_events
        Message.NOTHING_UPCOMING -> R.string.nothing_upcoming
        Message.CONTACTS_MISSING -> R.string.contacts_missing
        Message.CALENDAR_MISSING -> R.string.calendar_missing
        Message.WEATHER_PLACE_MISSING -> R.string.weather_place_missing
        Message.WEATHER_LOCATING -> R.string.weather_locating
        Message.WEATHER_WAITING -> R.string.weather_waiting
    })
    override fun sky(sky: Sky, night: Boolean): String = context.getString(when (sky) {
        Sky.CLEAR -> if (night) R.string.sky_clear_night else R.string.sky_clear
        Sky.PARTLY -> R.string.sky_partly
        Sky.CLOUDY -> R.string.sky_cloudy
        Sky.FOG -> R.string.sky_fog
        Sky.RAIN -> R.string.sky_rain
        Sky.SNOW -> R.string.sky_snow
        Sky.THUNDER -> R.string.sky_thunder
    })
}
