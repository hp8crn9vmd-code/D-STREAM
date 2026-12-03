package com.yegorkapomidorka.headswap.launcher

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle

/** No cold start, notification-access bypass, automatic retry or cross-player fallback. */
internal class AndroidVoiceMedia(private val context: Context) {
    private fun sessions(): List<VoiceMedia.Session<MediaSession.Token>>? {
        if (context.checkSelfPermission(Manifest.permission.MEDIA_CONTENT_CONTROL) != PackageManager.PERMISSION_GRANTED)
            return null
        return runCatching {
            val manager = context.getSystemService(MediaSessionManager::class.java) ?: return null
            manager.getActiveSessions(null).map { controller ->
                val flags = controller.playbackState?.actions ?: 0L
                val operations = buildSet {
                    if (flags and PlaybackState.ACTION_PLAY_FROM_SEARCH != 0L) add(VoiceMedia.Operation.SEARCH)
                    if (flags and PlaybackState.ACTION_PLAY != 0L) add(VoiceMedia.Operation.PLAY)
                    if (flags and PlaybackState.ACTION_PAUSE != 0L) add(VoiceMedia.Operation.PAUSE)
                    if (flags and PlaybackState.ACTION_SKIP_TO_NEXT != 0L) add(VoiceMedia.Operation.NEXT)
                    if (flags and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L) add(VoiceMedia.Operation.PREVIOUS)
                }
                VoiceMedia.Session(controller.packageName, controller.sessionToken, operations)
            }
        }.getOrNull()
    }

    fun capabilities(pkg: String): Set<VoiceMedia.Operation> =
        sessions()?.filter { it.pkg == pkg }?.distinctBy { it.token }?.singleOrNull()?.supported.orEmpty()

    fun dispatch(pkg: String, operation: VoiceMedia.Operation, query: String?, allowed: () -> Boolean): VoiceExecution.Outcome {
        if (operation == VoiceMedia.Operation.SEARCH && (query == null || !VoiceMedia.validQuery(query)))
            return VoiceExecution.Outcome.REJECTED
        if (!allowed()) return VoiceExecution.Outcome.REJECTED
        val initial = sessions() ?: return VoiceExecution.Outcome.UNSUPPORTED
        val target = VoiceMedia.select(initial, pkg, operation) ?: return VoiceExecution.Outcome.UNSUPPORTED
        return runCatching {
            val current = VoiceMedia.select(sessions().orEmpty(), pkg, operation)
            if (current?.token != target.token || !allowed() ||
                context.checkSelfPermission(Manifest.permission.MEDIA_CONTENT_CONTROL) != PackageManager.PERMISSION_GRANTED)
                return VoiceExecution.Outcome.REJECTED
            val controller = MediaController(context, target.token)
            if (controller.packageName != pkg || !allowed()) return VoiceExecution.Outcome.REJECTED
            val controls = controller.transportControls
            when (operation) {
                VoiceMedia.Operation.SEARCH -> controls.playFromSearch(query!!, Bundle())
                VoiceMedia.Operation.PLAY -> controls.play()
                VoiceMedia.Operation.PAUSE -> controls.pause()
                VoiceMedia.Operation.NEXT -> controls.skipToNext()
                VoiceMedia.Operation.PREVIOUS -> controls.skipToPrevious()
            }
            VoiceExecution.Outcome.SUBMITTED
        }.getOrDefault(VoiceExecution.Outcome.FAILED)
    }
}
