package com.yegorkapomidorka.headswap.ui

import com.yegorkapomidorka.headswap.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ReadinessStepsTest {
    private val ids get() = Readiness.STEPS.map { it.id }

    @Test
    fun retiredStepsAreNotRegistered() {
        val keys = StepId.values().map { it.key }
        for (key in listOf("aa_dev", "aa_unknown", "autostart")) {
            assertEquals(false, key in keys)
        }
    }

    @Test
    fun everyStepListedOnceAndKeysUnique() {
        val all = ids + Readiness.EXTRA_STEPS.map { it.id }
        assertEquals(StepId.values().toSet(), all.toSet())
        assertEquals(all.size, all.toSet().size)
        assertEquals(StepId.values().size, StepId.values().map { it.key }.toSet().size)
    }

    @Test
    fun independentReadinessIncludesActivationAndCommonSteps() {
        assertNotNull(Readiness.info(StepId.ACTIVATE))
        assertEquals(listOf(StepId.NOTIF, StepId.BACKGROUND, StepId.MIC,
            StepId.BLUETOOTH, StepId.LOCATION, StepId.FIRST, StepId.CAR), ids)
    }

    @Test
    fun independentReadinessDoesNotRequireLegacyServer() {
        assertEquals(OnboardingPath.LAUNCHER.toSet(), (ids + Readiness.EXTRA_STEPS.map { it.id }).filter { it != StepId.MODE }.toSet())
    }

    @Test
    fun onlyCarStepHasBodyInsteadOfList() {
        for (s in Readiness.STEPS) {
            if (s.id == StepId.CAR) {
                assertNull(s.list)
                assertEquals(R.string.step_car_body, s.body)
            } else {
                assertNotNull(s.id.key, s.list)
                assertNull(s.id.key, s.body)
            }
        }
    }

    @Test
    fun extraOnlyOnBackgroundStep() {
        assertEquals(listOf(StepId.BACKGROUND), Readiness.STEPS.filter { it.extra != null }.map { it.id })
        assertNull(Readiness.info(StepId.BACKGROUND).hint)
    }

    @Test
    fun carIsLastAndSkippable() {
        assertEquals(StepId.CAR, ids.last())
        assertEquals(StepId.FIRST, ids[ids.size - 2])
        assertEquals(R.string.onb_skip, Readiness.info(StepId.CAR).skip)
    }
}
