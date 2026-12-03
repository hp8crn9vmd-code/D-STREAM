package com.yegorkapomidorka.headswap.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class StartupPolicyTest {
    @Test fun setupOnlyOnFreshNormalLaunch() {
        for (done in listOf(false, true))
            for (restored in listOf(false, true))
                for (command in listOf(false, true))
                    for (usb in listOf(false, true))
                        assertEquals("done=$done restored=$restored command=$command usb=$usb",
                            !done && !restored && !command && !usb,
                            StartupPolicy.showSetup(done, restored, command, usb))
    }
    @Test fun appPickerNeverInterruptsUsbOrRestoredOrCommandLaunch() {
        for (complete in listOf(false, true))
            for (restored in listOf(false, true))
                for (command in listOf(false, true))
                    for (usb in listOf(false, true))
                        assertEquals(!complete && !restored && !command && !usb,
                            StartupPolicy.showDriveProfile(complete, restored, command, usb))
    }
}
