package com.tomika.dailywidget

import java.time.LocalDate
import java.time.MonthDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BirthdayUtilsTest {
    @Test
    fun parsesSupportedBirthdayFormats() {
        assertEquals(MonthDay.of(5, 28), BirthdayUtils.parseMonthDay("1987-05-28"))
        assertEquals(MonthDay.of(5, 28), BirthdayUtils.parseMonthDay("--05-28"))
        assertEquals(MonthDay.of(5, 28), BirthdayUtils.parseMonthDay("05-28"))
        assertNull(BirthdayUtils.parseMonthDay("invalid"))
    }

    @Test
    fun computesNextOccurrenceFromCurrentDate() {
        val from = LocalDate.of(2026, 5, 28)
        assertEquals(LocalDate.of(2026, 5, 28), BirthdayUtils.nextOccurrence(MonthDay.of(5, 28), from))
        assertEquals(LocalDate.of(2027, 5, 1), BirthdayUtils.nextOccurrence(MonthDay.of(5, 1), from))
    }
}
