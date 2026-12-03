package com.yegorkapomidorka.headswap.ui

import android.app.AlertDialog
import android.content.Intent
import android.provider.Settings
import android.telecom.TelecomManager
import android.view.View
import android.widget.LinearLayout
import android.widget.Toast
import com.yegorkapomidorka.headswap.MainActivity
import com.yegorkapomidorka.headswap.R
import com.yegorkapomidorka.headswap.desktop.DesktopAppCatalog
import com.yegorkapomidorka.headswap.launcher.AppRef
import com.yegorkapomidorka.headswap.launcher.AndroidGeminiSetup
import com.yegorkapomidorka.headswap.launcher.GeminiReadiness
import com.yegorkapomidorka.headswap.launcher.DriveProfile
import com.yegorkapomidorka.headswap.launcher.LauncherPrefs

/** Selection belongs to the phone settings, never an unrestricted car-side app picker. */
class DriveProfileScreen(host: MainActivity) : Screen(host) {
    private val prefs = LauncherPrefs(ctx)
    private val geminiSetup = AndroidGeminiSetup(ctx)
    private val body = ctx.vbox(12).apply { pad(ctx, 20, 12, 20, 24) }
    override val view: View = scaffold(ctx, ctx.getString(R.string.drive_apps_title), { host.back() }, body)
    private var catalog = emptyList<DesktopAppCatalog.Entry>()
    private var dialer: String? = null
    private var dialog: AlertDialog? = null

    override fun onShow() {
        refreshCatalog()
        render()
    }

    override fun onHide() {
        dialog?.dismiss()
        dialog = null
    }

    private fun refreshCatalog() {
        val c = ctx
        val pm = c.packageManager
        dialer = runCatching { c.getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        catalog = DesktopAppCatalog.select(pm.queryIntentActivities(intent, 0).mapNotNull { entry ->
            val info = entry.activityInfo ?: return@mapNotNull null
            DesktopAppCatalog.Entry(info.packageName, info.name, entry.loadLabel(pm).toString(),
                info.enabled && info.applicationInfo.enabled, info.exported)
        }, c.packageName)
    }

    private fun refs() = catalog.map { AppRef(it.packageName, it.className) }
    private fun selection() = DriveProfile.normalize(prefs.driveProfile, ctx.packageName, dialer)
    private fun title(role: DriveProfile.Role): String = when (role) {
        DriveProfile.Role.MAPS -> ctx.getString(R.string.drive_apps_maps)
        DriveProfile.Role.PHONE -> ctx.getString(R.string.drive_apps_phone)
        DriveProfile.Role.GEMINI -> ctx.getString(R.string.drive_apps_gemini)
        else -> ctx.getString(R.string.drive_apps_custom, role.ordinal + 1)
    }

    private fun render() {
        val c = ctx
        body.removeAllViews()
        body.addView(c.text(c.getString(R.string.drive_apps_intro), 15f, 400, c.clr(R.color.on2)))
        val slots = DriveProfile.slots(selection(), refs(), c.packageName, dialer, false)
        val geminiEvidence = geminiSetup.evidence()
        val group = c.card(20)
        for ((index, slot) in slots.withIndex()) {
            if (index > 0) group.addView(c.divider())
            val entry = catalog.firstOrNull { it.key == slot.ref?.key }
            val summary = when (slot.role) {
                DriveProfile.Role.GEMINI -> c.getString(geminiStatusText(geminiEvidence.status))
                else -> when (slot.availability) {
                    DriveProfile.Availability.AVAILABLE -> entry?.label.orEmpty()
                    DriveProfile.Availability.NOT_SELECTED -> c.getString(R.string.drive_apps_choose)
                    DriveProfile.Availability.NOT_INSTALLED -> c.getString(R.string.drive_apps_missing)
                    DriveProfile.Availability.NOT_CONFIGURED -> c.getString(R.string.drive_apps_missing)
                }
            }
            val editable = index in 2..4
            val row = c.hbox(14).apply {
                minimumHeight = c.dp(72)
                pad(c, 16, 12, 16, 12)
                addView(c.text((index + 1).toString().padStart(2, '0'), 14f, 600, c.clr(R.color.acc), true))
                addView(c.vbox(5).apply {
                    addView(c.text(title(slot.role), 17f, 600))
                    addView(c.text(summary, 14f, 400, c.clr(R.color.on2)))
                }, lp(0, WRAP, 1f))
                if (editable) {
                    addView(c.icon(R.drawable.ic_chevron, 20, c.clr(R.color.on2)))
                    background = c.rippleBg(null, 0)
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { choose(index - 2) }
                } else if (slot.role == DriveProfile.Role.GEMINI) {
                    addView(c.icon(R.drawable.ic_settings, 20, c.clr(R.color.on2)))
                    background = c.rippleBg(null, 0)
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        showGeminiSetup()
                    }
                }
            }
            group.addView(row, lp(MATCH, WRAP))
        }
        body.addView(group, lp(MATCH, WRAP))
        body.addView(c.text(c.getString(R.string.dstream_voice_consent_explanation), 14f, 400, c.clr(R.color.on2)))
        body.addView(c.primaryButton(c.getString(if (prefs.voiceOptIn)
            R.string.dstream_voice_disable else R.string.dstream_voice_enable)).apply {
            setOnClickListener {
                if (prefs.voiceOptIn) {
                    prefs.voiceOptIn = false
                    render()
                } else {
                    dialog?.dismiss()
                    dialog = AlertDialog.Builder(host)
                        .setTitle(R.string.dstream_voice_enable)
                        .setMessage(R.string.dstream_voice_consent_explanation)
                        .setPositiveButton(android.R.string.ok) { _,_ ->
                            prefs.voiceOptIn = true
                            render()
                        }
                        .setNegativeButton(android.R.string.cancel,null)
                        .create()
                    dialog?.show()
                }
            }
        })
        val count = slots.subList(2, 5).count { it.availability == DriveProfile.Availability.AVAILABLE }
        body.addView(c.text(c.getString(R.string.drive_apps_count, count), 14f, 500, c.clr(R.color.on2)))
        body.addView(c.primaryButton(c.getString(R.string.drive_apps_done)).apply { setOnClickListener { host.back() } })
    }

