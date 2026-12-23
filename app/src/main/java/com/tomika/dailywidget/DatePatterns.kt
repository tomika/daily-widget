package com.tomika.dailywidget

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

object DatePatterns {
    fun valid(pattern: String): Boolean = pattern.isEmpty() || runCatching {
        DateTimeFormatter.ofPattern(pattern, Locale.ROOT).format(LocalDate.of(2024, 2, 29))
    }.isSuccess

    fun format(date: LocalDate, pattern: String, defaultPattern: String, locale: Locale): String =
        runCatching { date.format(DateTimeFormatter.ofPattern(pattern.ifEmpty { defaultPattern }, locale)) }
            .getOrElse { date.format(DateTimeFormatter.ofPattern(defaultPattern, locale)) }
}
