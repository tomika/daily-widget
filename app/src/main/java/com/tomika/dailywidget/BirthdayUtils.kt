package com.tomika.dailywidget

import java.time.LocalDate
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

object BirthdayUtils {
    private val knownFormats = listOf(
        DateTimeFormatter.ofPattern("yyyy-MM-dd"),
        DateTimeFormatter.ofPattern("MM-dd")
    )

    fun parseMonthDay(raw: String): MonthDay? {
        val normalized = raw.trim().removePrefix("--")
        knownFormats.forEach { formatter ->
            try {
                val parsed = formatter.parse(normalized)
                return MonthDay.of(parsed[java.time.temporal.ChronoField.MONTH_OF_YEAR], parsed[java.time.temporal.ChronoField.DAY_OF_MONTH])
            } catch (_: DateTimeParseException) {
            }
        }
        return null
    }

    fun nextOccurrence(monthDay: MonthDay, from: LocalDate): LocalDate {
        var date = monthDay.atYear(from.year)
        if (date.isBefore(from)) {
            date = monthDay.atYear(from.year + 1)
        }
        return date
    }
}
