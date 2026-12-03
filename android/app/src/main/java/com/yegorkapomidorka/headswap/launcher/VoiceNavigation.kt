package com.yegorkapomidorka.headswap.launcher

import java.net.URLEncoder

/** Google Maps only; no arbitrary schemes, packages, or default-display fallback. */
internal object VoiceNavigation {
    fun uri(destination: String): String? {
        val value = destination.trim()
        if (value.isEmpty() || value.length > 500 || destination.any { it.isISOControl() }) return null
        return "google.navigation:q=" + URLEncoder.encode(value, "UTF-8")
    }

    /** A route can only target an already ready Maps child of this car session. */
    data class Target(val parent: Int, val leaseParent: Int, val child: Int, val leaseHandle: Int,
                      val mapsReady: Boolean, val connected: Boolean) {
        fun eligible(): Boolean = connected && mapsReady && parent > 0 &&
            leaseParent == parent && leaseHandle > 0 && child > 0 && child != parent
    }
}
