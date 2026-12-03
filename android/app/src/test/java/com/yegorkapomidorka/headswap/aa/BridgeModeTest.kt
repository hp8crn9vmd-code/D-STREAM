package com.yegorkapomidorka.headswap.aa

import android.content.ContextWrapper
import android.content.SharedPreferences
import org.junit.Assert.*
import org.junit.Test
import java.lang.reflect.Proxy

class BridgeModeTest {
    private class MemoryPrefs : ContextWrapper(null) {
        val values = mutableMapOf<String, Any>()
        private val editor = Proxy.newProxyInstance(SharedPreferences.Editor::class.java.classLoader,
            arrayOf(SharedPreferences.Editor::class.java)) { proxy, method, args ->
            when (method.name) {
                "putString" -> { values[args!![0] as String] = args[1]; proxy }
                "apply" -> null
                else -> error("Unexpected editor ${method.name}")
            }
        } as SharedPreferences.Editor
        private val prefs = Proxy.newProxyInstance(SharedPreferences::class.java.classLoader,
            arrayOf(SharedPreferences::class.java)) { _, method, args ->
            when (method.name) {
                "getString" -> values[args!![0] as String] ?: args[1]
                "edit" -> editor
                else -> error("Unexpected preferences ${method.name}")
            }
        } as SharedPreferences
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = prefs
    }

    @Test fun defaultIsIndependentDisplayAndLegacyKeysMigrate() {
        assertEquals(BridgeMode.DESKTOP, BridgeMode.DEFAULT)
        assertEquals(BridgeMode.DESKTOP, BridgeMode.parse(null))
        assertEquals(BridgeMode.DESKTOP, BridgeMode.parse(""))
        assertEquals(BridgeMode.DESKTOP, BridgeMode.parse("DESKTOP"))      // ключ, а не имя константы
        assertEquals(BridgeMode.DESKTOP, BridgeMode.parse("aa"))
        assertEquals(BridgeMode.DESKTOP, BridgeMode.parse("desktop"))
    }

    @Test fun keysAreUniqueAndRoundTrip() {
        assertEquals(listOf("desktop"), BridgeMode.values().map { it.key })
        for (m in BridgeMode.values()) assertEquals(BridgeMode.DESKTOP, BridgeMode.parse(m.key))
    }

    @Test fun desktopIsAndroid13Plus() {
        assertEquals(33, BridgeMode.DESKTOP_MIN_SDK)
        assertFalse(BridgeMode.desktopSupported(29))
        assertFalse(BridgeMode.desktopSupported(32))
        assertTrue(BridgeMode.desktopSupported(33))
        assertTrue(BridgeMode.desktopSupported(37))
    }

    @Test fun effectiveModeNeverFallsBackToAndroidAuto() {
        for (sdk in listOf(0, 29, 31, 32)) {
            assertEquals(BridgeMode.DESKTOP, BridgeMode.effective(BridgeMode.DESKTOP, sdk))
            assertEquals(BridgeMode.DESKTOP, BridgeMode.effective(BridgeMode.parse("aa"), sdk))
        }
    }

    @Test fun effectiveModeOnSupportedAndroidIsAlwaysIndependent() {
        for (sdk in listOf(33, 34, 36, 37)) {
            assertEquals(BridgeMode.DESKTOP, BridgeMode.effective(BridgeMode.DESKTOP, sdk))
            assertEquals(BridgeMode.DESKTOP, BridgeMode.effective(BridgeMode.parse("aa"), sdk))
        }
    }

    @Test fun hostIsReusedOnlyInTheSameMode() {
        for (a in BridgeMode.values()) for (b in BridgeMode.values()) assertEquals(a == b, BridgeMode.hostReusable(a, b))
    }

    @Test fun freshInstallIsIndependentAndLegacyWritesMigrate() {
        val context = MemoryPrefs()
        assertEquals(BridgeMode.DESKTOP, AaPrefs(context).bridgeMode)
        AaPrefs(context).bridgeMode = BridgeMode.DESKTOP
        assertEquals(BridgeMode.DESKTOP, AaPrefs(context).bridgeMode)
        assertEquals("desktop", context.values["bridgeMode"])
        context.values["bridgeMode"] = "aa"
        assertEquals(BridgeMode.DESKTOP, AaPrefs(context).bridgeMode)
        AaPrefs(context).bridgeMode = AaPrefs(context).bridgeMode
        assertEquals("desktop", context.values["bridgeMode"])
        assertEquals(BridgeMode.DESKTOP, AaPrefs(context).bridgeMode)
    }

    @Test fun legacySdkNeverSelectsAndroidAuto() {
        val context = MemoryPrefs()
        AaPrefs(context).bridgeMode = BridgeMode.DESKTOP
        val stored = AaPrefs(context).bridgeMode
        assertEquals(BridgeMode.DESKTOP, stored)      // после обновления до Android 13 выбор не потерян
        assertEquals(BridgeMode.DESKTOP, BridgeMode.effective(stored, 31))
        assertEquals(BridgeMode.DESKTOP, BridgeMode.effective(stored, 34))
    }
}
