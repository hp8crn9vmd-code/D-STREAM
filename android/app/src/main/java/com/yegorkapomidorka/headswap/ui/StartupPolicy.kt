package com.yegorkapomidorka.headswap.ui

/** Fresh independent setup only: restored, debug and USB launches must not open setup over the session. */
object StartupPolicy {
    fun showSetup(onboardingDone: Boolean, restored: Boolean, command: Boolean, usb: Boolean): Boolean =
        !onboardingDone && !restored && !command && !usb

    fun showDriveProfile(profileComplete: Boolean, restored: Boolean, command: Boolean, usb: Boolean): Boolean =
        !profileComplete && !restored && !command && !usb
}
