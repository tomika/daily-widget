package com.tomika.dailywidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class NameDayImportTest {
    @Test fun importsBomWindowsLinesAndLeapDay() {
        assertEquals(mapOf("02-29" to "Elemér", "07-26" to "Anna, Anikó"),
            NameDayStore.importFile("\uFEFF02-29=Elemér\r\n07-26= Anna, Anikó, Anna\r\n"))
    }
    @Test fun rejectsImpossibleDatesDuplicatesAndEmptyFiles() {
        listOf("02-30=Anna", "04-31=Anna", "13-01=Anna", "1-01=Anna",
            "01-01=Anna\n01-01=Éva", "01-01=,,,", "wrong", "").forEach { raw ->
            assertThrows(IllegalArgumentException::class.java) { NameDayStore.importFile(raw) }
        }
    }
    @Test fun preservesExportedUnicodeNamesAndDates() {
        val names = NameDayProvider.defaultNames + ("02-29" to "Árvíztűrő")
        assertEquals(names, NameDayStore.importFile(NameDayStore.serialize(names)))
    }
}
