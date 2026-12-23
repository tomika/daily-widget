package com.tomika.dailywidget.style

import org.junit.Assert.*
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.MonthDay
import java.time.ZoneId
import java.time.ZoneOffset

class WidgetSettingsTest {
    private val sheet = ModularStyle.CALENDAR_SHEET
    private val base = WidgetSettings(sheet.id)

    @Test fun aBirthdayStoredInSeveralAccountsIsListedOnce() {
        val today = LocalDate.of(2026, 12, 23)
        fun birthday(name: String, contact: String) = requireNotNull(BirthdaySource.item(MonthDay.of(12, 24), name, contact, today, 7, 2))
        val rows = listOf(birthday("Anna", "a"), birthday("Anna", "a"), birthday("Anna", "b"), birthday("Péter", ""), birthday("Éva", ""))
        assertEquals(listOf("Anna", "Anna", "Péter", "Éva"), BirthdaySource.listed(rows, emptySet()).map { it.title })
        assertEquals(listOf("Anna", "Péter", "Éva"), BirthdaySource.listed(rows, setOf(rows[0].id)).map { it.title })
    }

    @Test fun stylesDeclareUniqueStableIdentifiers() {
        assertEquals(listOf("sheet", "agenda", "floating", "nature", "classic"), WidgetStyles.all.map { it.id })
        WidgetStyles.all.forEach { style ->
            val settings = style.elements.flatMap { element ->
                element.settings.flatMap { listOf(it) + ((it as? NumberOption)?.companions ?: emptyList()) } + listOfNotNull(element.toggle)
            }
            assertEquals(style.id, settings.map { it.id }.distinct().size, settings.size)
            assertTrue(style.palette in settings)
            assertEquals(style.elements.size, style.elements.map { it.id }.distinct().size)
            // A misspelled dependency would silently keep outdated values.
            settings.flatMap { it.traits.resets }.forEach { id -> assertTrue("${style.id}.$id", settings.any { it.id == id }) }
        }
    }

    @Test fun onlyDifferencesAreStoredAndEachStyleKeepsItsOwn() {
        assertEquals(base, base.with(sheet.radius, 24))
        val changed = base.with(sheet.radius, 8)
        assertEquals(mapOf("sheet.background.radius" to "8"), changed.values)
        assertEquals(base, changed.with(sheet.radius, 24))
        val other = changed.copy(styleId = "agenda")
        assertEquals(24, other.resolve()[ModularStyle.AGENDA.radius])
        assertTrue(other.modified(sheet))
        assertFalse(other.modified(ModularStyle.AGENDA))
        assertEquals(base, changed.reset(sheet))
        val days = base.with(SharedOptions.eventDays, 14)
        assertEquals(14, days.copy(styleId = "classic").resolve()[SharedOptions.eventDays])
        assertEquals(days, days.reset(sheet))
    }

    @Test fun changingAFormReplacesItsTypographyButKeepsOtherElements() {
        val settings = base.with(sheet.date.size, 60).with(sheet.name.size, 30).withColor(sheet.date.color, false, 123)
        val changed = settings.with(sheet.dateForm, DateForm.LINE).resolve()
        assertEquals(18, changed[sheet.date.size])
        assertEquals(30, changed[sheet.name.size])
        assertEquals(Palettes.RED.tones(false).ink, changed.color(sheet.date.color, false))
        // Selecting the current form again is not a change.
        assertSame(settings, settings.with(sheet.dateForm, DateForm.BLOCK))
    }

    @Test fun palettesColorEverythingUntilAColorIsChosenForOneMode() {
        val sky = base.with(sheet.palette, Palettes.SKY).withColor(sheet.background, true, 42)
        val values = sky.resolve()
        assertEquals(Palettes.SKY.tones(false).background, values.color(sheet.background, false))
        assertEquals(42, values.color(sheet.background, true))
        assertEquals(Palettes.PLUM.tones(true).background, sky.with(sheet.palette, Palettes.PLUM).resolve().color(sheet.background, true))
    }

    @Test fun unreadableValuesFallBackToDefaults() {
        val broken = WidgetSettings("sheet", mapOf("sheet.background.radius" to "x", "sheet.date.form" to "?", "sheet.palette" to "gone",
            "sheet.background.opacity" to "900", "shared.date.pattern" to "HH")).resolve()
        assertEquals(24, broken[sheet.radius])
        assertEquals(DateForm.BLOCK, broken[sheet.dateForm])
        assertEquals(Palettes.RED, broken[sheet.palette])
        assertEquals(100, broken[sheet.backgroundOpacity])
        assertEquals("", broken[SharedOptions.datePattern])
        assertEquals(WidgetStyles.default, WidgetSettings("removed").style)
        assertEquals(listOf("events", "date", "name", "birthdays"), ClassicStyle.order.decode("events,nothing,date,events"))
    }

