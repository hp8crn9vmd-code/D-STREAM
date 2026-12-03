package com.yegorkapomidorka.headswap.launcher

/** Serial lifecycle owner; absent/failed factories are not retried every refresh. */
internal class CarVoiceLifecycle(private val create: (Int) -> Session?) {
    interface Session {
        fun start()
        fun refresh()
        fun close()
    }
    data class State(val display: Int, val resumed: Boolean, val ownsDisplay: Boolean,
                     val optedIn: Boolean, val permitted: Boolean, val micClear: Boolean) {
        val eligible get() = display > 0 && resumed && ownsDisplay && optedIn && permitted && micClear
    }

    private var active: Session? = null
    private var display = -1
    private var attempted = false
    private var destroyed = false
    private var cleanupFailed = false
    val running get() = active != null

    fun update(state: State) {
        if (destroyed || cleanupFailed) return
        if (!state.eligible || state.display != display) {
            stop()
            attempted = false
            display = if (state.eligible) state.display else -1
        }
        if (!state.eligible || cleanupFailed) return
        if (!attempted) {
            attempted = true
            val session = runCatching { create(display) }.getOrNull() ?: return
            active = session
            if (runCatching { session.start() }.isFailure) stop()
        } else {
            val session = active ?: return
            if (runCatching { session.refresh() }.isFailure) stop()
        }
    }

    private fun stop() {
        val session = active
        active = null
        session?.let { if (runCatching { it.close() }.isFailure) cleanupFailed = true }
    }

    fun close() {
        destroyed = true
        stop()
        display = -1
    }
}
