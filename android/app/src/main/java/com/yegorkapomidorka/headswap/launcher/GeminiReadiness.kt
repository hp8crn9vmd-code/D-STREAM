package com.yegorkapomidorka.headswap.launcher

object GeminiReadiness {
    const val GEMINI_PACKAGE = "com.google.android.apps.bard"
    private val googlePackages = setOf(GEMINI_PACKAGE, "com.google.android.googlequicksearchbox")
    enum class Status { GOOGLE_SERVICE_ACTIVE, OTHER_SERVICE_ACTIVE, NOT_OBSERVED, CHECK_FAILED }
    data class Evidence(val status: Status, val geminiLaunchAvailable: Boolean) {
        // Google app identity never proves Gemini, connected apps, or session control.
        val automaticHandoffVerified: Boolean get() = false
    }

    fun evaluate(activePackages: List<String>?, geminiLaunchAvailable: Boolean): Evidence {
        val active = activePackages?.distinct()
        val status = when {
            active == null || active.size > 1 -> Status.CHECK_FAILED
            active.isEmpty() -> Status.NOT_OBSERVED
            active.single() in googlePackages -> Status.GOOGLE_SERVICE_ACTIVE
            else -> Status.OTHER_SERVICE_ACTIVE
        }
        return Evidence(status,geminiLaunchAvailable)
    }
}
