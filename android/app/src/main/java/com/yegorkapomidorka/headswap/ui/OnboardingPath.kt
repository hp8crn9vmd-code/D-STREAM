package com.yegorkapomidorka.headswap.ui

import com.yegorkapomidorka.headswap.aa.BridgeMode

/** Independent display onboarding. The legacy mode parameter is accepted for migration only. */
object OnboardingPath {
    val LAUNCHER = listOf(
        StepId.DEVMODE, StepId.NOTIF, StepId.ACTIVATE, StepId.BACKGROUND,
        StepId.MIC, StepId.BLUETOOTH, StepId.LOCATION, StepId.FIRST, StepId.CAR,
    )

    /** The compatibility flag controls the mode confirmation step, never the retired AA route. */
    fun full(mode: BridgeMode, desktopSupported: Boolean): List<StepId> =
        (if (desktopSupported) listOf(StepId.MODE) else emptyList()) + LAUNCHER

    fun modeFor(stored: BridgeMode, startAt: StepId?): BridgeMode = BridgeMode.DESKTOP

    fun queue(mode: BridgeMode, desktopSupported: Boolean, showAll: Boolean, isDone: (StepId) -> Boolean, keep: StepId? = null): List<StepId> =
        full(mode, desktopSupported).filter { showAll || it == keep || !isDone(it) }

    fun progress(ids: List<StepId>, id: StepId): Pair<Int, Int> =
        (ids.indexOf(id) + 1).coerceAtLeast(1) to ids.size
}
