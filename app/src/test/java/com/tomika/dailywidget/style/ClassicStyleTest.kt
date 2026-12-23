package com.tomika.dailywidget.style

import org.junit.Assert.*
import org.junit.Test

class ClassicStyleTest {
    private val style = ClassicStyle
    private val base = WidgetSettings(style.id)
    private val pair = listOf(style.date, style.name)
    private fun rows(settings: WidgetSettings, width: Int, height: Int) = style.rows(settings.resolve(), width.toFloat(), height.toFloat())

    @Test fun automaticLayoutAdaptsToWideTallAndTinyBounds() {
        assertEquals(listOf(style.panels(base.resolve())), rows(base, 480, 80))
        assertEquals(3, rows(base, 80, 320).size)
        assertEquals(style.sections, rows(base, 40, 40).flatten().flatten())
        assertEquals(listOf(2, 1), rows(base, 240, 160).map { it.size })
    }

    @Test fun manualLayoutHonorsOrderVisibilityAndPartialRows() {
        val settings = base.with(style.order, style.sections.reversed().map { it.id }).with(style.name.on, false)
        val expected = listOf(style.events, style.birthdays, style.date).map { listOf(it) }
        assertEquals(listOf(expected), rows(settings.with(style.mode, LayoutMode.HORIZONTAL), 40, 400))
        assertEquals(expected.map { listOf(it) }, rows(settings.with(style.mode, LayoutMode.VERTICAL), 480, 80))
        assertEquals(listOf(expected.take(2), expected.drop(2)), rows(settings.with(style.mode, LayoutMode.GRID).with(style.columns, 2), 480, 80))
        val empty = style.sections.fold(base) { all, section -> all.with(section.on, false) }
        assertTrue(rows(empty, 1, 1).isEmpty())
        assertTrue(empty.plan(100, 100).texts.isEmpty())
    }

    @Test fun marginsSpacingAndMinimumWidthAffectAutomaticColumns() {
        assertEquals(3, rows(base, 360, 80).first().size)
        assertEquals(2, rows(base.with(style.marginLeft, 48).with(style.marginRight, 48).with(style.gap, 32), 360, 80).first().size)
        assertEquals(1, rows(base.with(style.minPanelWidth, 240), 360, 80).first().size)
    }

    @Test fun dateAndNameDayStayTogetherInTheirOwnOrder() {
        val settings = base.with(style.order, listOf(style.name, style.birthdays, style.date, style.events).map { it.id })
        assertEquals(listOf(pair.reversed(), listOf(style.birthdays), listOf(style.events)), style.panels(settings.resolve()))
        assertEquals(listOf(listOf(style.birthdays), listOf(style.date), listOf(style.events)),
            style.panels(settings.with(style.name.on, false).resolve()))
    }

    @Test fun datePairSharesALineWhenItFitsAndWrapsOtherwise() {
        val settings = base.with(style.birthdays.on, false).with(style.events.on, false).with(SharedOptions.datePattern, "2026")
        assertEquals("2026  Viktória", settings.plan(360, 160).texts.single())
        assertEquals("2026\nViktória", settings.plan(110, 160).texts.single())
    }

    @Test fun keepsTheOriginalWordingAndAffixes() {
        val texts = base.with(style.events.prefix, "[ ").with(style.events.suffix, " ]").plan(240, 400).texts
        assertTrue("12.24 · Anna\n12.29 · Péter" in texts)
        assertTrue("[ 12.23 - Karácsonyi vásár\n12.24 - Családi vacsora\n12.28 - Fogorvos ]" in texts)
        assertTrue(Message.CALENDAR_MISSING.name in base.plan(240, 400, Samples.data(eventFeed = Feed.PermissionMissing)).texts)
    }
}