    @Test fun earlierPreferencesBecomeTheClassicStyle() {
        assertNull(LegacySettings.migrate(mapOf("name_days" to "01-01=X")))
        val settings = requireNotNull(LegacySettings.migrate(mapOf("bg_color" to 0x80FFEEDD.toInt(), "dark_bg_color" to 0xFF102030.toInt(),
            "font_size" to 16, "text_color" to 0xFF00FF00.toInt(), "visible_EVENTS" to false, "size_DATE" to 30, "style_DATE" to 3,
            "family_DATE" to "serif", "dark_color_DATE" to 0xFF123456.toInt(), "order_BIRTHDAYS" to 0, "order_DATE" to 1,
            "order_NAME_DAY" to 2, "order_EVENTS" to 3, "theme" to "DARK", "layout_mode" to "GRID", "columns" to 3, "margin_left" to 20,
            "section_gap" to 11, "prefix_DATE" to "Ma: ", "date_pattern" to "yyyy-MM-dd", "birthday_days" to 14,
            "birthday_date_style" to "RELATIVE")))
        val style = ClassicStyle
        val values = settings.resolve()
        assertEquals(style, settings.style)
        assertEquals(TextLook(WidgetFont.SERIF, 30f, true, true, 0xFF00FF00.toInt()),
            TextLook(values[style.date.type.font], values[style.date.type.size].toFloat(), values[style.date.type.bold],
                values[style.date.type.italic], values.color(style.date.type.color, false)))
        assertEquals(0xFF123456.toInt(), values.color(style.date.type.color, true))
        assertEquals(0xFFFFEEDD.toInt(), values.color(style.background, false))
        assertEquals(50, values[style.opacityLight])
        assertEquals(100, values[style.opacityDark])
        assertFalse(values[style.events.on])
        assertEquals(listOf("birthdays", "date", "name", "events"), values[style.order])
        assertEquals(WidgetTheme.DARK, values[SharedOptions.theme])
        assertEquals(LayoutMode.GRID, values[style.mode])
        assertEquals(listOf(3, 20, 11, 14), listOf(values[style.columns], values[style.marginLeft], values[style.gap], values[SharedOptions.birthdayDays]))
        assertEquals("Ma: ", values[style.date.prefix])
        assertEquals("yyyy-MM-dd", values[SharedOptions.datePattern])
        assertEquals(BirthdayDateStyle.RELATIVE, values[style.birthdayDates])
    }

    @Test fun theOldestGlobalFontSettingsStillApplyToEverySection() {
        val values = requireNotNull(LegacySettings.migrate(mapOf("font_size" to 22, "font_style" to 1, "text_color" to 5))).resolve()
        ClassicStyle.sections.forEach {
            assertEquals(22, values[it.type.size])
            assertTrue(values[it.type.bold])
            assertFalse(values[it.type.italic])
            assertEquals(5, values.color(it.type.color, false))
        }
    }

    private val zone = ZoneId.of("Europe/Budapest")
    private val today = LocalDate.of(2026, 12, 23)
    private fun day(offset: Long) = today.plusDays(offset).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    private fun at(time: LocalDateTime) = time.atZone(zone).toInstant()
    private fun instance(begin: LocalDateTime, end: LocalDateTime) =
        EventInstance(7, at(begin).toEpochMilli(), at(end).toEpochMilli(), false, "X")
    private fun item(instance: EventInstance, now: LocalDateTime = today.atTime(12, 0), keep: Long = 0) =
        EventSource.item(instance, zone, at(now), Duration.ofHours(keep), today.plusDays(7))
    private fun event(date: LocalDate, instance: EventInstance, time: LocalTime? = null, past: Boolean = false) =
        Upcoming(UpcomingKind.EVENT, date, "X", time, past, "event:7@${instance.begin}", Origin.Event(7, instance.begin, instance.end))

