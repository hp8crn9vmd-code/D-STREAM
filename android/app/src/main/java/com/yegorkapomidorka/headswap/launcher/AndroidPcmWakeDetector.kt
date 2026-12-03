package com.yegorkapomidorka.headswap.launcher

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock

/**
 * Local PCM transport for a separately qualified acoustic classifier.
 * No speech-to-text, audio persistence, network or automatic retry.
 * A classifier must return promptly, consume only the supplied frame and not retain it.
 */
internal class AndroidPcmWakeDetector(
    context: Context,
    override val model: VoiceWakeGate.Model,
    private val classifier: Classifier,
    private val allowed: () -> Boolean,
) : AndroidVoiceRuntime.Detector {
    interface Classifier {
        fun reset()
        fun accept16k(frame: ShortArray): Pair<VoiceWakeGate.Name, Float>?
    }

    private val ctx = context.applicationContext
    @Volatile private var running = false
    @Volatile private var failed = false
    @Volatile private var hitDelivered = false
    private var thread: Thread? = null
    private val sampleRate = 16_000
    private val frameSize = 320 // 20 ms, signed PCM16, mono

    private fun permitted() = runCatching {
        allowed() && ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    override fun healthy(): Boolean = !failed && (hitDelivered || (running && thread?.isAlive == true))

    override fun start(callback: (VoiceWakeGate.Hit) -> Unit): Boolean {
        if (Build.VERSION.SDK_INT < 29 || thread != null || failed ||
            !model.local || !model.validated || model.names.isEmpty() || !permitted()) return false
        val min = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) return false
        val record = runCatching {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, sampleRate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min,frameSize * 2 * 4))
        }.getOrNull() ?: return false
        if (record.state != AudioRecord.STATE_INITIALIZED || record.sampleRate != sampleRate ||
            record.channelCount != 1 || record.audioFormat != AudioFormat.ENCODING_PCM_16BIT) {
            record.release()
            return false
        }
        hitDelivered = false
        running = true
        val worker = Thread({
            val frame = ShortArray(frameSize)
            try {
                classifier.reset()
                if (!running || !permitted()) return@Thread
                record.startRecording()
                if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) error("recording not started")
                val configDeadline = SystemClock.elapsedRealtime() + 1000L
                var filled = 0
                while (running && permitted()) {
                    val config = record.activeRecordingConfiguration
                    // If Android cannot establish the capture or silences it, do not classify.
                    if (config == null) {
                        if (SystemClock.elapsedRealtime() >= configDeadline) error("capture unavailable")
                        Thread.sleep(10)
                        continue
                    }
                    if (config.isClientSilenced) error("capture silenced")
                    val read = record.read(frame, filled, frameSize - filled, AudioRecord.READ_NON_BLOCKING)
                    if (read < 0) error("capture failed")
                    if (read == 0) { Thread.sleep(10); continue }
                    filled += read
                    if (filled != frameSize) continue
                    val hit = classifier.accept16k(frame)
                    frame.fill(0)
                    filled = 0
                    if (running && permitted() && hit != null && hit.first in model.names &&
                        hit.second.isFinite() && hit.second in 0.90f..1f) {
                        hitDelivered = true
                        callback(VoiceWakeGate.Hit(hit.first,hit.second,SystemClock.elapsedRealtime()))
                        break
                    }
                }
            } catch (_: Exception) {
                if (running) failed = true
            } finally {
                running = false
                frame.fill(0)
                if (runCatching { record.stop() }.isFailure && record.recordingState == AudioRecord.RECORDSTATE_RECORDING)
                    failed = true
                if (runCatching { record.release() }.isFailure) failed = true
                if (runCatching { classifier.reset() }.isFailure) failed = true
            }
        },"dstream-wake-pcm")
        thread = worker
        return runCatching { worker.start(); true }.getOrElse {
            running = false
            thread = null
            failed = true
            runCatching { record.release() }
            false
        }
    }

    /** Stop before opening command capture. Never start a second recorder on failed cleanup. */
    override fun stop() {
        running = false
        val worker = thread ?: return
        worker.join(350)
        if (worker.isAlive) {
            failed = true
            error("wake recorder cleanup not confirmed")
        }
        thread = null
        hitDelivered = false
        if (failed) error("wake recorder failed")
    }
}
