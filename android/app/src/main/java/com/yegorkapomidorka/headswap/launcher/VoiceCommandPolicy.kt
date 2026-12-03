package com.yegorkapomidorka.headswap.launcher

import java.util.Locale

/**
 * A conservative, local command fallback. This does not call Gemini or execute actions.
 * External recognizers or language models must use the same action authorization boundary.
 */
object VoiceCommandPolicy {
    sealed interface Action {
        data class Open(val ref: AppRef) : Action
        data class Navigate(val destination: String) : Action
        data class Call(val contact: String) : Action
        data class Message(val ref: AppRef, val contact: String, val body: String) : Action
        data class SearchMusic(val ref: AppRef, val query: String) : Action
        data class Volume(val direction: Int) : Action
    }

    data class App(val ref: AppRef, val label: String, val musicSearchSupported: Boolean = false)
    data class Context(val slots: List<DriveProfile.Slot>, val apps: List<App>,
                       val musicPackage: String? = null)
    enum class Reason { UNRECOGNIZED, MISSING_ARGUMENT, NOT_AVAILABLE, AMBIGUOUS, NOT_SELECTED, INVALID_INPUT }
    sealed interface Result {
        data class Ready(val action: Action, val confirmationRequired: Boolean = false) : Result
        data class Rejected(val reason: Reason) : Result
    }

    private const val WHATSAPP = "com.whatsapp"
    private const val WHATSAPP_BUSINESS = "com.whatsapp.w4b"
    private fun normalize(s: String): String = s.trim().lowercase(Locale.ROOT)
        .replace(Regex("[\\u064B-\\u065F\\u0670\\u0640]"), "")
        .replace(Regex("[أإآ]"), "ا")
        .replace(Regex("\\s+"), " ")

    private fun available(ctx: Context): List<DriveProfile.Slot> =
        DriveProfile.visibleApps(ctx.slots).filter { it.availability == DriveProfile.Availability.AVAILABLE && it.ref != null }

    private fun reject(reason: Reason) = Result.Rejected(reason)
    private fun fixed(ctx: Context, role: DriveProfile.Role): AppRef? =
        available(ctx).firstOrNull { it.role == role }?.ref
    private fun matches(text: String, patterns: List<String>): String? {
        for (pattern in patterns) {
            val prefix = normalize(pattern)
            if (text == prefix) return ""
            if (text.startsWith("$prefix ")) return text.substring(prefix.length + 1).trim()
        }
        return null
    }

    /** Whole command patterns, never substring activation or arbitrary intent/URI construction. */
    fun interpret(raw: String, ctx: Context): Result {
        if (raw.length > 500 || raw.any { it.isISOControl() }) return reject(Reason.INVALID_INPUT)
        val text = normalize(raw)
        if (text.isBlank()) return reject(Reason.MISSING_ARGUMENT)
        if (text in setOf("ارفع الصوت", "raise volume", "volume up")) return Result.Ready(Action.Volume(1))
        if (text in setOf("اخفض الصوت", "خفض الصوت", "lower volume", "volume down")) return Result.Ready(Action.Volume(-1))

        matches(text, listOf("ابدأ رحلة إلى", "ابدا رحلة ل", "ابدأ رحلة الى", "خذني إلى", "navigate to"))?.let { dest ->
            if (dest.isBlank()) return reject(Reason.MISSING_ARGUMENT)
            if (fixed(ctx, DriveProfile.Role.MAPS) == null) return reject(Reason.NOT_AVAILABLE)
            return Result.Ready(Action.Navigate(dest))
        }
        matches(text, listOf("اتصل ب", "اتصل", "call"))?.let { name ->
            if (name.isBlank()) return reject(Reason.MISSING_ARGUMENT)
            if (fixed(ctx, DriveProfile.Role.PHONE) == null) return reject(Reason.NOT_AVAILABLE)
            return Result.Ready(Action.Call(name), confirmationRequired = true)
        }

        // A complete message requires both a recipient and body, separated explicitly.
        val message = Regex("^(?:ارسل واتساب ل|ارسل رسالة واتساب ل|whatsapp) (.+?) (?:نص الرسالة|message) (.+)$").matchEntire(text)
        if (message != null) {
            val refs = available(ctx).mapNotNull { it.ref }.filter { it.pkg == WHATSAPP || it.pkg == WHATSAPP_BUSINESS }
            if (refs.isEmpty()) return reject(Reason.NOT_SELECTED)
            if (refs.size != 1) return reject(Reason.AMBIGUOUS)
            return Result.Ready(Action.Message(refs.single(), message.groupValues[1], message.groupValues[2]), true)
        }
        matches(text, listOf("ابحث عن اغنية", "ابحث عن موسيقى", "search for song"))?.let { query ->
            if (query.isBlank()) return reject(Reason.MISSING_ARGUMENT)
            val choices = ctx.apps.filter { app ->
                app.musicSearchSupported && available(ctx).any { it.ref == app.ref } &&
                    (ctx.musicPackage == null || ctx.musicPackage == app.ref.pkg)
            }.distinctBy { it.ref }
            if (choices.isEmpty()) return reject(Reason.NOT_AVAILABLE)
            if (choices.size != 1) return reject(Reason.AMBIGUOUS)
            return Result.Ready(Action.SearchMusic(choices.single().ref, query))
        }
        matches(text, listOf("افتح", "open"))?.let { name ->
            if (name.isBlank()) return reject(Reason.MISSING_ARGUMENT)
            val role = when (name) {
                "الخرائط", "خرائط جوجل", "google maps", "maps" -> DriveProfile.Role.MAPS
                "الهاتف", "phone" -> DriveProfile.Role.PHONE
                "التطبيق الثالث", "app 3" -> DriveProfile.Role.CUSTOM_1
                "التطبيق الرابع", "app 4" -> DriveProfile.Role.CUSTOM_2
                "التطبيق الخامس", "app 5" -> DriveProfile.Role.CUSTOM_3
                else -> null
            }
            if (role != null) return fixed(ctx, role)?.let { Result.Ready(Action.Open(it)) }
                ?: reject(Reason.NOT_AVAILABLE)
            val candidates = ctx.apps.filter { normalize(it.label) == name && available(ctx).any { slot -> slot.ref == it.ref } }
                .distinctBy { it.ref }
            if (candidates.size != 1) return reject(if (candidates.isEmpty()) Reason.NOT_SELECTED else Reason.AMBIGUOUS)
            return Result.Ready(Action.Open(candidates.single().ref))
        }
        return reject(Reason.UNRECOGNIZED)
    }
}
