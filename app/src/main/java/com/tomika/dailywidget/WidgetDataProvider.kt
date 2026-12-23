package com.tomika.dailywidget

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

object WidgetDataProvider {
    private fun shortDate(context: Context, date: LocalDate): String = date.format(
        DateTimeFormatter.ofPattern(context.getString(R.string.short_date_pattern), context.resources.configuration.locales[0]))

    fun buildLines(context: Context, config: WidgetConfig, now: LocalDate = LocalDate.now()): List<String> {
        return config.sectionOrder
            .filter { config.visibility[it] == true }
            .flatMap { sectionLines(context, config, it, now) }
    }

    fun sectionLines(context: Context, config: WidgetConfig, section: SectionType,
                     now: LocalDate = LocalDate.now()): List<String> {
        val lines = when (section) {
        SectionType.DATE -> listOf(WidgetFormatting.date(context, config, now))
        SectionType.NAME_DAY -> listOf(NameDayProvider.getNameDay(context, now))
        SectionType.BIRTHDAYS -> birthdayLines(context, now, config.birthdayDaysAhead, config.birthdayDateStyle)
        SectionType.EVENTS -> eventLines(context, now, config.eventDaysAhead)
        }
        return WidgetFormatting.decorate(context, config, section, lines.joinToString("\n")).split("\n")
    }

    fun birthdayDateLabel(context: Context, now: LocalDate, date: LocalDate,
                          style: BirthdayDateStyle): String {
        if (style == BirthdayDateStyle.DATE || date.isBefore(now)) return shortDate(context, date)
        val days = ChronoUnit.DAYS.between(now, date).toInt()
        if (days == 0) return context.getString(R.string.relative_today)
        if (days == 1) return context.getString(R.string.relative_tomorrow)
        if (days == 2) return context.getString(R.string.relative_day_after_tomorrow)

        val weekdays = context.resources.getStringArray(R.array.relative_weekdays)
        val weekday = weekdays[date.dayOfWeek.value - 1]
        val thisMonday = now.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
        val dateMonday = date.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
        return when (val weeks = ChronoUnit.WEEKS.between(thisMonday, dateMonday).toInt()) {
            0 -> context.getString(R.string.relative_this_week, weekday)
            1 -> context.getString(R.string.relative_next_week, weekday)
            else -> context.resources.getQuantityString(R.plurals.relative_weeks_later,
                weeks, weeks, weekday)
        }
    }

    private fun birthdayLines(context: Context, now: LocalDate, daysAhead: Int,
                              style: BirthdayDateStyle): List<String> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return listOf(context.getString(R.string.contacts_missing))
        }

        val rows = mutableListOf<Pair<LocalDate, String>>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Event.START_DATE,
            ContactsContract.Data.DISPLAY_NAME
        )
        val selection = "${ContactsContract.Data.MIMETYPE}=? AND ${ContactsContract.CommonDataKinds.Event.TYPE}=?"
        val args = arrayOf(
            ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE,
            ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY.toString()
        )

        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            projection,
            selection,
            args,
            null
        )?.use { cursor ->
            val dateIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Event.START_DATE)
            val nameIndex = cursor.getColumnIndex(ContactsContract.Data.DISPLAY_NAME)
            while (cursor.moveToNext()) {
                val rawDate = cursor.getString(dateIndex) ?: continue
                val name = cursor.getString(nameIndex) ?: continue
                val monthDay = BirthdayUtils.parseMonthDay(rawDate) ?: continue
                val next = BirthdayUtils.nextOccurrence(monthDay, now)
                val diff = ChronoUnit.DAYS.between(now, next)
                if (diff in 0..daysAhead.toLong()) {
                    rows += next to name
                }
            }
        }

        if (rows.isEmpty()) return listOf(context.getString(R.string.no_birthdays))
        return rows.sortedBy { it.first }.map { (date, name) ->
            context.getString(R.string.birthday_line, birthdayDateLabel(context, now, date, style), name)
        }
    }

    private fun eventLines(context: Context, now: LocalDate, daysAhead: Int): List<String> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return listOf(context.getString(R.string.calendar_missing))
        }

        val zone = ZoneId.systemDefault()
        val beginMillis = now.atStartOfDay(zone).toInstant().toEpochMilli()
        val endMillis = now.plusDays(daysAhead.toLong() + 1).atStartOfDay(zone).toInstant().toEpochMilli()

        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(beginMillis.toString())
            .appendPath(endMillis.toString())
            .build()

        val rows = mutableListOf<Pair<LocalDate, String>>()
        context.contentResolver.query(
            uri,
            arrayOf(CalendarContract.Instances.BEGIN, CalendarContract.Instances.TITLE),
            null,
            null,
            CalendarContract.Instances.BEGIN + " ASC"
        )?.use { cursor ->
            val beginIndex = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
            val titleIndex = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
            while (cursor.moveToNext()) {
                val begin = cursor.getLong(beginIndex)
                val title = cursor.getString(titleIndex) ?: continue
                val date = Instant.ofEpochMilli(begin).atZone(zone).toLocalDate()
                rows += date to title
            }
        }

        if (rows.isEmpty()) return listOf(context.getString(R.string.no_events))
        return rows.map { (date, title) ->
            "${shortDate(context, date)} - $title"
        }
    }
}
