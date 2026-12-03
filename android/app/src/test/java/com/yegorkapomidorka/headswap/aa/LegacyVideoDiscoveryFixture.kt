package com.yegorkapomidorka.headswap.aa

// Legacy service-discovery regression extension, JVM tests only.
/** Опции SDR для AA этой геометрии; densityOverride - ручной DPI интерфейса AA (AaDensity.AUTO = density режима). */
fun VideoGeometry.sdOptions(fullAudio: Boolean, densityOverride: Int = AaDensity.AUTO, carMake: String? = null, marginsAtBottom: Boolean = false) = AapSdOptions(
    resolution = aaResolution, density = densityFor(densityOverride), marginW = marginW, marginH = marginH, fullAudio = fullAudio,
    carMake = carMake, marginsAtBottom = marginsAtBottom,
)

