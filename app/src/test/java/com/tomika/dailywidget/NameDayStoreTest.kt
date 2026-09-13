package com.tomika.dailywidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NameDayStoreTest {
    @Test
    fun serializesAndDeserializesNameDays() {
        val source = mapOf("05-28" to "Emil, Csanád", "12-24" to "Ádám, Éva")
        val serialized = NameDayStore.serialize(source)
        val restored = NameDayStore.deserialize(serialized)
        assertEquals(source, restored)
    }

    @Test
    fun ignoresInvalidLinesOnImport() {
        val restored = NameDayStore.deserialize(
            """
            invalid
            05-28=Emil, Csanád
            5-28=wrong
            """.trimIndent()
        )
        assertEquals(mapOf("05-28" to "Emil, Csanád"), restored)
    }

    @Test
    fun bundledNameDaysCoverEveryDayOfTheYear() {
        val names = NameDayProvider.defaultNames

        assertEquals(365, names.size)
        assertEquals("Fruzsina", names["01-01"])
        assertEquals("Ulrik", names["07-04"])
        assertEquals("Szilveszter", names["12-31"])
        assertTrue(names.values.all(String::isNotBlank))
    }
}
