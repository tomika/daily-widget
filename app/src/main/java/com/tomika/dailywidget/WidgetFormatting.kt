package com.tomika.dailywidget

import android.content.Context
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

internal fun SectionType.label(context: Context): String = context.getString(when (this) {
    SectionType.DATE -> R.string.section_date
    SectionType.NAME_DAY -> R.string.section_nameday
    SectionType.BIRTHDAYS -> R.string.section_birthdays
    SectionType.EVENTS -> R.string.section_events
})

object WidgetFormatting {
    fun decorate(context: Context, config: WidgetConfig, section: SectionType, text: String): String {
        val affixes = config.sectionTexts[section] ?: SectionText()
        return affixes.prefix.orEmpty() + text + affixes.suffix
    }

    fun date(context: Context, config: WidgetConfig, date: LocalDate): String = DatePatterns.format(
        date, config.datePattern, context.getString(R.string.default_date_pattern),
        context.resources.configuration.locales[0])
}