    private fun geminiStatusText(status: GeminiReadiness.Status): Int = when (status) {
        GeminiReadiness.Status.GOOGLE_SERVICE_ACTIVE -> R.string.dstream_gemini_google_active
        GeminiReadiness.Status.OTHER_SERVICE_ACTIVE -> R.string.dstream_gemini_other_active
        GeminiReadiness.Status.NOT_OBSERVED -> R.string.dstream_gemini_not_observed
        GeminiReadiness.Status.CHECK_FAILED -> R.string.dstream_gemini_check_failed
    }

    private fun showGeminiSetup() {
        val evidence = geminiSetup.evidence()
        dialog?.dismiss()
        val builder = AlertDialog.Builder(host)
            .setTitle(R.string.drive_apps_gemini)
            .setMessage(ctx.getString(geminiStatusText(evidence.status)) + "\n\n" +
                ctx.getString(R.string.dstream_gemini_setup_explanation))
            .setPositiveButton(R.string.dstream_gemini_default_settings) { _,_ ->
                runCatching { host.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
                    .onFailure { Toast.makeText(ctx,R.string.dstream_gemini_check_failed,Toast.LENGTH_LONG).show() }
            }
            .setNegativeButton(android.R.string.cancel,null)
        if (evidence.geminiLaunchAvailable) {
            builder.setNeutralButton(R.string.dstream_gemini_open) { _,_ ->
                val intent = geminiSetup.launchIntent()
                if (intent == null || runCatching { host.startActivity(intent) }.isFailure)
                    Toast.makeText(ctx,R.string.dstream_gemini_check_failed,Toast.LENGTH_LONG).show()
            }
        }
        dialog = builder.create()
        dialog?.show()
    }

    private fun choose(index: Int) {
        refreshCatalog()
        val c = ctx
        val before = selection()
        val installed = refs().toSet()
        val candidates = catalog.filter { entry ->
            DriveProfile.choose(before, index, AppRef(entry.packageName, entry.className),
                installed, c.packageName, dialer) != null
        }
        val choices = listOf(c.getString(R.string.drive_apps_clear)) + candidates.map { it.label + "  ·  " + it.packageName }
        dialog?.dismiss()
        dialog = AlertDialog.Builder(host)
            .setTitle(c.getString(R.string.drive_apps_custom, index + 3))
            .setItems(choices.toTypedArray()) { _, which ->
                val picked = candidates.getOrNull(which - 1)?.let { AppRef(it.packageName, it.className) }
                // Revalidate just before persisting, in case the catalog changed while the dialog was open.
                refreshCatalog()
                DriveProfile.choose(selection(), index, picked, refs().toSet(), c.packageName, dialer)?.let {
                    prefs.driveProfile = it
                }
                render()
            }.create()
        dialog?.show()
    }
}
