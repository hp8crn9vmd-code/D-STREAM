package com.yegorkapomidorka.headswap.launcher

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.voice.VoiceInteractionService

/** Read-only readiness probe. No binding to the assistant and no spoken data transfer. */
internal class AndroidGeminiSetup(private val context: Context) {
    fun launchIntent(): Intent? = runCatching {
        context.packageManager.getLaunchIntentForPackage(GeminiReadiness.GEMINI_PACKAGE)
            ?.takeIf { it.component?.packageName == GeminiReadiness.GEMINI_PACKAGE }
    }.getOrNull()

    fun evidence(): GeminiReadiness.Evidence {
        val active = runCatching {
            context.packageManager.queryIntentServices(Intent(VoiceInteractionService.SERVICE_INTERFACE),0)
                .mapNotNull { it.serviceInfo }
                .filter { it.permission == Manifest.permission.BIND_VOICE_INTERACTION && it.applicationInfo.enabled }
                .filter { VoiceInteractionService.isActiveService(context,ComponentName(it.packageName,it.name)) }
                .map { it.packageName }
        }.getOrNull()
        return GeminiReadiness.evaluate(active,launchIntent() != null)
    }
}
