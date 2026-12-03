package com.yegorkapomidorka.headswap.launcher

import org.junit.Assert.*
import org.junit.Test

class WakeModelAcceptanceTest {
    // Synthetic fixtures exercise acceptance logic; they are NOT model test results.
    private val sample = WakeModelAcceptance.Evidence("a".repeat(64),true,true,"synthetic fixture",10,
        VoiceWakeGate.Name.entries.flatMap { n -> listOf("ar","en").map { WakeModelAcceptance.Phrase(n,it,100,95) } },
        20.0,2,500.0,5.0,50.0)

    @Test fun completeBoundaryFixturePasses() {
        assertTrue(WakeModelAcceptance.assess(sample).isEmpty())
    }

    @Test fun missingArabicOrWeakRecognitionFails() {
        assertTrue(WakeModelAcceptance.Failure.PHRASES in WakeModelAcceptance.assess(
            sample.copy(phrases=sample.phrases.filter { it.language=="en" })))
        assertTrue(WakeModelAcceptance.Failure.PHRASES in WakeModelAcceptance.assess(
            sample.copy(phrases=sample.phrases.map { it.copy(correct=94) })))
    }

    @Test fun unreviewedIdentityAndOfflineClaimsFail() {
        val failures = WakeModelAcceptance.assess(sample.copy(sha256="",licenseReviewed=false,offline=false))
        assertTrue(failures.containsAll(setOf(WakeModelAcceptance.Failure.IDENTITY,
            WakeModelAcceptance.Failure.LICENSE,WakeModelAcceptance.Failure.OFFLINE)))
    }

    @Test fun insufficientNegativeAudioAndInvalidMetricsFail() {
        val failures = WakeModelAcceptance.assess(sample.copy(negativeHours=0.0,falseTriggers=0,
            p95LatencyMs=Double.NaN,meanCpuPercent=6.0,peakMemoryMiB=51.0))
        assertTrue(failures.containsAll(setOf(WakeModelAcceptance.Failure.FALSE_TRIGGERS,
            WakeModelAcceptance.Failure.LATENCY,WakeModelAcceptance.Failure.CPU,WakeModelAcceptance.Failure.MEMORY)))
        assertTrue(WakeModelAcceptance.Failure.FALSE_TRIGGERS in WakeModelAcceptance.assess(sample.copy(falseTriggers=3)))
    }
}
