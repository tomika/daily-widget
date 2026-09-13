package com.tomika.dailywidget

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

object WidgetDataProvider {
    private val huDateFormatter = DateTimeFormatter.ofPattern("yyyy. MMMM d.", Locale("hu", "HU"))
    private val shortDateFormatter = DateTimeFormatter.ofPattern("MM.dd")

    fun buildLines(context: Context, config: WidgetConfig, now: LocalDate = LocalDate.now()): List<String> {
        return config.sectionOrder
            .filter { config.visibility[it] == true }
            .flatMap { sectionLines(context, config, it, now) }
    }

    fun sectionLines(context: Context, config: WidgetConfig, section: SectionType,
                     now: LocalDate = LocalDate.now()): List<String> = when (section) {
        SectionType.DATE -> listOf("Dátum: ${now.format(huDateFormatter)}")
        SectionType.NAME_DAY -> listOf("Névnap: ${NameDayProvider.getNameDay(context, now)}")
        SectionType.BIRTHDAYS -> birthdayLines(context, now, config.birthdayDaysAhead)
        SectionType.EVENTS -> eventLines(context, now, config.eventDaysAhead)
    }

    private fun birthdayLines(context: Context, now: LocalDate, daysAhead: Int): List<String> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return listOf("Születésnapok: névjegyengedély hiányzik")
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

        if (rows.isEmpty()) return listOf("Születésnapok: nincs a következő napokban")
        return listOf("Születésnapok:") + rows.sortedBy { it.first }.map { (date, name) ->
            "${date.format(shortDateFormatter)} - $name"
        }
    }

    private fun eventLines(context: Context, now: LocalDate, daysAhead: Int): List<String> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return listOf("Események: naptárengedély hiányzik")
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

        if (rows.isEmpty()) return listOf("Események: nincs közelgő bejegyzés")
        return listOf("Események:") + rows.map { (date, title) ->
            "${date.format(shortDateFormatter)} - $title"
        }
    }
}