    @Test fun calendarInstancesKeepTheirLocalDay() {
        fun allDay(from: Long, to: Long) = EventInstance(7, day(from), day(to), true, "X")
        // In UTC yesterday's all-day event ends at 01:00 local time, but it must not linger today.
        assertNull(item(allDay(-1, 0), today.atTime(0, 30)))
        assertEquals(event(today, allDay(0, 1)), item(allDay(0, 1), today.atTime(23, 59)))
        assertEquals(event(today, allDay(-2, 3)), item(allDay(-2, 3)))
        assertNull(item(allDay(8, 9)))
        val evening = instance(today.atTime(17, 30), today.atTime(19, 0))
        assertEquals(event(today, evening, LocalTime.of(17, 30)), item(evening))
        val night = instance(today.minusDays(1).atTime(22, 0), today.atTime(14, 0))
        assertEquals(event(today, night), item(night))
    }

    @Test fun eventsDisappearWhenTheirTimeAfterTheEndIsOver() {
        val morning = instance(today.atTime(8, 0), today.atTime(9, 0))
        assertEquals(event(today, morning, LocalTime.of(8, 0)), item(morning, today.atTime(8, 59)))
        assertNull(item(morning, today.atTime(9, 0)))
        assertEquals(event(today, morning, LocalTime.of(8, 0), past = true), item(morning, today.atTime(9, 0), keep = 3))
        assertNull(item(morning, today.atTime(12, 0), keep = 3))
        val yesterday = instance(today.minusDays(1).atTime(20, 0), today.minusDays(1).atTime(21, 0))
        assertEquals(event(today.minusDays(1), yesterday, LocalTime.of(20, 0), past = true), item(yesterday, keep = 24))
        val trip = EventInstance(7, day(-4), day(-1), true, "X")
        assertEquals(event(today.minusDays(2), trip, past = true), item(trip, keep = 48))
    }

    @Test fun theNextRefreshIsAtTheEndAndAtTheDisappearanceOfAnEvent() {
        val morning = instance(today.atTime(8, 0), today.atTime(9, 0))
        fun next(hour: Int, keep: Long) = EventSource.nextChange(morning, zone, at(today.atTime(hour, 0)), Duration.ofHours(keep))
        assertEquals(at(today.atTime(9, 0)), next(8, 3))
        assertEquals(at(today.atTime(12, 0)), next(9, 3))
        assertNull(next(12, 3))
        assertNull(next(9, 0))
    }

    @Test fun birthdaysStayForTheChosenDays() {
        fun birthday(offset: Long, keep: Int = 2) =
            BirthdaySource.item(MonthDay.from(today.plusDays(offset)), "Anna", "key", today, 7, keep)?.let { it.date to it.past }
        assertEquals(today.minusDays(2) to true, birthday(-2))
        assertNull(birthday(-3))
        assertNull(birthday(-1, keep = 0))
        assertEquals(today to false, birthday(0))
        assertEquals(today.plusDays(7) to false, birthday(7))
        assertNull(birthday(8))
        val newYear = LocalDate.of(2027, 1, 1)
        assertEquals(LocalDate.of(2026, 12, 31), BirthdaySource.item(MonthDay.of(12, 31), "Anna", "key", newYear, 7, 2)?.date)
    }

    @Test fun nameDaysChangeAtMidnightUnlessTheyAreKept() {
        val names = mapOf("12-23" to "Viktória", "12-22" to "Zénó", "12-20" to "Teofil")
        assertEquals(NameDays(Upcoming(UpcomingKind.NAME_DAY, today, "Viktória", id = "name:2026-12-23")),
            NameDaySource.days(names, today, 0, emptySet()))
        assertEquals(listOf("Teofil", "Zénó"), NameDaySource.days(names, today, 3, emptySet()).past.map { it.title })
        val dismissed = NameDaySource.days(names, today, 3, setOf("name:2026-12-23", "name:2026-12-22"))
        assertNull(dismissed.today)
        assertEquals(listOf("Teofil"), dismissed.past.map { it.title })
    }

    @Test fun lingeringAndDismissalStartWithTheRequestedDefaults() {
        val values = base.resolve()
        assertEquals(listOf(0, 2, 0), listOf(SharedOptions.nameDayKeep, SharedOptions.birthdayKeep, SharedOptions.eventKeep).map { values[it] })
        assertEquals(DismissMode.ASK, values[SharedOptions.dismissMode(Samples.pastBirthday)])
        assertEquals(DismissMode.NEVER, values[SharedOptions.dismissMode(Samples.birthdays.first())])
    }

    @Test fun opacityReplacesTheAlphaChannel() {
        assertEquals(0x00123456, 0xFF123456.toInt().withOpacity(0))
        assertEquals(0xFF123456.toInt(), 0x00123456.withOpacity(100))
        assertEquals(0x80, 0x123456.withOpacity(50) ushr 24)
    }
}
