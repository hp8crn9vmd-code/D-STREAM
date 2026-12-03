package com.yegorkapomidorka.headswap.launcher

import android.Manifest
import android.app.ActivityManager
import android.app.ActivityOptions
import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import com.yegorkapomidorka.headswap.desktop.DesktopAppCatalog
import com.yegorkapomidorka.headswap.dex.DesktopKeys
import com.yegorkapomidorka.headswap.dex.DexState

/**
 * Concrete adapter for the existing independent car launcher.
 * Open, Volume, ready-child Maps navigation and confirmed calls have wired paths. Submission is not proof of visible output.
 * The voice runtime must create this with the current launcher activity's ownership/connection
 * callbacks and invoke it on the main thread, after VoiceExecution authorization.
 */
internal class CarVoiceDispatch(
    private val context: Context,
    private val displayId: () -> Int,
    private val connected: () -> Boolean,
    private val parkedVerified: () -> Boolean = { false },
    private val voiceInputAllowed: () -> Boolean = { false },
) {
    private val media = AndroidVoiceMedia(context)

    private fun ownsCarDisplay(): Boolean =
        connected() && DesktopAppCatalog.ownsDisplay(displayId(), DexState.displayId) &&
            LauncherModel.foreign == null

    fun dispatch(action: VoiceCommandPolicy.Action): VoiceExecution.Outcome {
        if (Looper.myLooper() != Looper.getMainLooper() || !ownsCarDisplay())
            return VoiceExecution.Outcome.REJECTED
        return when (action) {
            is VoiceCommandPolicy.Action.Open -> open(action.ref)
            is VoiceCommandPolicy.Action.Volume -> volume(action.direction)
            is VoiceCommandPolicy.Action.Navigate -> navigate(action.destination)
            is VoiceCommandPolicy.Action.SearchMusic -> media.dispatch(action.ref.pkg, VoiceMedia.Operation.SEARCH, action.query) { ownsCarDisplay() && isSelected(action.ref) }
            is VoiceCommandPolicy.Action.Ui -> controlUi(action)
            is VoiceCommandPolicy.Action.AppSearch -> searchApp(action)
            is VoiceCommandPolicy.Action.Media -> media.dispatch(action.ref.pkg, action.operation, null) { ownsCarDisplay() && isSelected(action.ref) }
            else -> VoiceExecution.Outcome.UNSUPPORTED
        }
    }

    fun uiState(): VoiceUi.State {
        val area = LauncherModel.area
        val embedded = area is Area.App || area == Area.Navigator
        val parent = displayId()
        val ref = when (area) {
            is Area.App -> area.ref
            Area.Navigator -> EmbedHost.nav.wantKey?.let(AppRef::parse)
            else -> null
        }
        val target = if (ref == null || !ownsCarDisplay()) null else
            if (area == Area.Navigator) EmbedHost.voiceNavTarget(parent) else EmbedHost.voiceAppTarget(parent, ref)
        val window = if (ref != null && target != null) VoiceUi.Window(ref,parent,target.child,target.leaseHandle,area == Area.Navigator) else null
        return VoiceUi.State(window,embedded,parkedVerified(),area.toString())
    }

    private fun controlUi(action: VoiceCommandPolicy.Action.Ui): VoiceExecution.Outcome {
        val current = uiState()
        if (current != action.state || !VoiceUi.allowed(action.operation,current) || !ownsCarDisplay())
            return VoiceExecution.Outcome.REJECTED
        when (action.operation) {
            VoiceUi.Operation.HOME -> LauncherActions.home()
            VoiceUi.Operation.SETTINGS -> {
                if (LauncherModel.area != Area.Settings) LauncherActions.openSettings()
            }
            VoiceUi.Operation.CALLS -> LauncherActions.openCalls()
            VoiceUi.Operation.BACK -> {
                if (!current.embedded) {
                    if (LauncherModel.area == Area.Settings && LauncherModel.settingsBack()) Unit
                    else LauncherModel.back()
                } else {
                    val window = current.window ?: return VoiceExecution.Outcome.REJECTED
                    if (!isSelected(window.ref)) return VoiceExecution.Outcome.REJECTED
                    return if (EmbedHost.submitVoiceUi(window,action.operation) {
                        voiceInputAllowed() && ownsCarDisplay() && isSelected(window.ref) && LauncherModel.area.toString() == current.screen
                    }) VoiceExecution.Outcome.SUBMITTED else VoiceExecution.Outcome.REJECTED
                }
            }
            else -> {
                val window = current.window ?: return VoiceExecution.Outcome.REJECTED
                if (!isSelected(window.ref)) return VoiceExecution.Outcome.REJECTED
                return if (EmbedHost.submitVoiceUi(window,action.operation) {
                    voiceInputAllowed() && ownsCarDisplay() && parkedVerified() && isSelected(window.ref) && LauncherModel.area.toString() == current.screen
                }) VoiceExecution.Outcome.SUBMITTED else VoiceExecution.Outcome.REJECTED
            }
        }
        return VoiceExecution.Outcome.SUBMITTED
    }

    /** Use only public search entry points resolved inside the selected package. */
    private fun searchApp(action: VoiceCommandPolicy.Action.AppSearch): VoiceExecution.Outcome {
        val window = action.window
        fun stillAllowed(): Boolean {
            val current = uiState()
            return ownsCarDisplay() && voiceInputAllowed() && VoiceAppSearch.eligible(current) &&
                current.window == window && isSelected(window.ref)
        }
        if (!VoiceAppSearch.valid(action.query) || !stillAllowed()) return VoiceExecution.Outcome.REJECTED
        if (Build.VERSION.SDK_INT < 29 ||
            !context.packageManager.hasSystemFeature(PackageManager.FEATURE_ACTIVITIES_ON_SECONDARY_DISPLAYS))
            return VoiceExecution.Outcome.UNSUPPORTED
        val intent = when (VoiceAppSearch.route(window)) {
            VoiceAppSearch.Route.MAPS -> {
                val uri = VoiceAppSearch.mapsUri(action.query) ?: return VoiceExecution.Outcome.REJECTED
                Intent(Intent.ACTION_VIEW, Uri.parse(uri))
            }
            VoiceAppSearch.Route.ANDROID_SEARCH -> Intent(Intent.ACTION_SEARCH)
                .putExtra(SearchManager.QUERY, action.query)
        }.setPackage(window.ref.pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val handlers = context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            .mapNotNull { result ->
                val info = result.activityInfo ?: return@mapNotNull null
                if (!info.exported || !info.enabled || !info.applicationInfo.enabled ||
                    info.packageName != window.ref.pkg ||
                    (info.permission != null && context.checkSelfPermission(info.permission) != PackageManager.PERMISSION_GRANTED))
                    return@mapNotNull null
                ComponentName(info.packageName, info.name)
            }.distinct()
        val handler = handlers.singleOrNull() ?: return VoiceExecution.Outcome.UNSUPPORTED
        intent.component = handler
        val manager = context.getSystemService(ActivityManager::class.java) ?: return VoiceExecution.Outcome.UNSUPPORTED
        val displays = context.getSystemService(DisplayManager::class.java) ?: return VoiceExecution.Outcome.UNSUPPORTED
        if (displays.getDisplay(window.child)?.isValid != true ||
            !manager.isActivityStartAllowedOnDisplay(context, window.child, intent) || !stillAllowed())
            return VoiceExecution.Outcome.REJECTED
        return runCatching {
            context.startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(window.child).toBundle())
            VoiceExecution.Outcome.SUBMITTED
        }.getOrDefault(VoiceExecution.Outcome.FAILED)
    }

    private fun isSelected(ref: AppRef): Boolean {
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
        return DriveProfile.visibleApps(selected).any {
            it.ref == ref && it.availability == DriveProfile.Availability.AVAILABLE
        }
    }

    private fun open(ref: AppRef): VoiceExecution.Outcome {
        if (!isSelected(ref) || !ownsCarDisplay()) return VoiceExecution.Outcome.REJECTED
        return if (LauncherActions.submitApp(ref)) VoiceExecution.Outcome.SUBMITTED
        else VoiceExecution.Outcome.REJECTED
    }

    /** Use the documented Maps intent only when the existing Maps child is ready.
     * A cold or unrelated display is not an excuse to send the request to the phone.
     */
    private fun navigate(destination: String): VoiceExecution.Outcome {
        val uri = VoiceNavigation.uri(destination) ?: return VoiceExecution.Outcome.REJECTED
        if (Build.VERSION.SDK_INT < 29 ||
            !context.packageManager.hasSystemFeature(PackageManager.FEATURE_ACTIVITIES_ON_SECONDARY_DISPLAYS))
            return VoiceExecution.Outcome.UNSUPPORTED
        if (LauncherModel.navigatorPkg != DriveProfile.MAPS_PACKAGE || !ownsCarDisplay())
            return VoiceExecution.Outcome.REJECTED
        val parent = displayId()
        val target = EmbedHost.voiceNavTarget(parent) ?: return VoiceExecution.Outcome.REJECTED
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
            .setPackage(DriveProfile.MAPS_PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val manager = context.getSystemService(ActivityManager::class.java) ?: return VoiceExecution.Outcome.UNSUPPORTED
        val displays = context.getSystemService(DisplayManager::class.java) ?: return VoiceExecution.Outcome.UNSUPPORTED
        if (intent.resolveActivity(context.packageManager) == null ||
            displays.getDisplay(target.child)?.isValid != true ||
            !manager.isActivityStartAllowedOnDisplay(context, target.child, intent))
            return VoiceExecution.Outcome.REJECTED
        if (!ownsCarDisplay() || displayId() != parent || EmbedHost.voiceNavTarget(parent) != target)
            return VoiceExecution.Outcome.REJECTED
        return runCatching {
            context.startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(target.child).toBundle())
            LauncherModel.go(Area.Navigator)
            VoiceExecution.Outcome.SUBMITTED
        }.getOrDefault(VoiceExecution.Outcome.FAILED)
    }

    /** Only the confirmed, freshly re-resolved target from VoiceExecution may reach this path.
     * No raw spoken number, alternate dialer fallback, or automatic retry.
     */
    fun dispatchCall(contact: VoiceContact.Target, dialer: AppRef): VoiceExecution.Outcome {
        if (Looper.myLooper() != Looper.getMainLooper() || !ownsCarDisplay())
            return VoiceExecution.Outcome.REJECTED
        if (contact.contactId <= 0 || contact.name.isBlank() ||
            VoiceContact.numberKey(contact.number) != contact.number)
            return VoiceExecution.Outcome.REJECTED
        if (context.checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED ||
            context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
            return VoiceExecution.Outcome.REJECTED
        val telecom = context.getSystemService(TelecomManager::class.java) ?: return VoiceExecution.Outcome.UNSUPPORTED
        if (telecom.defaultDialerPackage != dialer.pkg) return VoiceExecution.Outcome.REJECTED
        if (Build.VERSION.SDK_INT < 29) return VoiceExecution.Outcome.UNSUPPORTED
        val telephony = context.getSystemService(TelephonyManager::class.java) ?: return VoiceExecution.Outcome.UNSUPPORTED
        val emergency = runCatching { telephony.isEmergencyNumber(contact.number) }.getOrNull()
        if (emergency != false || !ownsCarDisplay() || telecom.defaultDialerPackage != dialer.pkg ||
            context.checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED ||
            context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
            return VoiceExecution.Outcome.REJECTED
        return runCatching {
            telecom.placeCall(Uri.fromParts("tel", contact.number, null), Bundle())
            VoiceExecution.Outcome.SUBMITTED
        }.getOrDefault(VoiceExecution.Outcome.FAILED)
    }

    /**
     * Draft-only fallback. It requires a verified parked state because final sending
     * remains a user interaction. Never simulate the WhatsApp Send button.
     */
    fun dispatchMessage(contact: VoiceContact.Target, app: AppRef, body: String): VoiceExecution.Outcome {
        if (Looper.myLooper() != Looper.getMainLooper() || !ownsCarDisplay() || !parkedVerified())
            return VoiceExecution.Outcome.REJECTED
        val uri = VoiceWhatsApp.draftUri(app, contact, body) ?: return VoiceExecution.Outcome.REJECTED
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED ||
            !isSelected(app)) return VoiceExecution.Outcome.REJECTED
        if (Build.VERSION.SDK_INT < 29 ||
            !context.packageManager.hasSystemFeature(PackageManager.FEATURE_ACTIVITIES_ON_SECONDARY_DISPLAYS))
            return VoiceExecution.Outcome.UNSUPPORTED
        val parent = displayId()
        val target = EmbedHost.voiceAppTarget(parent, app) ?: return VoiceExecution.Outcome.REJECTED
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(app.pkg)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val manager = context.getSystemService(ActivityManager::class.java) ?: return VoiceExecution.Outcome.UNSUPPORTED
        val displays = context.getSystemService(DisplayManager::class.java) ?: return VoiceExecution.Outcome.UNSUPPORTED
        if (intent.resolveActivity(context.packageManager) == null ||
            displays.getDisplay(target.child)?.isValid != true ||
            !manager.isActivityStartAllowedOnDisplay(context, target.child, intent))
            return VoiceExecution.Outcome.REJECTED
        if (!ownsCarDisplay() || !parkedVerified() || displayId() != parent ||
            context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED ||
            !isSelected(app) || EmbedHost.voiceAppTarget(parent, app) != target)
            return VoiceExecution.Outcome.REJECTED
        return runCatching {
            context.startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(target.child).toBundle())
            VoiceExecution.Outcome.DRAFT_SUBMITTED
        }.getOrDefault(VoiceExecution.Outcome.FAILED)
    }

    private fun volume(direction: Int): VoiceExecution.Outcome {
        if (direction != -1 && direction != 1) return VoiceExecution.Outcome.REJECTED
        val hook = DesktopKeys.adjustVolume ?: return VoiceExecution.Outcome.UNSUPPORTED
        if (!ownsCarDisplay()) return VoiceExecution.Outcome.REJECTED
        hook(direction)
        return VoiceExecution.Outcome.SUBMITTED
    }
}
