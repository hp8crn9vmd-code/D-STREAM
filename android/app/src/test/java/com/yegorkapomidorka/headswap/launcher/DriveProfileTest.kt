package com.yegorkapomidorka.headswap.launcher

import org.junit.Assert.*
import org.junit.Test

class DriveProfileTest {
    private val own = "com.dstream.app"
    private val phone = AppRef("phone.default", "Dialer")
    private val maps = AppRef(DriveProfile.MAPS_PACKAGE, "Maps")
    private val a = AppRef("app.a", "Main")
    private val b = AppRef("app.b", "Main")
    private val c = AppRef("app.c", "Main")
    private val catalog = listOf(maps, phone, a, b, c)

    @Test fun fixedRolesAndThreeCustomSlotsInExactOrder() {
        val slots = DriveProfile.slots(DriveProfile.Selection(listOf(a,b,c)), catalog, own, phone.pkg, true)
        assertEquals(DriveProfile.Role.entries.toList(), slots.map { it.role })
        assertEquals(listOf(maps, phone, a,b,c,null), slots.map { it.ref })
        assertTrue(slots.all { it.availability == DriveProfile.Availability.AVAILABLE })
    }

    @Test fun noSilentReplacementWhenAppIsMissing() {
        val selection = DriveProfile.Selection(listOf(a,null,c))
        val slots = DriveProfile.slots(selection, listOf(phone,b,c), own, phone.pkg, false)
        assertEquals(DriveProfile.Availability.NOT_INSTALLED, slots[0].availability)
        assertEquals(a, slots[2].ref)
        assertEquals(DriveProfile.Availability.NOT_INSTALLED, slots[2].availability)
        assertEquals(DriveProfile.Availability.NOT_SELECTED, slots[3].availability)
        assertEquals(DriveProfile.Availability.NOT_CONFIGURED, slots.last().availability)
    }

    @Test fun excludesReservedAndDuplicatePackagesEvenDifferentActivities() {
        val selection = DriveProfile.Selection(listOf(a, AppRef(a.pkg,"Other"), maps))
        assertEquals(listOf(a,null,null), DriveProfile.normalize(selection, own, phone.pkg).custom)
        for (reserved in listOf(phone, maps, AppRef(own,"Main")) +
            DriveProfile.assistantPackages.map { AppRef(it,"Main") }) {
            assertNull(DriveProfile.choose(DriveProfile.Selection(), 0, reserved,
                (catalog + reserved).toSet(), own, phone.pkg))
        }
    }

    @Test fun selectionRequiresInstalledComponentAndValidSlot() {
        val empty = DriveProfile.Selection()
        assertNull(DriveProfile.choose(empty, 3, a, catalog.toSet(), own, phone.pkg))
        assertNull(DriveProfile.choose(empty, 0, AppRef("missing","Main"), catalog.toSet(), own, phone.pkg))
        val selected = DriveProfile.choose(empty, 1, b, catalog.toSet(), own, phone.pkg)!!
        assertEquals(listOf(null,b,null), selected.custom)
        assertEquals(empty, DriveProfile.choose(selected, 1, null, catalog.toSet(), own, phone.pkg))
    }

    @Test fun serializationKeepsEmptySlotsAndOrder() {
        val selection = DriveProfile.Selection(listOf(null,b,null))
        assertEquals(selection, DriveProfile.decode(DriveProfile.encode(selection)))
        assertEquals(DriveProfile.Selection(), DriveProfile.decode(null))
        assertEquals(listOf(null,b,null), DriveProfile.decode("bad\n"+b.key+"\ninvalid\n"+c.key).custom)
    }
    @Test fun assistantNeverBecomesASixthVisibleApp() {
        for (ready in listOf(false, true)) {
            val slots = DriveProfile.slots(DriveProfile.Selection(listOf(a,b,c)), catalog, own, phone.pkg, ready)
            val visible = DriveProfile.visibleApps(slots)
            assertEquals(5, visible.size)
            assertEquals(DriveProfile.Role.entries.take(5), visible.map { it.role })
            assertFalse(visible.any { it.role == DriveProfile.Role.GEMINI })
            assertEquals(DriveProfile.Role.GEMINI, DriveProfile.voiceSlot(slots)?.role)
        }
    }
}
