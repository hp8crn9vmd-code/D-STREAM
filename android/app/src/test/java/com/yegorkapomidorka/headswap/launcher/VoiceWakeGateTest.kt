package com.yegorkapomidorka.headswap.launcher

import org.junit.Assert.*
import org.junit.Test
import com.yegorkapomidorka.headswap.launcher.VoiceWakeGate.Name
import com.yegorkapomidorka.headswap.launcher.VoiceWakeGate.Model
import com.yegorkapomidorka.headswap.launcher.VoiceWakeGate.Hit

class VoiceWakeGateTest {
    private val model = Model(Name.entries.toSet(),local=true,validated=true)
    @Test fun onlyValidatedLocalModelCanArm() {
        val g = VoiceWakeGate()
        assertFalse(g.arm(1,model.copy(local=false),100))
        assertFalse(g.arm(1,model.copy(validated=false),100))
        assertFalse(g.arm(1,model.copy(names=emptySet()),100))
        assertFalse(g.arm(0,model,100))
        assertNull(g.accept(1,Hit(Name.GEMINI,1f,100),100))
    }

    @Test fun eachSupportedNameActivatesOnce() {
        val g = VoiceWakeGate()
        for ((index,name) in Name.entries.withIndex()) {
            val token = index.toLong()+1
            assertTrue(g.arm(token,model,100))
            assertEquals(name.canonical,g.accept(token,Hit(name,0.95f,101),102))
            assertNull(g.accept(token,Hit(name,1f,103),103))
        }
    }

    @Test fun rejectsStaleUnknownFutureAndLowConfidenceHits() {
        val g = VoiceWakeGate()
        assertTrue(g.arm(2,model.copy(names=setOf(Name.GOOGLE)),100))
        assertNull(g.accept(1,Hit(Name.GOOGLE,1f,200),200))
        assertNull(g.accept(2,Hit(Name.GEMINI,1f,200),200))
        assertNull(g.accept(2,Hit(Name.GOOGLE,1f,99),200))
        assertNull(g.accept(2,Hit(Name.GOOGLE,1f,201),200))
        assertNull(g.accept(2,Hit(Name.GOOGLE,1f,200),1201))
        for (score in listOf(0.89f,Float.NaN,Float.POSITIVE_INFINITY,1.1f))
            assertNull(g.accept(2,Hit(Name.GOOGLE,score,200),200))
        assertEquals("google",g.accept(2,Hit(Name.GOOGLE,0.9f,200),200))
    }

    @Test fun disarmAndNewGenerationInvalidateOldCallbacks() {
        val g = VoiceWakeGate()
        assertTrue(g.arm(1,model,100))
        g.disarm()
        assertNull(g.accept(1,Hit(Name.D_STREAM,1f,110),110))
        assertTrue(g.arm(2,model,120))
        assertNull(g.accept(1,Hit(Name.D_STREAM,1f,130),130))
        assertEquals("d-stream",g.accept(2,Hit(Name.D_STREAM,1f,130),130))
    }
}
