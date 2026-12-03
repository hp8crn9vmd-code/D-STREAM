package com.yegorkapomidorka.headswap.aa

/** The independent display is the only supported bridge mode. Stored legacy keys migrate to it. */
enum class BridgeMode(val key: String) {
    DESKTOP("desktop");

    companion object {
        val DEFAULT = DESKTOP
        const val DESKTOP_MIN_SDK = 33

        @Suppress("UNUSED_PARAMETER")
        fun parse(key: String?): BridgeMode = DESKTOP

        fun desktopSupported(sdk: Int) = sdk >= DESKTOP_MIN_SDK

        // Compatibility callers retain this signature; no fallback transport exists.
        @Suppress("UNUSED_PARAMETER")
        fun effective(stored: BridgeMode, sdk: Int): BridgeMode = DESKTOP

        fun hostReusable(hostMode: BridgeMode, wanted: BridgeMode) = hostMode == wanted
    }
}
