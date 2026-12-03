package com.yegorkapomidorka.headswap.link.car

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyBoxScreenTest {
    private fun screen(
        mode: WlMode, stage: WlStage = WlStage.OFF, choosing: Boolean = false, device: Boolean = false,
        net: Boolean = false, bt: Boolean = false, hotspot: Boolean = false, flashed: Boolean = false,
    ) = LegacyWlScreenLogic.screen(mode, choosing, stage, device, net, bt, hotspot, flashed)

    @Test
    fun chooseWhenNoModeOrChanging() {
        assertEquals(LegacyWlKind.CHOOSE, screen(WlMode.NONE).kind)
        assertEquals(LegacyWlKind.CHOOSE, screen(WlMode.P2P, choosing = true, device = true).kind)
    }

    @Test
    fun p2pFlow() {
        assertEquals(LegacyWlMain.PICK_CAR, screen(WlMode.P2P).main)
        val ready = screen(WlMode.P2P, device = true)
        assertEquals(LegacyWlKind.READY, ready.kind)
        assertEquals(LegacyWlMain.WAIT_WIFI, ready.main)
        val wait = screen(WlMode.P2P, WlStage.WAIT, device = true, bt = true)
        assertEquals(LegacyWlTitle.WAITING_CAR, wait.title)
        assertEquals(
            listOf(LegacyWlStep.BT_CAR to LegacyWlStepState.DONE, LegacyWlStep.WIFI_DIRECT to LegacyWlStepState.ACTIVE, LegacyWlStep.CAR_LIVE to LegacyWlStepState.WAIT),
            wait.steps,
        )
        assertTrue(wait.stop)
        val up = screen(WlMode.P2P, WlStage.UP, device = true)
        assertEquals(LegacyWlTitle.CONNECTED, up.title)
        assertEquals(LegacyWlDot.OK, up.dot)
        assertEquals(LegacyWlStepState.WAIT, up.steps[0].second)      // BT не отвечал: ступенька ждёт, сессия от этого не страдает
        assertEquals(LegacyWlStepState.DONE, up.steps[2].second)
    }

    @Test
    fun carWifiNeedsNetThenWaits() {
        assertEquals(LegacyWlMain.SAVE_NET, screen(WlMode.CAR_WIFI).main)
        assertEquals(LegacyWlKind.READY, screen(WlMode.CAR_WIFI, net = true).kind)
        val link = screen(WlMode.CAR_WIFI, WlStage.LINK, net = true)
        assertEquals(listOf(LegacyWlStep.JOIN_CAR_WIFI to LegacyWlStepState.DONE, LegacyWlStep.CAR_LIVE to LegacyWlStepState.WAIT), link.steps)
        assertTrue(link.deviceRow)
    }

    @Test
    fun hotspotShowsOffUntilSessionUp() {
        assertEquals(LegacyWlKind.SETUP, screen(WlMode.HOTSPOT).kind)
        assertEquals(LegacyWlMain.WAIT_WIFI, screen(WlMode.HOTSPOT).main)
        val off = screen(WlMode.HOTSPOT, WlStage.WAIT)
        assertEquals(LegacyWlTitle.HOTSPOT_OFF, off.title)
        assertEquals(LegacyWlDot.WARN, off.dot)
        assertEquals(LegacyWlStepState.ERROR, off.steps[0].second)
        assertEquals(LegacyWlMain.HOTSPOT_ON, off.main)
        assertTrue(off.stop)
        val on = screen(WlMode.HOTSPOT, WlStage.WAIT, hotspot = true)
        assertEquals(LegacyWlTitle.WAITING_CAR, on.title)
        assertEquals(LegacyWlStepState.ACTIVE, on.steps[1].second)
        assertFalse(on.deviceRow)
        // сессия идёт - точка по определению включена, даже если определить не вышло
        assertEquals(LegacyWlTitle.CONNECTED, screen(WlMode.HOTSPOT, WlStage.UP).title)
    }

    @Test
    fun boxFlow() {
        assertEquals(LegacyWlMain.PICK_BOX, screen(WlMode.BOX, flashed = true).main)
        val idle = screen(WlMode.BOX, device = true)
        assertEquals(LegacyWlKind.BOX_WAIT, idle.kind)
        assertFalse(idle.stop)
        assertEquals(LegacyWlMain.CONNECT_BOX, idle.main)      // без оглядки на Bluetooth: у бокса нет звуковых профилей
        assertEquals(LegacyWlMain.CONNECT_BOX, screen(WlMode.BOX, device = true, bt = true).main)
        val wait = screen(WlMode.BOX, WlStage.WAIT, device = true, bt = true)
        assertEquals(LegacyWlMain.NONE, wait.main)
        assertTrue(wait.stop)
        val link = screen(WlMode.BOX, WlStage.LINK, device = true)
        assertEquals(LegacyWlTitle.CONNECTING, link.title)
        assertEquals(LegacyWlStepState.ACTIVE, link.steps[2].second)
        assertEquals(LegacyWlTitle.CONNECTED, screen(WlMode.BOX, WlStage.UP, device = true).title)
        val stuck = screen(WlMode.BOX, WlStage.NO_LINK, device = true)
        assertEquals(LegacyWlTitle.NO_BOX_WIFI, stuck.title)
        assertEquals(LegacyWlStepState.ERROR, stuck.steps[1].second)
        assertEquals(LegacyWlMain.OPEN_WIFI, stuck.main)
        assertTrue(stuck.stop)
    }

    @Test
    fun boxRowsAbc() {
        // А: не прошит, бокс не выбран
        val a = screen(WlMode.BOX)
        assertEquals(LegacyWlKind.SETUP, a.kind)
        assertEquals(LegacyWlMain.FLASH_BOX, a.main)
        assertEquals(LegacyWlSecondary.ALREADY_FLASHED, a.secondary)
        assertFalse(a.flashedRow)
        // Б: прошит, не выбран
        val b = screen(WlMode.BOX, flashed = true)
        assertEquals(LegacyWlKind.SETUP, b.kind)
        assertEquals(LegacyWlMain.PICK_BOX, b.main)
        assertEquals(LegacyWlSecondary.RESTORE_STOCK, b.secondary)
        assertTrue(b.flashedRow)
        // В: выбран, как раньше, без обводной кнопки и строки «прошит»
        for (f in listOf(false, true)) {
            val c = screen(WlMode.BOX, device = true, flashed = f)
            assertEquals(LegacyWlKind.BOX_WAIT, c.kind)
            assertEquals(LegacyWlSecondary.NONE, c.secondary)
            assertFalse(c.flashedRow)
        }
        // прошитость важна только в режиме BOX
        assertEquals(LegacyWlSecondary.NONE, screen(WlMode.P2P, flashed = true).secondary)
        assertEquals(LegacyWlMain.PICK_CAR, screen(WlMode.P2P, flashed = true).main)
    }

    @Test
    fun btAskedOnlyWhereShown() {
        assertTrue(LegacyWlScreenLogic.needsBt(WlMode.P2P, true, WlStage.WAIT))
        assertFalse(LegacyWlScreenLogic.needsBt(WlMode.P2P, true, WlStage.OFF))
        assertFalse(LegacyWlScreenLogic.needsBt(WlMode.BOX, true, WlStage.OFF))
        assertFalse(LegacyWlScreenLogic.needsBt(WlMode.BOX, true, WlStage.WAIT))
        assertFalse(LegacyWlScreenLogic.needsBt(WlMode.HOTSPOT, true, WlStage.WAIT))
    }
}
