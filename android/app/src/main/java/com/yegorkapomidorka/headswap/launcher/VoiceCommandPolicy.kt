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
        data class Media(val ref: AppRef, val operation: VoiceMedia.Operation) : Action
        data class Ui(val operation: VoiceUi.Operation, val state: VoiceUi.State) : Action
        data class AppSearch(val window: VoiceUi.Window, val query: String) : Action
    }

    data class App(val ref: AppRef, val label: String, val musicSearchSupported: Boolean = false,
                   val mediaOperations: Set<VoiceMedia.Operation> = emptySet())
    data class Context(val slots: List<DriveProfile.Slot>, val apps: List<App>,
                       val musicPackage: String? = null, val ui: VoiceUi.State = VoiceUi.State())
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
    // Match normalized words, but preserve original arguments (especially message content).
    private fun matches(raw: String, patterns: List<String>): String? {
        val words = Regex("\\S+").findAll(raw.trim()).toList()
        val source = raw.trim()
        for (pattern in patterns) {
            val prefix = normalize(pattern).split(' ')
            if (words.size < prefix.size) continue
            if (words.take(prefix.size).map { normalize(it.value) } != prefix) continue
            return source.substring(words[prefix.lastIndex].range.last + 1).trim()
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

        val uiOperation = when (text) {
            "الرئيسية", "ارجع للرئيسية", "home", "go home", "اغلق التطبيق" -> VoiceUi.Operation.HOME
            "افتح اعدادات دي ستريم", "اعدادات دي ستريم", "open d-stream settings" -> VoiceUi.Operation.SETTINGS
            "سجل المكالمات", "open call history" -> VoiceUi.Operation.CALLS
            "ارجع", "رجوع", "back", "go back" -> VoiceUi.Operation.BACK
            "تحرك للاعلى", "تمرير للاعلى", "up", "scroll up" -> VoiceUi.Operation.UP
            "تحرك للاسفل", "تمرير للاسفل", "down", "scroll down" -> VoiceUi.Operation.DOWN
            "تحرك لليسار", "left" -> VoiceUi.Operation.LEFT
            "تحرك لليمين", "right" -> VoiceUi.Operation.RIGHT
            else -> null
        }
        if (uiOperation != null) {
            val target = ctx.ui.window
            if (uiOperation != VoiceUi.Operation.HOME && target != null && available(ctx).none { it.ref == target.ref })
                return reject(Reason.NOT_SELECTED)
            if (!VoiceUi.allowed(uiOperation,ctx.ui)) return reject(Reason.NOT_AVAILABLE)
            return Result.Ready(Action.Ui(uiOperation,ctx.ui))
        }

        matches(raw, listOf("ابحث داخل التطبيق عن", "ابحث هنا عن", "search this app for", "search here for"))?.let { query ->
            if (!VoiceAppSearch.valid(query)) return reject(Reason.MISSING_ARGUMENT)
            if (!VoiceAppSearch.eligible(ctx.ui)) return reject(Reason.NOT_AVAILABLE)
            val window = ctx.ui.window ?: return reject(Reason.NOT_AVAILABLE)
            if (available(ctx).none { it.ref == window.ref }) return reject(Reason.NOT_SELECTED)
            return Result.Ready(Action.AppSearch(window,query))
        }

        matches(raw, listOf("ابدأ رحلة إلى", "ابدا رحلة ل", "ابدأ رحلة الى", "خذني إلى", "navigate to"))?.let { dest ->
            if (dest.isBlank()) return reject(Reason.MISSING_ARGUMENT)
            if (fixed(ctx, DriveProfile.Role.MAPS) == null) return reject(Reason.NOT_AVAILABLE)
            return Result.Ready(Action.Navigate(dest))
        }
        matches(raw, listOf("اتصل ب", "اتصل", "call"))?.let { name ->
            if (name.isBlank()) return reject(Reason.MISSING_ARGUMENT)
            if (fixed(ctx, DriveProfile.Role.PHONE) == null) return reject(Reason.NOT_AVAILABLE)
            return Result.Ready(Action.Call(name), confirmationRequired = true)
        }

        // Explicit body delimiter; preserve original body and recipient spelling.
        val messageArgs = matches(raw, listOf("ارسل واتساب ل", "ارسل رسالة واتساب ل", "whatsapp"))
        if (messageArgs != null) {
            val words = Regex("\\S+").findAll(messageArgs).toList()
            val delimiter = words.indices.firstOrNull { index ->
                normalize(words[index].value) == "message" ||
                    (normalize(words[index].value) == "نص" &&
                        words.getOrNull(index + 1)?.let { normalize(it.value) } == "الرسالة")
            } ?: return reject(Reason.MISSING_ARGUMENT)
            val last = delimiter + if (normalize(words[delimiter].value) == "نص") 1 else 0
            val recipient = messageArgs.substring(0, words[delimiter].range.first).trim()
            val body = messageArgs.substring(words[last].range.last + 1).trim()
            if (recipient.isBlank() || body.isBlank()) return reject(Reason.MISSING_ARGUMENT)
            val refs = available(ctx).mapNotNull { it.ref }.filter { it.pkg == WHATSAPP || it.pkg == WHATSAPP_BUSINESS }
            if (refs.isEmpty()) return reject(Reason.NOT_SELECTED)
            if (refs.size != 1) return reject(Reason.AMBIGUOUS)
            return Result.Ready(Action.Message(refs.single(), recipient, body), true)
        }
        val operation = when (text) {
            "شغل الموسيقى", "استأنف الموسيقى", "play music", "resume music" -> VoiceMedia.Operation.PLAY
            "اوقف الموسيقى", "اوقف الموسيقى مؤقتا", "pause music" -> VoiceMedia.Operation.PAUSE
            "الاغنية التالية", "next song", "next track" -> VoiceMedia.Operation.NEXT
            "الاغنية السابقة", "previous song", "previous track" -> VoiceMedia.Operation.PREVIOUS
            else -> null
        }
        if (operation != null) {
            val choices = ctx.apps.filter { app ->
                operation in app.mediaOperations && available(ctx).any { it.ref == app.ref } &&
                    (ctx.musicPackage == null || ctx.musicPackage == app.ref.pkg)
            }.distinctBy { it.ref }
            if (choices.isEmpty()) return reject(Reason.NOT_AVAILABLE)
            if (choices.size != 1) return reject(Reason.AMBIGUOUS)
            return Result.Ready(Action.Media(choices.single().ref, operation))
        }
        matches(raw, listOf("ابحث عن اغنية", "ابحث عن موسيقى", "search for song"))?.let { query ->
            if (query.isBlank()) return reject(Reason.MISSING_ARGUMENT)
            val choices = ctx.apps.filter { app ->
                (app.musicSearchSupported || VoiceMedia.Operation.SEARCH in app.mediaOperations) && available(ctx).any { it.ref == app.ref } &&
                    (ctx.musicPackage == null || ctx.musicPackage == app.ref.pkg)
            }.distinctBy { it.ref }
            if (choices.isEmpty()) return reject(Reason.NOT_AVAILABLE)
            if (choices.size != 1) return reject(Reason.AMBIGUOUS)
            return Result.Ready(Action.SearchMusic(choices.single().ref, query))
        }
        matches(raw, listOf("افتح", "open"))?.let { originalName ->
            val name = normalize(originalName)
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
