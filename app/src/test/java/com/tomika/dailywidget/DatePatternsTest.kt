package com.tomika.dailywidget

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class DatePatternsTest {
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
