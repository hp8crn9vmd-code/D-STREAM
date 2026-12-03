package com.yegorkapomidorka.headswap.launcher

import org.junit.Assert.*
import org.junit.Test
import com.yegorkapomidorka.headswap.launcher.OneShotVoice.Effect
import com.yegorkapomidorka.headswap.launcher.OneShotVoice.Phase

class OneShotVoiceTest {
    @Test fun allConnectionConsentPermissionGatesAreRequired() {
        for (connected in listOf(false,true)) for (consent in listOf(false,true)) for (permission in listOf(false,true)) {
            val voice = OneShotVoice()
            val enabled = connected && consent && permission
            assertEquals(if (enabled) listOf(Effect.StartWakeDetector) else emptyList<Effect>(),
                voice.configure(connected,consent,permission))
            assertEquals(if (enabled) Phase.WAITING_WAKE else Phase.OFF, voice.phase)
            assertTrue(voice.configure(connected,consent,permission).isEmpty())
        }
    }

    @Test fun wakeThenExactlyOneCommandThenFreshWake() {
        val voice = OneShotVoice()
        voice.configure(true,true,true)
        assertTrue(voice.command(0,"اتصل بأحمد",100).isEmpty())
        assertTrue(voice.wake("ambient speech",200).isEmpty())
        assertEquals(listOf(Effect.StopWakeDetector,Effect.StartCapture(1)), voice.wake(" جوجل ",300))
        assertTrue(voice.wake("Gemini",400).isEmpty())
        assertEquals(listOf(Effect.StopCapture(1),Effect.Execute(1,"أرسل رسالة لأحمد")),
            voice.command(1," أرسل رسالة لأحمد ",500))
        assertTrue(voice.command(1,"افتح الخرائط",600).isEmpty())
        assertEquals(listOf(Effect.StartWakeDetector), voice.completed(1))
        assertTrue(voice.command(1,"افتح الخرائط",700).isEmpty())
        assertEquals(listOf(Effect.StopWakeDetector,Effect.StartCapture(2)),voice.wake("GEMINI",800))
        assertTrue(voice.command(1,"late callback",850).isEmpty())
        assertEquals(Phase.CAPTURING,voice.phase)
    }

    @Test fun captureAndExecutionTimeoutsCloseInsteadOfContinuing() {
        val voice = OneShotVoice()
        voice.configure(true,true,true)
        voice.wake("دي ستريم",100)
        assertTrue(voice.tick(8099).isEmpty())
        assertEquals(listOf(Effect.StopCapture(1),Effect.StartWakeDetector),voice.tick(8100))
        assertTrue(voice.command(1,"late",8101).isEmpty())
        voice.wake("Google",9000)
        voice.command(2,"Maps",9100)
        assertTrue(voice.tick(29099).isEmpty())
        assertEquals(listOf(Effect.CancelExecution(2),Effect.StartWakeDetector),voice.tick(29100))
        assertTrue(voice.completed(2).isEmpty())
    }

    @Test fun disconnectAndRevocationStopEveryActivePhase() {
        for (phase in listOf(Phase.WAITING_WAKE,Phase.CAPTURING,Phase.EXECUTING)) {
            for (gate in 0..2) {
                val voice = OneShotVoice()
                voice.configure(true,true,true)
                if (phase != Phase.WAITING_WAKE) voice.wake("جيمني",0)
                if (phase == Phase.EXECUTING) voice.command(1,"Maps",1)
                val expected = when (phase) {
                    Phase.WAITING_WAKE -> Effect.StopWakeDetector
                    Phase.CAPTURING -> Effect.StopCapture(1)
                    Phase.EXECUTING -> Effect.CancelExecution(1)
                    else -> error("invalid test")
                }
                assertEquals(listOf(expected),voice.configure(gate!=0,gate!=1,gate!=2))
                assertEquals(Phase.OFF,voice.phase)
                assertTrue(voice.wake("جوجل",2).isEmpty())
                assertTrue(voice.command(1,"late",3).isEmpty())
                assertTrue(voice.completed(1).isEmpty())
                assertEquals(listOf(Effect.StartWakeDetector),voice.configure(true,true,true))
            }
        }
    }

    @Test fun blankRecognitionAndCancellationNeverExecute() {
        val voice = OneShotVoice()
        voice.configure(true,true,true)
        voice.wake("Google",10)
        assertEquals(listOf(Effect.StopCapture(1),Effect.StartWakeDetector),voice.command(1,"  ",11))
        voice.wake("Gemini",20)
        assertTrue(voice.cancel(1).isEmpty())
        assertEquals(listOf(Effect.StopCapture(2),Effect.StartWakeDetector),voice.cancel(2))
        assertTrue(voice.command(2,"Maps",21).isEmpty())
    }

    @Test fun lateRecognitionCannotExecuteEvenWithoutTimerCallback() {
        val voice = OneShotVoice()
        voice.configure(true,true,true)
        voice.wake("جوجل",0)
        assertEquals(listOf(Effect.StopCapture(1),Effect.StartWakeDetector),voice.command(1,"Maps",8000))
        assertEquals(Phase.WAITING_WAKE,voice.phase)
    }
    @Test fun singleUtteranceExecutesWithoutOpeningAnotherCapture() {
        val voice = OneShotVoice()
        voice.configure(true,true,true)
        assertTrue(voice.wakeWithCommand("radio","اتصل بأحمد",100).isEmpty())
        assertEquals(listOf(Effect.StopWakeDetector,Effect.Execute(1,"اتصل بأحمد")),
            voice.wakeWithCommand("جوجل","اتصل بأحمد",101))
        assertTrue(voice.wakeWithCommand("Gemini","Maps",102).isEmpty())
        assertEquals(listOf(Effect.StartWakeDetector),voice.completed(1))
        assertEquals(listOf(Effect.StopWakeDetector,Effect.StartCapture(2)),
            voice.wakeWithCommand("Gemini"," ",103))
    }
}
