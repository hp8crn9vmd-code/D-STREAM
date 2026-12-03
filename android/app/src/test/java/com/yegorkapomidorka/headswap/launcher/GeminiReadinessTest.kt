package com.yegorkapomidorka.headswap.launcher

import org.junit.Assert.*
import org.junit.Test

class GeminiReadinessTest {
    @Test fun googleServiceIsObservedButGeminiIsNotProven() {
        for (pkg in listOf("com.google.android.apps.bard","com.google.android.googlequicksearchbox")) {
            val evidence = GeminiReadiness.evaluate(listOf(pkg),true)
            assertEquals(GeminiReadiness.Status.GOOGLE_SERVICE_ACTIVE,evidence.status)
            assertFalse(evidence.automaticHandoffVerified)
        }
    }
    @Test fun otherAndMissingServicesAreDistinct() {
        assertEquals(GeminiReadiness.Status.OTHER_SERVICE_ACTIVE,
            GeminiReadiness.evaluate(listOf("other.assistant"),true).status)
        assertEquals(GeminiReadiness.Status.NOT_OBSERVED,
            GeminiReadiness.evaluate(emptyList(),true).status)
    }
    @Test fun failedOrConflictingEvidenceIsNotReady() {
        assertEquals(GeminiReadiness.Status.CHECK_FAILED,GeminiReadiness.evaluate(null,false).status)
        assertEquals(GeminiReadiness.Status.CHECK_FAILED,
            GeminiReadiness.evaluate(listOf("other.assistant","com.google.android.apps.bard"),true).status)
        assertFalse(GeminiReadiness.evaluate(emptyList(),false).automaticHandoffVerified)
    }
}
