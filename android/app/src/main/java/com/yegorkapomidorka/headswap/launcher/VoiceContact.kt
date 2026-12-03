package com.yegorkapomidorka.headswap.launcher

import java.text.Normalizer
import java.util.Locale

/** Resolve an exact spoken name without guessing a contact or choosing its first number. */
object VoiceContact {
    data class Row(val contactId: Long, val name: String, val number: String)
    data class Target(val contactId: Long, val name: String, val number: String)
    enum class Failure { MISSING, AMBIGUOUS, INVALID, INCOMPLETE }
    sealed interface Result {
        data class Found(val target: Target) : Result
        data class Rejected(val reason: Failure) : Result
    }

    private fun nameKey(name: String): String =
        Normalizer.normalize(name, Normalizer.Form.NFC).trim().lowercase(Locale.ROOT)
            .replace(Regex("[\\u064B-\\u065F\\u0670\\u0640]"), "")
            .replace(Regex("\\s+"), " ")

    /** Only ordinary phone numbers, never USSD, extensions, URI parameters or pause/wait codes. */
    fun numberKey(number: String): String? {
        if (number.length > 80 || number.any { it.isISOControl() }) return null
        val compact = buildString {
            for (char in number.trim()) {
                when {
                    char in '0'..'9' -> append(char)
                    char in '\u0660'..'\u0669' -> append('0' + (char - '\u0660'))
                    char in '\u06F0'..'\u06F9' -> append('0' + (char - '\u06F0'))
                    char == '+' && isEmpty() -> append(char)
                    char == ' ' || char == '-' || char == '(' || char == ')' -> Unit
                    else -> return null
                }
            }
        }
        val digits = compact.removePrefix("+")
        return compact.takeIf { digits.length in 7..15 && digits.all { it in '0'..'9' } }
    }

    fun resolve(spoken: String, rows: List<Row>, complete: Boolean): Result {
        if (!complete) return Result.Rejected(Failure.INCOMPLETE)
        if (spoken.length > 200 || spoken.any { it.isISOControl() }) return Result.Rejected(Failure.INVALID)
        val key = nameKey(spoken)
        if (key.isBlank()) return Result.Rejected(Failure.INVALID)
        val matches = rows.filter { nameKey(it.name) == key }
        if (matches.isEmpty()) return Result.Rejected(Failure.MISSING)
        if (matches.map { it.contactId }.distinct().size != 1) return Result.Rejected(Failure.AMBIGUOUS)
        val first = matches.first()
        if (first.contactId <= 0) return Result.Rejected(Failure.INVALID)
        val numbers = matches.map { numberKey(it.number) }
        if (numbers.any { it == null }) return Result.Rejected(Failure.INVALID)
        val distinct = numbers.filterNotNull().distinct()
        if (distinct.size != 1) return Result.Rejected(Failure.AMBIGUOUS)
        return Result.Found(Target(first.contactId, first.name, distinct.single()))
    }
}
