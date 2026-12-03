package com.yegorkapomidorka.headswap.launcher

/** Explicit, bounded navigation only; never arbitrary coordinates or arbitrary key codes. */
object VoiceUi {
    enum class Operation { HOME, SETTINGS, CALLS, BACK, UP, DOWN, LEFT, RIGHT }
    data class Window(val ref: AppRef, val parent: Int, val child: Int, val lease: Int, val navigator: Boolean) {
        fun valid() = parent > 0 && child > 0 && child != parent && lease > 0
    }
    data class State(val window: Window? = null, val embedded: Boolean = false, val parked: Boolean = false, val screen: String = "")

    fun allowed(operation: Operation, state: State): Boolean = when (operation) {
        Operation.HOME -> true
        Operation.SETTINGS, Operation.CALLS -> state.parked
        Operation.BACK -> !state.embedded || state.window?.valid() == true
        else -> state.parked && state.embedded && state.window?.valid() == true
    }
}
