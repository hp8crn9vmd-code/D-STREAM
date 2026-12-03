package com.yegorkapomidorka.headswap.launcher

/**
 * Single-threaded, transport-independent voice lifecycle. The adapter must deliver events
 * serially using a monotonic clock and implement microphone/recognition/execution effects.
 * No audio capture, Gemini API or application launch is performed by this class.
 */
class OneShotVoice {
    companion object {
        const val CAPTURE_TIMEOUT_MS = 8_000L
        const val EXECUTION_TIMEOUT_MS = 20_000L
        private val WAKE_NAMES = setOf("google", "جوجل", "غوغل", "gemini", "جيمني", "d-stream", "دي ستريم")
    }

    enum class Phase { OFF, WAITING_WAKE, CAPTURING, EXECUTING }
    sealed interface Effect {
        data object StartWakeDetector : Effect
        data object StopWakeDetector : Effect
        data class StartCapture(val id: Long) : Effect
        data class StopCapture(val id: Long) : Effect
        data class Execute(val id: Long, val command: String) : Effect
        data class CancelExecution(val id: Long) : Effect
    }

    var phase = Phase.OFF
        private set
    var sessionId = 0L
        private set
    private var deadline = 0L
    private var lastTime = 0L

    private fun clock(now: Long): Long {
        lastTime = maxOf(lastTime, now)
        return lastTime
    }

    /** All three gates must remain true, including permission after revocation. */
    fun configure(connected: Boolean, optedIn: Boolean, permitted: Boolean): List<Effect> {
        if (connected && optedIn && permitted) {
            if (phase != Phase.OFF) return emptyList()
            phase = Phase.WAITING_WAKE
            return listOf(Effect.StartWakeDetector)
        }
        val effects = when (phase) {
            Phase.OFF -> emptyList()
            Phase.WAITING_WAKE -> listOf(Effect.StopWakeDetector)
            Phase.CAPTURING -> listOf(Effect.StopCapture(sessionId))
            Phase.EXECUTING -> listOf(Effect.CancelExecution(sessionId))
        }
        phase = Phase.OFF
        deadline = 0L
        return effects
    }

    /** Only a trusted detector event may start capture; arbitrary speech is not a wake event. */
    fun wake(name: String, now: Long): List<Effect> {
        val time = clock(now)
        if (phase != Phase.WAITING_WAKE || name.trim().lowercase(java.util.Locale.ROOT) !in WAKE_NAMES) return emptyList()
        sessionId++
        phase = Phase.CAPTURING
        deadline = time + CAPTURE_TIMEOUT_MS
        return listOf(Effect.StopWakeDetector, Effect.StartCapture(sessionId))
    }

    /** A trusted adapter may deliver a verified wake plus one complete command in a single utterance.
     * The wake name and command must be separately identified by that adapter.
     */
    fun wakeWithCommand(name: String, text: String, now: Long): List<Effect> {
        if (text.isBlank()) return wake(name, now)
        val time = clock(now)
        if (phase != Phase.WAITING_WAKE || name.trim().lowercase(java.util.Locale.ROOT) !in WAKE_NAMES) return emptyList()
        sessionId++
        phase = Phase.EXECUTING
        deadline = time + EXECUTION_TIMEOUT_MS
        return listOf(Effect.StopWakeDetector, Effect.Execute(sessionId, text.trim()))
    }

    /** Consume one final recognition result. Late/duplicate results cannot start another action. */
    fun command(id: Long, text: String, now: Long): List<Effect> {
        val time = clock(now)
        if (phase != Phase.CAPTURING || id != sessionId) return emptyList()
        if (time >= deadline || text.isBlank()) return close()
        phase = Phase.EXECUTING
        deadline = time + EXECUTION_TIMEOUT_MS
        return listOf(Effect.StopCapture(id), Effect.Execute(id, text.trim()))
    }

    /** An adapter reports completion or failure of the one action, not an ongoing conversation. */
    fun completed(id: Long): List<Effect> {
        if (phase != Phase.EXECUTING || id != sessionId) return emptyList()
        phase = Phase.WAITING_WAKE
        deadline = 0L
        return listOf(Effect.StartWakeDetector)
    }

    fun cancel(id: Long): List<Effect> =
        if (id == sessionId && (phase == Phase.CAPTURING || phase == Phase.EXECUTING)) close() else emptyList()

    fun tick(now: Long): List<Effect> {
        val time = clock(now)
        return if ((phase == Phase.CAPTURING || phase == Phase.EXECUTING) && time >= deadline) close() else emptyList()
    }

    private fun close(): List<Effect> {
        val stop = when (phase) {
            Phase.CAPTURING -> Effect.StopCapture(sessionId)
            Phase.EXECUTING -> Effect.CancelExecution(sessionId)
            else -> return emptyList()
        }
        phase = Phase.WAITING_WAKE
        deadline = 0L
        return listOf(stop, Effect.StartWakeDetector)
    }
}
