package com.yegorkapomidorka.headswap.launcher

import java.net.URLEncoder

/** Official click-to-chat fallback only. A prepared message is not a sent message. */
internal object VoiceWhatsApp {
    fun draftUri(app: AppRef, contact: VoiceContact.Target, body: String): String? {
        if (app.pkg !in setOf("com.whatsapp", "com.whatsapp.w4b")) return null
        if (contact.contactId <= 0 || contact.name.isBlank()) return null
        val number = VoiceContact.numberKey(contact.number) ?: return null
        // Require explicit international format: never guess a country code from locale.
        if (number != contact.number || !number.startsWith("+") || number.startsWith("+0")) return null
        if (body.isBlank() || body.length > 500 || body.any { it.isISOControl() }) return null
        return "https://wa.me/" + number.removePrefix("+") + "?text=" +
            URLEncoder.encode(body, "UTF-8").replace("+", "%20")
    }
}
