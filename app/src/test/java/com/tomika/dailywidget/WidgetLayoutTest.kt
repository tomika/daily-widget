package com.tomika.dailywidget

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class WidgetLayoutTest {
    private fun config() = WidgetConfig(SectionType.entries.associateWith { true }, SectionType.entries,
        16, 0, 0xFF111111.toInt(), 0, 7, 7)

    @Test fun automaticLayoutAdaptsToWideTallAndTinyBounds() {
        val config = config()
        assertEquals(listOf(WidgetLayout.panels(config)), WidgetLayout.rows(config, 480, 80))
        assertEquals(3, WidgetLayout.rows(config, 80, 320).size)
        assertEquals(SectionType.entries, WidgetLayout.rows(config, 40, 40).flatten().flatten())
        assertEquals(listOf(2, 1), WidgetLayout.rows(config, 240, 160).map { it.size })
    }

    @Test fun manualLayoutHonorsOrderVisibilityAndPartialRows() {
        val config = config().copy(sectionOrder = SectionType.entries.reversed(),
            visibility = SectionType.entries.associateWith { it != SectionType.NAME_DAY })
        val expected = listOf(SectionType.EVENTS, SectionType.BIRTHDAYS, SectionType.DATE).map { listOf(it) }
        assertEquals(listOf(expected), WidgetLayout.rows(config.copy(layoutMode = LayoutMode.HORIZONTAL), 40, 400))
        assertEquals(expected.map { listOf(it) }, WidgetLayout.rows(config.copy(layoutMode = LayoutMode.VERTICAL), 480, 80))
        assertEquals(listOf(expected.take(2), expected.drop(2)),
            WidgetLayout.rows(config.copy(layoutMode = LayoutMode.GRID, columns = 2), 480, 80))
        assertTrue(WidgetLayout.rows(config.copy(visibility = emptyMap()), 1, 1).isEmpty())
    }

    @Test fun marginsSpacingAndMinimumWidthAffectAutomaticColumns() {
        val base = config()
        assertEquals(3, WidgetLayout.rows(base, 360, 80).first().size)
        assertEquals(2, WidgetLayout.rows(base.copy(marginLeftDp = 48, marginRightDp = 48,
            sectionGapDp = 32), 360, 80).first().size)
        assertEquals(1, WidgetLayout.rows(base.copy(minPanelWidthDp = 240), 360, 80).first().size)
    }

    @Test fun bulkColorKeepsOtherPaletteAndTypography() {
        val base = config().copy(appearances = mapOf(SectionType.DATE to
            SectionAppearance("serif", 30, 2, 12, 34)))
        val dark = base.withTextColor(56, true)
        assertEquals(base.appearance(SectionType.DATE).copy(darkColor = 56), dark.appearance(SectionType.DATE))
        SectionType.entries.forEach { assertEquals(56, dark.appearance(it, true).color) }
        val light = dark.withTextColor(78, false)
        SectionType.entries.forEach {
            assertEquals(78, light.appearance(it).color)
            assertEquals(56, light.appearance(it, true).color)
        }
    }

    @Test fun dateAndNameDayStayTogetherAndRespectVisibilityAndRelativeOrder() {
        val config = config().copy(sectionOrder = listOf(SectionType.NAME_DAY, SectionType.BIRTHDAYS,
            SectionType.DATE, SectionType.EVENTS))
        assertEquals(listOf(listOf(SectionType.NAME_DAY, SectionType.DATE), listOf(SectionType.BIRTHDAYS),
            listOf(SectionType.EVENTS)), WidgetLayout.panels(config))
        assertEquals(listOf(listOf(SectionType.BIRTHDAYS), listOf(SectionType.DATE), listOf(SectionType.EVENTS)),
            WidgetLayout.panels(config.copy(visibility = config.visibility + (SectionType.NAME_DAY to false))))
    }

    @Test fun defaultsUseDistinctTypographyAndResetClearsLabelsWithoutChangingColors() {
        val config = config()
        assertEquals(1, config.appearance(SectionType.DATE).style)
        assertEquals(2, config.appearance(SectionType.NAME_DAY).style)
        assertEquals(0, config.appearance(SectionType.BIRTHDAYS).style)
        assertEquals(14, config.appearance(SectionType.EVENTS).sizeSp)
        assertEquals(16, config.appearance(SectionType.DATE).sizeSp)
        val custom = config.withTextColor(123, true).copy(sectionTexts = mapOf(SectionType.DATE to SectionText("label", "!")))
        val reset = custom.withDefaultTypographyAndLabels()
        assertTrue(reset.sectionTexts.isEmpty())
        assertEquals(123, reset.appearance(SectionType.DATE).darkColor)
    }

    @Test fun datePatternsValidateDateFieldsAndFallBackSafely() {
        assertTrue(DatePatterns.valid(""))
        assertTrue(DatePatterns.valid("yyyy-MM-dd"))
        assertTrue(DatePatterns.valid("EEEE, MMMM d"))
        assertFalse(DatePatterns.valid("HH:mm"))
        assertFalse(DatePatterns.valid("yyyy '"))
        val date = LocalDate.of(2024, 2, 29)
        assertEquals("2024-02-29", DatePatterns.format(date, "HH:mm", "yyyy-MM-dd", Locale.ENGLISH))
        assertEquals("February 29, 2024", DatePatterns.format(date, "", "MMMM d, yyyy", Locale.ENGLISH))
        assertEquals("2024. február 29.", DatePatterns.format(date, "", "yyyy. MMMM d.", Locale.forLanguageTag("hu")))
    }
}
