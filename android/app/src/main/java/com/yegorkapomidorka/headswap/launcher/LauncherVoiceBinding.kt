package com.yegorkapomidorka.headswap.launcher

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import com.yegorkapomidorka.headswap.desktop.DesktopAppCatalog
import com.yegorkapomidorka.headswap.dex.DexState

/**
 * Production launcher lifecycle boundary. The default factory deliberately supplies no
 * detector until a real, locally validated acoustic model is installed.
 * Never infer a parked state or implement call/message confirmation by guessing consent.
 */
internal class LauncherVoiceBinding(
    context: Context,
    private val detectorFactory: () -> AndroidVoiceRuntime.Detector? = { null },
) {
    private val ctx = context.applicationContext
    private val prefs = LauncherPrefs(ctx)
    private val main = Handler(Looper.getMainLooper())
    private val displays = ctx.getSystemService(DisplayManager::class.java)
    private val audio = ctx.getSystemService(AudioManager::class.java)
    @Volatile private var resumed = false
    @Volatile private var display = -1
    @Volatile private var closed = false
    private var observed = false
    private val lifecycle = CarVoiceLifecycle { parent ->
        val detector = detectorFactory() ?: return@CarVoiceLifecycle null
        if (!detector.model.local || !detector.model.validated || detector.model.names.isEmpty())
            return@CarVoiceLifecycle null
        AndroidVoiceRuntime(ctx, object : AndroidVoiceRuntime.Host {
            override fun connected() = owns(parent)
            override fun displayId() = parent
            override fun optedIn() = prefs.voiceOptIn
            override fun microphoneAvailable() = micClear()
            override fun languageTag() = if (ctx.resources.configuration.locales[0].language == "ar") "ar-JO" else "en-US"
            override fun parkedVerified() = false
            override fun confirmCall(contact: VoiceContact.Target, reply: (Boolean) -> Unit) = false
            override fun confirmMessage(contact: VoiceContact.Target, app: AppRef, body: String,
                                        reply: (Boolean) -> Unit) = false
            override fun dismissConfirmation() = Unit
            override fun outcome(result: VoiceExecution.Outcome) = Unit
        }, detector)
    }

    private fun owns(parent: Int) = !closed && resumed && display == parent &&
        DesktopAppCatalog.ownsDisplay(parent, DexState.displayId) && LauncherModel.foreign == null

    // Mode and legacy-assistant conflict checks are conservative hints, not proof of exclusive mic ownership.
    private fun micClear(): Boolean = runCatching {
        audio?.mode == AudioManager.MODE_NORMAL && !LauncherModel.assistantOpen
    }.getOrDefault(false)

    private val prefObserver = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == LauncherPrefs.VOICE_OPT_IN_KEY) main.post { refresh() }
    }
    private val displayObserver = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) { if (displayId == display) refresh() }
        override fun onDisplayRemoved(displayId: Int) {
            if (displayId == display) {
                display = -1
                refresh()
            }
        }
    }
    private val monitor = object : Runnable {
        override fun run() { refresh() }
    }

    fun resume(parent: Int) {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (closed) return
        resumed = true
        display = parent
        if (!observed) {
            prefs.observeVoiceOptIn(prefObserver)
            displays?.registerDisplayListener(displayObserver,main)
            observed = true
        }
        refresh()
    }

    fun refresh() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (closed) return
        main.removeCallbacks(monitor)
        lifecycle.update(CarVoiceLifecycle.State(display,resumed,owns(display),prefs.voiceOptIn,
            ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
            micClear()))
        // Do not poll or allocate a worker when no validated detector was available.
        if (lifecycle.running) main.postDelayed(monitor,500)
    }

    fun pause() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (closed) return
        resumed = false
        refresh()
        if (observed) {
            prefs.removeVoiceOptInObserver(prefObserver)
            displays?.unregisterDisplayListener(displayObserver)
            observed = false
        }
    }

    fun close() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (closed) return
        pause()
        closed = true
        main.removeCallbacks(monitor)
        lifecycle.close()
    }
}
