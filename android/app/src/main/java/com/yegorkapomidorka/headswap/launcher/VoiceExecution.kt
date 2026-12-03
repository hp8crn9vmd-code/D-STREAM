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
    enum class Outcome { SUBMITTED, DRAFT_SUBMITTED, UNSUPPORTED, REJECTED, CANCELLED, FAILED }

    enum class Lookup { INITIAL, RECHECK }

    interface Port {
        fun gates(): Gates
        fun context(): VoiceCommandPolicy.Context
        fun now(): Long
        fun lifecycle(effect: OneShotVoice.Effect)
        fun wakeDetector(generation: Long, enabled: Boolean)
        fun confirm(id: Long, action: VoiceCommandPolicy.Action)
        fun requestContact(id: Long, name: String, lookup: Lookup): Boolean = false
        fun confirmCall(id: Long, contact: VoiceContact.Target): Boolean = false
        fun confirmMessage(id: Long, contact: VoiceContact.Target, app: AppRef, body: String): Boolean = false
        fun dispatchMessage(contact: VoiceContact.Target, app: AppRef, body: String): Outcome = Outcome.UNSUPPORTED
        fun dispatchCall(contact: VoiceContact.Target, dialer: AppRef): Outcome = Outcome.UNSUPPORTED
        fun dispatch(action: VoiceCommandPolicy.Action): Outcome
        fun outcome(id: Long, result: Outcome)
    }

    private val voice = OneShotVoice()
    private data class Pending(val id: Long, val raw: String, val action: VoiceCommandPolicy.Action, val target: AppRef?)
    private var generation = 0L
    private var activeWake: Long? = null
    private var pending: Pending? = null
    private var lookup: Lookup? = null
    private var confirmedContact: VoiceContact.Target? = null
    val phase get() = voice.phase

    fun refresh() {
        val gates = port.gates()
        consume(voice.configure(gates.connected, gates.optedIn, gates.permitted))
        if (gates.allowed) consume(voice.tick(port.now()))
    }

    fun wake(generation: Long, name: String) {
        refresh()
        if (activeWake != generation) return
        consume(voice.wake(name, port.now()))
    }

    fun wakeWithCommand(generation: Long, name: String, text: String) {
        refresh()
        if (activeWake != generation) return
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
        if (lookup != null) return
        pending = null
        if (!approved) {
            finish(id, Outcome.CANCELLED)
            return
        }
        if (requiresContact(item.action)) {
            if (confirmedContact == null) { finish(id, Outcome.REJECTED); return }
            pending = item
            requestContact(item, Lookup.RECHECK)
        } else dispatch(item)
    }

    private fun requiresContact(action: VoiceCommandPolicy.Action) =
        action is VoiceCommandPolicy.Action.Call || action is VoiceCommandPolicy.Action.Message

    private fun requestContact(item: Pending, stage: Lookup) {
        val name = when (val action = item.action) {
            is VoiceCommandPolicy.Action.Call -> action.contact
            is VoiceCommandPolicy.Action.Message -> action.contact
            else -> return
        }
        lookup = stage
        if (!runCatching { port.requestContact(item.id, name, stage) }.getOrDefault(false))
            finish(item.id, Outcome.UNSUPPORTED)
    }

    /** Worker result must return on the serial owner with the matching session and stage. */
    fun contactResolved(id: Long, stage: Lookup, result: VoiceContact.Result) {
        refresh()
        val item = pending?.takeIf { it.id == id } ?: return
        if (lookup != stage || voice.phase != OneShotVoice.Phase.EXECUTING) return
        lookup = null
        val found = (result as? VoiceContact.Result.Found)?.target
        if (found == null || found.contactId <= 0 || found.name.isBlank() ||
            VoiceContact.numberKey(found.number) != found.number) {
            finish(id, Outcome.REJECTED); return
        }
        if (stage == Lookup.INITIAL) {
            confirmedContact = found
            if (!runCatching {
                when (val action = item.action) {
                    is VoiceCommandPolicy.Action.Call -> port.confirmCall(id, found)
                    is VoiceCommandPolicy.Action.Message -> port.confirmMessage(id, found, action.ref, action.body)
                    else -> false
                }
            }.getOrDefault(false))
                finish(id, Outcome.UNSUPPORTED)
        } else {
            if (confirmedContact != found) { finish(id, Outcome.REJECTED); return }
            pending = null
            dispatch(item)
        }
    }

    private fun consume(effects: List<OneShotVoice.Effect>) {
        for (effect in effects) {
            when (effect) {
                OneShotVoice.Effect.StartWakeDetector -> {
                    val token = ++generation
                    activeWake = token
                    port.wakeDetector(token, true)
                }
                OneShotVoice.Effect.StopWakeDetector -> {
                    activeWake?.let { token ->
                        activeWake = null
                        port.wakeDetector(token, false)
                    }
                }
                is OneShotVoice.Effect.Execute -> prepare(effect)
                is OneShotVoice.Effect.CancelExecution -> {
                    if (voice.sessionId == effect.id) { pending = null; lookup = null; confirmedContact = null }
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
        val context = runCatching { port.context() }.getOrNull()
        val ready = context?.let { VoiceCommandPolicy.interpret(effect.command, it) } as? VoiceCommandPolicy.Result.Ready
        if (ready == null) {
            finish(effect.id, Outcome.REJECTED)
            return
        }
        val item = Pending(effect.id, effect.command, ready.action, target(ready.action, context))
        if (ready.confirmationRequired) {
            pending = item
            if (requiresContact(item.action)) {
                requestContact(item, Lookup.INITIAL)
                return
            }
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
        val context = runCatching { port.context() }.getOrNull()
        val current = context?.let { VoiceCommandPolicy.interpret(item.raw, it) } as? VoiceCommandPolicy.Result.Ready
        if (current == null || current.action != item.action || target(current.action, context) != item.target) {
            finish(item.id, Outcome.REJECTED)
            return
        }
        refresh()
        if (voice.phase != OneShotVoice.Phase.EXECUTING || voice.sessionId != item.id) return
        val outcome = runCatching {
            when (val action = item.action) {
                is VoiceCommandPolicy.Action.Call -> {
                    val contact = confirmedContact
                    val dialer = item.target
                    if (contact == null || dialer == null) Outcome.REJECTED else port.dispatchCall(contact, dialer)
                }
                is VoiceCommandPolicy.Action.Message -> {
                    val contact = confirmedContact
                    if (contact == null) Outcome.REJECTED else port.dispatchMessage(contact, action.ref, action.body)
                }
                else -> port.dispatch(action)
            }
        }.getOrDefault(Outcome.FAILED)
        finish(item.id, outcome)
    }

    private fun target(action: VoiceCommandPolicy.Action, context: VoiceCommandPolicy.Context?): AppRef? {
        val role = when (action) {
            is VoiceCommandPolicy.Action.Navigate -> DriveProfile.Role.MAPS
            is VoiceCommandPolicy.Action.Call -> DriveProfile.Role.PHONE
            is VoiceCommandPolicy.Action.Open -> return action.ref
            is VoiceCommandPolicy.Action.Message -> return action.ref
            is VoiceCommandPolicy.Action.SearchMusic -> return action.ref
            is VoiceCommandPolicy.Action.Media -> return action.ref
            is VoiceCommandPolicy.Action.AppSearch -> return action.window.ref
            is VoiceCommandPolicy.Action.Ui -> return action.state.window?.ref
            is VoiceCommandPolicy.Action.Volume -> return null
        }
        return context?.slots?.firstOrNull { it.role == role }?.ref
    }

    private fun finish(id: Long, outcome: Outcome) {
        pending = null
        lookup = null
        confirmedContact = null
        // Complete before publishing an outcome. No command can be reused.
        val next = voice.completed(id)
        if (next.isEmpty()) return
        port.outcome(id, outcome)
        if (port.gates().allowed) consume(next) else refresh()
    }
}
