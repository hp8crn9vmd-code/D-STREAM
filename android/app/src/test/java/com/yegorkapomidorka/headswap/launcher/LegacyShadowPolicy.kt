package com.yegorkapomidorka.headswap.launcher

/** Historical decision rule retained only for regression tests. */
object LegacyShadowPolicy {
    fun shadowWanted(metaNavi: Boolean, navPkg: String?, hints: (String) -> Boolean): Boolean =
        metaNavi && navPkg == NavigatorPick.GOOGLE_MAPS && hints(navPkg)
}
