package com.yegorkapomidorka.headswap.launcher

/**
 * Serial coordinator, owned by the future voice runtime. No public entry point accepts
 * an already-authorized action: it must come from this instance's own one-shot lifecycle.
 * The port is synchronous/non-reentrant and must not retain or queue dispatch work.
 */
class VoiceExecution(private val port: Port) {
    data class Gates(val connected: Boolean, val optedIn: Boolean, val permitted: Boolean) {
        val allowed get() = connected && optedIn && permitted
    }
    enum class Outcome { SUBMITTED, UNSUPPORTED, REJECTED, CANCELLED, FAILED }

    interface Port {
        fun gates(): Gates
        fun context(): VoiceCommandPolicy.Context
        fun now(): Long
        fun lifecycle(effect: OneShotVoice.Effect)
        fun confirm(id: Long, action: VoiceCommandPolicy.Action)
        fun dispatch(action: VoiceCommandPolicy.Action): Outcome
        fun outcome(id: Long, result: Outcome)
    }

    private val voice = OneShotVoice()
    private data class Pending(val id: Long, val raw: String, val action: VoiceCommandPolicy.Action)
    private var pending: Pending? = null
    val phase get() = voice.phase

    fun refresh() {
        val gates = port.gates()
        consume(voice.configure(gates.connected, gates.optedIn, gates.permitted))
        if (gates.allowed) consume(voice.tick(port.now()))
    }

    fun wake(name: String) {
        refresh()
        consume(voice.wake(name, port.now()))
    }

    fun wakeWithCommand(name: String, text: String) {
        refresh()
        consume(voice.wakeWithCommand(name, text, port.now()))
    }

    fun command(id: Long, text: String) {
        refresh()
        consume(voice.command(id, text, port.now()))
    }

    fun cancel(id: Long) {
        refresh()
        consume(voice.cancel(id))
    }

    /** Confirmation is part of the same action, not a new command or a second execution. */
    fun confirmation(id: Long, approved: Boolean) {
        refresh()
        val item = pending?.takeIf { it.id == id } ?: return
        pending = null
        if (!approved) {
            finish(id, Outcome.CANCELLED)
            return
        }
        dispatch(item)
    }

    private fun consume(effects: List<OneShotVoice.Effect>) {
        for (effect in effects) {
            when (effect) {
                is OneShotVoice.Effect.Execute -> prepare(effect)
                is OneShotVoice.Effect.CancelExecution -> {
                    if (pending?.id == effect.id) pending = null
                    port.lifecycle(effect)
                    port.outcome(effect.id, Outcome.CANCELLED)
                }
                else -> port.lifecycle(effect)
            }
        }
    }

    private fun prepare(effect: OneShotVoice.Effect.Execute) {
        if (!port.gates().allowed) {
            refresh()
            return
        }
        val ready = runCatching { VoiceCommandPolicy.interpret(effect.command, port.context()) }.getOrNull()
            as? VoiceCommandPolicy.Result.Ready
        if (ready == null) {
            finish(effect.id, Outcome.REJECTED)
            return
        }
        val item = Pending(effect.id, effect.command, ready.action)
        if (ready.confirmationRequired) {
            pending = item
            if (runCatching { port.confirm(item.id, item.action) }.isFailure) {
                pending = null
                finish(item.id, Outcome.FAILED)
            }
        } else dispatch(item)
    }

    private fun dispatch(item: Pending) {
        refresh()
        if (voice.phase != OneShotVoice.Phase.EXECUTING || voice.sessionId != item.id) return
        // Reinterpret against the latest profile, installed apps and capabilities.
        val current = runCatching { VoiceCommandPolicy.interpret(item.raw, port.context()) }.getOrNull()
            as? VoiceCommandPolicy.Result.Ready
        if (current?.action != item.action) {
            finish(item.id, Outcome.REJECTED)
            return
        }
        if (!port.gates().allowed) {
            refresh()
            return
        }
        val outcome = runCatching { port.dispatch(item.action) }.getOrDefault(Outcome.FAILED)
        finish(item.id, outcome)
    }

    private fun finish(id: Long, outcome: Outcome) {
        pending = null
        // Complete before publishing an outcome. No command can be reused.
        val next = voice.completed(id)
        if (next.isEmpty()) return
        port.outcome(id, outcome)
        if (port.gates().allowed) consume(next) else refresh()
    }
}
