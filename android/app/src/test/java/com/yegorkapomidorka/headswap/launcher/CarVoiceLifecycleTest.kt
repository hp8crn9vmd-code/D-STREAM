package com.yegorkapomidorka.headswap.launcher

import org.junit.Assert.*
import org.junit.Test

class CarVoiceLifecycleTest {
    private val ready = CarVoiceLifecycle.State(5,true,true,true,true,true)
    private class Fake(private val failClose: Boolean = false): CarVoiceLifecycle.Session {
        var starts = 0
        var refreshes = 0
        var closes = 0
        override fun start() { starts++ }
        override fun refresh() { refreshes++ }
        override fun close() { closes++; if(failClose) error("close") }
    }

    @Test fun blockedConditionsNeverCreateSession() {
        var created = 0
        val life = CarVoiceLifecycle { created++; Fake() }
        for (state in listOf(ready.copy(display=0),ready.copy(resumed=false),ready.copy(ownsDisplay=false),
            ready.copy(optedIn=false),ready.copy(permitted=false),ready.copy(micClear=false)))
            life.update(state)
        assertEquals(0,created)
        assertFalse(life.running)
    }

    @Test fun sameDisplayRefreshesAndDisconnectCloses() {
        val sessions = mutableListOf<Fake>()
        val life = CarVoiceLifecycle { Fake().also(sessions::add) }
        life.update(ready)
        life.update(ready)
        assertEquals(1,sessions.size)
        assertEquals(1,sessions[0].starts)
        assertEquals(1,sessions[0].refreshes)
        life.update(ready.copy(ownsDisplay=false))
        assertEquals(1,sessions[0].closes)
        assertFalse(life.running)
        life.update(ready.copy(display=7))
        assertEquals(2,sessions.size)
        life.close()
        life.update(ready)
        assertEquals(1,sessions[1].closes)
        assertEquals(2,sessions.size)
    }

    @Test fun noModelIsNotRetriedOnEveryRefresh() {
        var attempts = 0
        val life = CarVoiceLifecycle { attempts++; null }
        repeat(20) { life.update(ready) }
        assertEquals(1,attempts)
        assertFalse(life.running)
        life.update(ready.copy(optedIn=false))
        life.update(ready)
        assertEquals(2,attempts)
    }

    @Test fun failedCleanupNeverStartsOverlappingSession() {
        var attempts = 0
        val life = CarVoiceLifecycle { attempts++; Fake(failClose=true) }
        life.update(ready)
        life.update(ready.copy(display=6))
        life.update(ready.copy(display=7))
        assertEquals(1,attempts)
        assertFalse(life.running)
    }

    @Test fun permissionAndAudioConflictCloseSession() {
        val sessions = mutableListOf<Fake>()
        val life = CarVoiceLifecycle { Fake().also(sessions::add) }
        life.update(ready)
        life.update(ready.copy(permitted=false))
        assertEquals(1,sessions.single().closes)
        life.update(ready)
        life.update(ready.copy(micClear=false))
        assertEquals(1,sessions[1].closes)
        assertFalse(life.running)
    }
}
