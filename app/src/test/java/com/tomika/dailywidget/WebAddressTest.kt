package com.tomika.dailywidget

import org.junit.Assert.*
import org.junit.Test

class WebAddressTest {
    @Test fun addressesWorkTheWayPeopleTypeThem() {
        assertEquals("https://idokep.hu", WebAddress.url("idokep.hu"))
        assertEquals("https://www.idokep.hu/idojaras/Szeged?a=1#b", WebAddress.url("  www.idokep.hu/idojaras/Szeged?a=1#b "))
        assertEquals("http://időkép.hu", WebAddress.url("HTTP://időkép.hu"))
        assertEquals("https://example.com:8080/x", WebAddress.url("https://example.com:8080/x"))
        assertEquals("idokep.hu", WebAddress.host("https://www.idokep.hu/idojaras"))
    }

    @Test fun everythingElseIsRejected() {
        listOf("idokep", "idokep.", ".hu", "két szó.hu", "javascript:alert(1)", "javascript://a.hu/%0Aalert(1)", "intent://a.hu#Intent;end",
            "file:///sdcard/a.html", "content://a.b/c", "https://", "https://bank.hu@evil.com", "tel:123.45").forEach {
            assertNull(it, WebAddress.url(it))
            assertFalse(it, WebAddress.valid(it))
        }
        assertTrue(WebAddress.valid(""))
        assertNull(WebAddress.url(""))
    }
}
