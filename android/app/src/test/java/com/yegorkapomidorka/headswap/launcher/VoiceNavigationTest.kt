package com.yegorkapomidorka.headswap.launcher

import org.junit.Assert.*
import org.junit.Test
import java.net.URLDecoder

class VoiceNavigationTest {
    @Test fun preservesArabicAndEnglishDestinationThroughEncoding() {
        for (destination in listOf("مطار الملكة علياء", "Queen Alia Airport", "  Amman  ", "A & B #2?")) {
            val uri = VoiceNavigation.uri(destination)!!
            assertTrue(uri.startsWith("google.navigation:q="))
            assertEquals(destination.trim(), URLDecoder.decode(uri.substringAfter("q="), "UTF-8"))
        }
    }

    @Test fun destinationCannotInjectAnotherParameterOrScheme() {
        val uri = VoiceNavigation.uri("Amman&mode=w#fragment")!!
        assertFalse(uri.contains("&"))
        assertFalse(uri.contains("#"))
        assertEquals("google.navigation:q=Amman%26mode%3Dw%23fragment", uri)
        assertTrue(VoiceNavigation.uri("https://example.com")!!.startsWith("google.navigation:q="))
    }

    @Test fun rejectsEmptyOversizedAndControlCharacterInput() {
        for (invalid in listOf("", " ", "a".repeat(501), "Amman\nAirport", "x\u0000y"))
            assertNull(VoiceNavigation.uri(invalid))
    }

    @Test fun requiresLiveReadyChildWithMatchingParentAndLease() {
        val ok = VoiceNavigation.Target(5,5,8,12,true,true)
        assertTrue(ok.eligible())
        for (invalid in listOf(ok.copy(parent=0),ok.copy(child=0),ok.copy(child=-1),
                ok.copy(child=5),ok.copy(leaseParent=6),ok.copy(leaseHandle=-1),
                ok.copy(mapsReady=false),ok.copy(connected=false))) assertFalse(invalid.eligible())
        assertNotEquals(ok, ok.copy(leaseHandle=13))
    }
}
