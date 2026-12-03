package com.yegorkapomidorka.headswap.aa

import org.junit.Assert.assertEquals
import org.junit.Test

class SharedMediaInputTest {
    @Test fun touchIdentifiersPreserveExistingBridgeContract() {
        assertEquals(listOf(0, 1, 2, 5, 6), with(SharedMediaInput) {
            listOf(TOUCH_DOWN, TOUCH_UP, TOUCH_MOVE, TOUCH_POINTER_DOWN, TOUCH_POINTER_UP)
        })
    }

    @Test fun mediaIdentifiersPreserveExistingBridgeContract() {
        assertEquals(4, SharedMediaInput.CH_AUDIO_SPEECH)
        assertEquals(6, SharedMediaInput.CH_AUDIO_MEDIA)
        assertEquals(9, SharedMediaInput.CH_MEDIA_PLAYBACK)
        assertEquals(10, SharedMediaInput.CH_NAVIGATION)
    }

    @Test fun diagnosticLabelsMatchBaseline() {
        for (channel in -1..12) {
            assertEquals(AapMessages.channelName(channel), SharedMediaInput.channelName(channel))
        }
    }
}
