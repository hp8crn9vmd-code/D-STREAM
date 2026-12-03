package com.yegorkapomidorka.headswap.launcher

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * One post-wake utterance, never a continuously restarted recognizer.
 * Main-thread owned. The runtime must provide real authorization and stop it on disconnect.
 */
internal class AndroidVoiceCapture(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private class Capture(val id: Long, val recognizer: SpeechRecognizer, val allowed: () -> Boolean,
                          val result: (Long, String?) -> Unit) {
        var timeout: Runnable? = null
    }
    private var active: Capture? = null

    private fun permitted(allowed: () -> Boolean): Boolean =
        allowed() && context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun available(): Boolean =
        Looper.myLooper() == Looper.getMainLooper() && Build.VERSION.SDK_INT >= 31 &&
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)

    /** A true return means capture requested, not microphone or recognition success. */
    fun start(id: Long, languageTag: String, allowed: () -> Boolean, result: (Long, String?) -> Unit): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper() || active != null || id <= 0 ||
            languageTag !in setOf("ar-JO","ar","ar-SA","en-US","en-GB") ||
            !permitted(allowed) || !available()) return false
        val recognizer = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }.getOrNull()
            ?: return false
        val capture = Capture(id, recognizer, allowed, result)
        active = capture
        return runCatching {
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
                override fun onError(error: Int) { complete(capture, null) }
                override fun onResults(results: Bundle?) {
                    val alternatives = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val confidence = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)?.toList()
                    complete(capture, VoiceRecognition.command(alternatives, confidence))
                }
            })
            val timeout = Runnable { complete(capture, null) }
            capture.timeout = timeout
            main.postDelayed(timeout, OneShotVoice.CAPTURE_TIMEOUT_MS)
            recognizer.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true))
            true
        }.getOrElse {
            release(capture)
            false
        }
    }

    private fun complete(capture: Capture, text: String?) {
        if (active !== capture) return
        val accepted = text?.takeIf { permitted(capture.allowed) }
        release(capture)
        // Defer callback to avoid coordinator re-entry. The coordinator must recheck session ID.
        main.post { capture.result(capture.id, accepted?.takeIf { permitted(capture.allowed) }) }
    }

    fun stop(id: Long) {
        check(Looper.myLooper() == Looper.getMainLooper())
        active?.takeIf { it.id == id }?.let(::release)
    }

    fun close() {
        check(Looper.myLooper() == Looper.getMainLooper())
        active?.let(::release)
    }

    private fun release(capture: Capture) {
        if (active !== capture) return
        active = null
        capture.timeout?.let { main.removeCallbacks(it) }
        runCatching { capture.recognizer.cancel() }
        runCatching { capture.recognizer.destroy() }
    }
}
