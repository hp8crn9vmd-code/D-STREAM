package com.yegorkapomidorka.headswap.launcher

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.telecom.TelecomManager
import java.util.concurrent.Executors

/**
 * Main-thread-owned integration. A real validated local keyword detector and confirmation host
 * must be supplied; neither is fabricated here. No exported receiver or arbitrary command input.
 */
internal class AndroidVoiceRuntime(
    context: Context,
    private val host: Host,
    private val detector: Detector,
) : CarVoiceLifecycle.Session {
    interface Detector {
        val model: VoiceWakeGate.Model
        // Hit timestamps must use elapsedRealtime; callback can originate on a worker.
        fun start(callback: (VoiceWakeGate.Hit) -> Unit): Boolean
        fun stop()
        fun healthy(): Boolean
    }
    interface Host {
        // Connection, display, opt-in and parked callbacks must also be safe on the child input worker.
        fun connected(): Boolean
        fun displayId(): Int
        fun optedIn(): Boolean
        // True while this runtime may own the mic, including its own capture; false on conflicting use.
        fun microphoneAvailable(): Boolean
        fun languageTag(): String
        fun parkedVerified(): Boolean
        fun confirmCall(contact: VoiceContact.Target, reply: (Boolean) -> Unit): Boolean
        fun confirmMessage(contact: VoiceContact.Target, app: AppRef, body: String, reply: (Boolean) -> Unit): Boolean
        fun dismissConfirmation()
        fun outcome(result: VoiceExecution.Outcome)
    }

    private val ctx = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val capture = AndroidVoiceCapture(ctx)
    private val contacts = AndroidVoiceContacts(ctx)
    private val media = AndroidVoiceMedia(ctx)
    private val dispatcher = CarVoiceDispatch(ctx, host::displayId, ::connected, host::parkedVerified, ::childInputAllowed)
    private val wakeGate = VoiceWakeGate()
    @Volatile private var running = false
    @Volatile private var closed = false
    @Volatile private var failed = false
    private var detecting = false
    private val tick = object : Runnable {
        override fun run() {
            if (!running || closed) return
            if (detecting && !runCatching { detector.healthy() }.getOrDefault(false)) detectorFailure()
            execution.refresh()
            if (running && !closed) main.postDelayed(this, 250)
        }
    }

    private fun connected() = host.connected() && host.displayId() > 0 &&
        com.yegorkapomidorka.headswap.desktop.DesktopAppCatalog.ownsDisplay(
            host.displayId(), com.yegorkapomidorka.headswap.dex.DexState.displayId) &&
        LauncherModel.foreign == null

    private fun childInputAllowed() = running && !closed && !failed && host.optedIn() &&
        ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun gates() = VoiceExecution.Gates(
        running && !closed && !failed && connected() &&
            (!detecting || runCatching { detector.healthy() }.getOrDefault(false)),
        host.optedIn(),
        host.microphoneAvailable() &&
            ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED &&
            capture.available() && detector.model.local && detector.model.validated && detector.model.names.isNotEmpty()
    )

    private fun policyContext(): VoiceCommandPolicy.Context {
        val pm = ctx.packageManager
        val dialer = ctx.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
        val entries = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .mapNotNull { result ->
                val info = result.activityInfo ?: return@mapNotNull null
                if (!info.applicationInfo.enabled || !info.exported) return@mapNotNull null
                AppRef(info.packageName, info.name) to result.loadLabel(pm).toString()
            }.distinctBy { it.first }
        val slots = DriveProfile.slots(LauncherPrefs(ctx).driveProfile, entries.map { it.first }, ctx.packageName, dialer, false)
        val selected = DriveProfile.visibleApps(slots).mapNotNull { it.ref }.toSet()
        val apps = entries.filter { it.first in selected }.map { (ref,label) ->
            VoiceCommandPolicy.App(ref,label,mediaOperations = media.capabilities(ref.pkg))
        }
        return VoiceCommandPolicy.Context(slots, apps, ui = dispatcher.uiState())
    }

    private val execution: VoiceExecution by lazy { VoiceExecution(object : VoiceExecution.Port {
        override fun gates() = this@AndroidVoiceRuntime.gates()
        override fun context() = policyContext()
        override fun now() = SystemClock.elapsedRealtime()
        override fun lifecycle(effect: OneShotVoice.Effect) {
            when (effect) {
                is OneShotVoice.Effect.StartCapture -> {
                    val started = capture.start(effect.id, host.languageTag(), { gates().allowed }) { id,text ->
                        if (text == null) execution.cancel(id) else execution.command(id,text)
                    }
                    if (!started) main.post { execution.cancel(effect.id) }
                }
                is OneShotVoice.Effect.StopCapture -> capture.stop(effect.id)
                is OneShotVoice.Effect.CancelExecution -> host.dismissConfirmation()
                else -> Unit
            }
        }

        override fun wakeDetector(generation: Long, enabled: Boolean) {
            if (!enabled) { stopDetector(); return }
            if (!gates().allowed || !wakeGate.arm(generation, detector.model, now())) {
                detectorFailure(); return
            }
            detecting = true
            val ok = runCatching {
                detector.start { hit ->
                    main.post {
                        if (!gates().allowed) { execution.refresh(); return@post }
                        val name = wakeGate.accept(generation, hit, now()) ?: return@post
                        execution.wake(generation,name)
                    }
                }
            }.getOrDefault(false)
            if (!ok) detectorFailure()
        }

        override fun confirm(id: Long, action: VoiceCommandPolicy.Action) {
            error("Unbound confirmation is not supported")
        }
        override fun requestContact(id: Long, name: String, lookup: VoiceExecution.Lookup): Boolean {
            if (!gates().allowed) return false
            return runCatching {
                worker.execute {
                    val result = contacts.resolve(name)
                    main.post { if (!closed) execution.contactResolved(id,lookup,result) }
                }
                true
            }.getOrDefault(false)
        }
        override fun confirmCall(id: Long, contact: VoiceContact.Target) =
            host.confirmCall(contact) { approved -> main.post { execution.confirmation(id,approved) } }
        override fun confirmMessage(id: Long, contact: VoiceContact.Target, app: AppRef, body: String) =
            host.confirmMessage(contact,app,body) { approved -> main.post { execution.confirmation(id,approved) } }
        override fun dispatch(action: VoiceCommandPolicy.Action) =
            if (gates().allowed) dispatcher.dispatch(action) else VoiceExecution.Outcome.REJECTED
        override fun dispatchCall(contact: VoiceContact.Target, dialer: AppRef) =
            if (gates().allowed) dispatcher.dispatchCall(contact,dialer) else VoiceExecution.Outcome.REJECTED
        override fun dispatchMessage(contact: VoiceContact.Target, app: AppRef, body: String) =
            if (gates().allowed) dispatcher.dispatchMessage(contact,app,body) else VoiceExecution.Outcome.REJECTED
        override fun outcome(id: Long, result: VoiceExecution.Outcome) {
            host.dismissConfirmation()
            host.outcome(result)
        }
    }) }

    private fun detectorFailure() {
        failed = true
        stopDetector()
        main.post { if (!closed) execution.refresh() }
    }

    private fun stopDetector() {
        wakeGate.disarm()
        if (detecting) {
            detecting = false
            if (runCatching { detector.stop() }.isFailure) failed = true
        }
    }

    override fun start() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (closed || running) return
        running = true
        failed = false
        tick.run()
    }

    /** Host must call immediately on disconnect, permission revocation or loss of ownership. */
    override fun refresh() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (!closed) execution.refresh()
    }

    override fun close() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (closed) return
        closed = true
        running = false
        main.removeCallbacks(tick)
        execution.refresh()
        stopDetector()
        capture.close()
        host.dismissConfirmation()
        worker.shutdownNow()
    }
}
