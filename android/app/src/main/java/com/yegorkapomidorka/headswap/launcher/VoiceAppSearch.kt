package com.yegorkapomidorka.headswap.launcher

import java.net.URLEncoder

/** Search the currently visible selected app only, without interpreting speech as a URI. */
object VoiceAppSearch {
    enum class Route { MAPS, ANDROID_SEARCH }
    fun route(window: VoiceUi.Window): Route =
        if (window.ref.pkg == DriveProfile.MAPS_PACKAGE) Route.MAPS else Route.ANDROID_SEARCH

    fun valid(query: String): Boolean =
        query.isNotBlank() && query.length <= 500 && query.none { it.isISOControl() }

    fun mapsUri(query: String): String? = if (valid(query))
        "geo:0,0?q=" + URLEncoder.encode(query, "UTF-8").replace("+", "%20") else null

    fun eligible(state: VoiceUi.State): Boolean =
        state.parked && state.embedded && state.window?.valid() == true
}
