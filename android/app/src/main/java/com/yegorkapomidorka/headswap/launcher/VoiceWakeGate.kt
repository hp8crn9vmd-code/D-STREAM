package com.yegorkapomidorka.headswap.launcher

import java.util.Locale

/** Boundary for a real local acoustic detector, not a speech-to-text wake-word substitute. */
internal class VoiceWakeGate {
    enum class Name(val canonical: String) { GOOGLE("google"), GEMINI("gemini"), D_STREAM("d-stream") }
    data class Model(val names: Set<Name>, val local: Boolean, val validated: Boolean)
    data class Hit(val name: Name, val score: Float, val observedAtMs: Long)
    private var generation: Long? = null
    private var model: Model? = null
    private var armedAt = 0L

    fun arm(token: Long, model: Model, now: Long): Boolean {
        disarm()
        if (token <= 0 || !model.local || !model.validated || model.names.isEmpty()) return false
        generation = token
        this.model = model.copy(names = model.names.toSet())
        armedAt = now
        return true
    }

    fun disarm() {
        generation = null
        model = null
    }

    /** Score threshold is a preliminary contract; a real model needs acoustic calibration. */
    fun accept(token: Long, hit: Hit, now: Long): String? {
        if (generation != token || hit.name !in (model?.names ?: emptySet()) ||
            !hit.score.isFinite() || hit.score !in 0.90f..1f ||
            hit.observedAtMs < armedAt || hit.observedAtMs > now ||
            now - hit.observedAtMs > 1000L) return null
        disarm()
        return hit.name.canonical.lowercase(Locale.ROOT)
    }
}
