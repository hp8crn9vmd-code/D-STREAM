package com.yegorkapomidorka.headswap.launcher

/** Preliminary engineering acceptance targets, not measured performance or a signed attestation. */
internal object WakeModelAcceptance {
    data class Phrase(val name: VoiceWakeGate.Name, val language: String, val attempts: Int, val correct: Int)
    data class Evidence(val sha256: String, val licenseReviewed: Boolean, val offline: Boolean,
                        val device: String, val independentSpeakers: Int, val phrases: List<Phrase>,
                        val negativeHours: Double, val falseTriggers: Int,
                        val p95LatencyMs: Double, val meanCpuPercent: Double, val peakMemoryMiB: Double)
    enum class Failure { IDENTITY, LICENSE, OFFLINE, DEVICE, SPEAKERS, PHRASES, FALSE_TRIGGERS, LATENCY, CPU, MEMORY }

    fun assess(e: Evidence): Set<Failure> = buildSet {
        if (!e.sha256.matches(Regex("[0-9a-f]{64}")) || e.sha256.all { it == '0' }) add(Failure.IDENTITY)
        if (!e.licenseReviewed) add(Failure.LICENSE)
        if (!e.offline) add(Failure.OFFLINE)
        if (e.device.isBlank()) add(Failure.DEVICE)
        if (e.independentSpeakers < 10) add(Failure.SPEAKERS)
        val expected = VoiceWakeGate.Name.entries.flatMap { name -> listOf("ar","en").map { name to it } }.toSet()
        val groups = e.phrases.groupBy { it.name to it.language }
        if (groups.keys != expected || groups.values.any { it.size != 1 } ||
            e.phrases.any { it.attempts < 100 || it.correct !in 0..it.attempts ||
                it.correct.toDouble() / it.attempts < 0.95 }) add(Failure.PHRASES)
        if (!e.negativeHours.isFinite() || e.negativeHours < 20.0 || e.falseTriggers < 0 ||
            e.falseTriggers / e.negativeHours > 0.1) add(Failure.FALSE_TRIGGERS)
        if (!e.p95LatencyMs.isFinite() || e.p95LatencyMs !in 0.0..500.0) add(Failure.LATENCY)
        if (!e.meanCpuPercent.isFinite() || e.meanCpuPercent !in 0.0..5.0) add(Failure.CPU)
        if (!e.peakMemoryMiB.isFinite() || e.peakMemoryMiB !in 0.0..50.0) add(Failure.MEMORY)
    }
}
