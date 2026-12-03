package com.yegorkapomidorka.headswap.launcher

import org.junit.Assert.*
import org.junit.Test

class VoiceRecognitionTest {
    @Test fun acceptsSingleFinalCommandAndPreservesOriginalText() {
        assertEquals("اتصل بأحمد", VoiceRecognition.command(listOf(" اتصل بأحمد "),listOf(0.95f)))
        assertEquals("My Song",VoiceRecognition.command(listOf("My Song"),null))
        assertEquals("Hello",VoiceRecognition.command(listOf("Hello","Hello"),null))
    }

    @Test fun rejectsAmbiguousOrLowConfidenceRecognition() {
        assertNull(VoiceRecognition.command(listOf("call Ahmad","call Muhammad"),listOf(0.8f,0.75f)))
        assertNull(VoiceRecognition.command(listOf("call Ahmad","call Muhammad"),null))
        assertNull(VoiceRecognition.command(listOf("call Ahmad"),listOf(0.3f)))
        assertNull(VoiceRecognition.command(listOf("call Ahmad","call Muhammad"),listOf(0.9f,-1f)))
        assertEquals("call Ahmad",VoiceRecognition.command(listOf("call Ahmad","call Muhammad"),listOf(0.95f,0.4f)))
    }

    @Test fun rejectsInvalidFinalPayload() {
        assertNull(VoiceRecognition.command(emptyList(),null))
        for (value in listOf("", " ", "a".repeat(501), "command\n", "x\u0000y"))
            assertNull(VoiceRecognition.command(listOf(value),null))
    }
}
