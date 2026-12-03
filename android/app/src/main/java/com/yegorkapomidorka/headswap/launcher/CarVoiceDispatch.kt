package com.yegorkapomidorka.headswap.launcher

import android.content.Context
import android.content.Intent
import android.os.Looper
import android.telecom.TelecomManager
import com.yegorkapomidorka.headswap.desktop.DesktopAppCatalog
import com.yegorkapomidorka.headswap.dex.DesktopKeys
import com.yegorkapomidorka.headswap.dex.DexState

/**
 * Concrete adapter for the existing independent car launcher.
 * Only two actions have a wired path here. A submission is not proof of visible output.
 * The voice runtime must create this with the current launcher activity's ownership/connection
 * callbacks and invoke it on the main thread, after VoiceExecution authorization.
 */
internal class CarVoiceDispatch(
    private val context: Context,
    private val displayId: () -> Int,
    private val connected: () -> Boolean,
) {
    private fun ownsCarDisplay(): Boolean =
        connected() && DesktopAppCatalog.ownsDisplay(displayId(), DexState.displayId) &&
            LauncherModel.foreign == null

    fun dispatch(action: VoiceCommandPolicy.Action): VoiceExecution.Outcome {
        if (Looper.myLooper() != Looper.getMainLooper() || !ownsCarDisplay())
            return VoiceExecution.Outcome.REJECTED
        return when (action) {
            is VoiceCommandPolicy.Action.Open -> open(action.ref)
            is VoiceCommandPolicy.Action.Volume -> volume(action.direction)
            else -> VoiceExecution.Outcome.UNSUPPORTED
        }
    }

    private fun open(ref: AppRef): VoiceExecution.Outcome {
        val pm = context.packageManager
        val dialer = context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
        // Re-read the profile and live launcher components rather than trust old recognition state.
        val installed = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .mapNotNull { result ->
                val info = result.activityInfo ?: return@mapNotNull null
                if (!info.applicationInfo.enabled || !info.exported) null else AppRef(info.packageName, info.name)
            }
            .distinct()
        val selected = DriveProfile.slots(LauncherPrefs(context).driveProfile, installed, context.packageName, dialer, false)
        if (DriveProfile.visibleApps(selected).none {
                it.ref == ref && it.availability == DriveProfile.Availability.AVAILABLE
            } || !ownsCarDisplay()) return VoiceExecution.Outcome.REJECTED
        return if (LauncherActions.submitApp(ref)) VoiceExecution.Outcome.SUBMITTED
        else VoiceExecution.Outcome.REJECTED
    }

    private fun volume(direction: Int): VoiceExecution.Outcome {
        if (direction != -1 && direction != 1) return VoiceExecution.Outcome.REJECTED
        val hook = DesktopKeys.adjustVolume ?: return VoiceExecution.Outcome.UNSUPPORTED
        if (!ownsCarDisplay()) return VoiceExecution.Outcome.REJECTED
        hook(direction)
        return VoiceExecution.Outcome.SUBMITTED
    }
}
