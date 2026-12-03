package com.yegorkapomidorka.headswap.link.car

import android.content.Context

/** Выбранный способ беспроводного подключения ([WlMode]). Отдельный файл prefs: [CarProfile.clear] его не стирает. */
class WlModePrefs(ctx: Context) {
    private val app = ctx.applicationContext
    private val sp = app.getSharedPreferences("wl_mode", Context.MODE_PRIVATE)

    val mode: WlMode get() = WlMode.entries.firstOrNull { it.name == sp.getString("mode", null) } ?: WlMode.NONE

    /** «Стоп» человеком в остальных режимах: открытие приложения ожидание машины не поднимает до ACL_CONNECTED или ручного старта. */
    var carMuted: Boolean
        get() = sp.getBoolean("carMuted", false)
        set(v) { sp.edit().putBoolean("carMuted", v).apply() }

    /**
     * Сменить режим. Переход между BOX и остальными забывает устройство из [CarProfile] ([CarPairing.forget]): MAC бокса
     * не должен считаться машиной и наоборот. Идущий сервис не трогает: остановить его - дело вызывающего (ACTION_STOP).
     */
    fun set(new: WlMode) {
        // Retain a stored legacy mode only until the owner selects a supported replacement.
        if (new == WlMode.BOX) return
        val old = mode
        if (old == new) return
        if (WlPolicy.forgetOnSwitch(old, new) && CarProfile(app).isSet) CarPairing.forget(app)
        sp.edit().putString("mode", new.name).apply()
    }
}
