package com.yegorkapomidorka.headswap.launcher

/** Initial confidence policy; its thresholds require calibration on the real device. */
internal object VoiceRecognition {
    const val MIN_CONFIDENCE = 0.65f
    const val MIN_MARGIN = 0.15f

    fun command(alternatives: List<String>, confidence: List<Float>?): String? {
        val raw = alternatives.firstOrNull() ?: return null
        if (raw.length > 500 || raw.any { it.isISOControl() }) return null
        val first = raw.trim()
        if (first.isBlank() || first.length > 500 || first.any { it.isISOControl() }) return null
        // Android recognizers need not report confidence. Never treat unknown as certainty.
        val top = confidence?.firstOrNull()?.takeIf { it.isFinite() && it in 0f..1f }
        if (top != null && top < MIN_CONFIDENCE) return null
        for (index in 1 until alternatives.size) {
            if (alternatives[index].trim() == first) continue
            val score = confidence?.getOrNull(index)?.takeIf { it.isFinite() && it in 0f..1f }
            if (top == null || score == null || top - score < MIN_MARGIN) return null
        }
        return first
    }
}
