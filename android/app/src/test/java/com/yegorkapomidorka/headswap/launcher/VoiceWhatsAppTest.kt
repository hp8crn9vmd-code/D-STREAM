package com.yegorkapomidorka.headswap.launcher

import java.net.URLDecoder
import org.junit.Assert.*
import org.junit.Test

class VoiceWhatsAppTest {
    private val app = AppRef("com.whatsapp","Main")
    private val contact = VoiceContact.Target(1,"Ahmed","+962791234567")

    @Test fun draftPreservesExactArabicAndEnglishBody() {
        val body = "سأصل إلى المطار! A+B & C #?"
        val link = VoiceWhatsApp.draftUri(app,contact,body)!!
        assertTrue(link.startsWith("https://wa.me/962791234567?text="))
        assertEquals(body,URLDecoder.decode(link.substringAfter("?text="),"UTF-8"))
        assertFalse(link.substringAfter("?text=").contains("&"))
        assertFalse(link.contains("#"))
    }

    @Test fun rejectsLocalNumberAndMalformedTargetsWithoutGuessing() {
        for (number in listOf("0791234567","+0791234567","+962 791234567","*123#","+962791234567;1"))
            assertNull(VoiceWhatsApp.draftUri(app,contact.copy(number=number),"Hello"))
        assertNull(VoiceWhatsApp.draftUri(app,contact.copy(contactId=0),"Hello"))
        assertNull(VoiceWhatsApp.draftUri(app.copy(pkg="other.app"),contact,"Hello"))
        assertNotNull(VoiceWhatsApp.draftUri(AppRef("com.whatsapp.w4b","Main"),contact,"Hello"))
    }

    @Test fun rejectsBlankAndInvalidBody() {
        for (body in listOf("", " ", "a".repeat(501), "x\ny"))
            assertNull(VoiceWhatsApp.draftUri(app,contact,body))
    }
}
