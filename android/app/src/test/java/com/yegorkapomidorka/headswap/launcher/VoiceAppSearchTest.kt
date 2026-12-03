package com.yegorkapomidorka.headswap.launcher

import java.net.URLDecoder
import org.junit.Assert.*
import org.junit.Test

class VoiceAppSearchTest {
    private val maps = AppRef(DriveProfile.MAPS_PACKAGE,"Maps")
    private val other = AppRef("selected.app","Main")
    private val window = VoiceUi.Window(other,5,8,12,false)
    private val state = VoiceUi.State(window,true,true,"app")
    private fun context(ui: VoiceUi.State, selected: Boolean = true): VoiceCommandPolicy.Context {
        val slots = DriveProfile.slots(DriveProfile.Selection(listOf(if(selected) other else null,null,null)),
            listOf(maps,other),"com.dstream",null,false)
        return VoiceCommandPolicy.Context(slots,listOf(VoiceCommandPolicy.App(other,"Selected")),ui=ui)
    }

    @Test fun currentSelectedAppReceivesExactSearchQuery() {
        assertEquals(VoiceCommandPolicy.Result.Ready(VoiceCommandPolicy.Action.AppSearch(window,"أغنية A & B")),
            VoiceCommandPolicy.interpret("ابحث داخل التطبيق عن أغنية A & B",context(state)))
        assertEquals(VoiceCommandPolicy.Result.Ready(VoiceCommandPolicy.Action.AppSearch(window,"My Song")),
            VoiceCommandPolicy.interpret("search here for My Song",context(state)))
        assertEquals(VoiceCommandPolicy.Result.Rejected(VoiceCommandPolicy.Reason.NOT_SELECTED),
            VoiceCommandPolicy.interpret("search here for My Song",context(state,false)))
    }

    @Test fun requiresParkedAndExactLiveWindow() {
        for (blocked in listOf(state.copy(parked=false),state.copy(embedded=false),state.copy(window=null),
            state.copy(window=window.copy(child=0)),state.copy(window=window.copy(lease=-1))))
            assertEquals(VoiceCommandPolicy.Result.Rejected(VoiceCommandPolicy.Reason.NOT_AVAILABLE),
                VoiceCommandPolicy.interpret("search this app for Test",context(blocked)))
        assertEquals(VoiceCommandPolicy.Result.Rejected(VoiceCommandPolicy.Reason.MISSING_ARGUMENT),
            VoiceCommandPolicy.interpret("search this app for",context(state)))
    }

    @Test fun mapsSearchEncodesQueryAndNeverTreatsItAsAnIntent() {
        val query = "مطعم A & B #? +"
        val uri = VoiceAppSearch.mapsUri(query)!!
        assertTrue(uri.startsWith("geo:0,0?q="))
        assertEquals(query,URLDecoder.decode(uri.substringAfter("q="),"UTF-8"))
        assertFalse(uri.contains("&"))
        assertFalse(uri.contains("#"))
        assertEquals(VoiceAppSearch.Route.MAPS,VoiceAppSearch.route(window.copy(ref=maps,navigator=true)))
        assertEquals(VoiceAppSearch.Route.ANDROID_SEARCH,VoiceAppSearch.route(window))
        assertNull(VoiceAppSearch.mapsUri("a\nb"))
        assertNull(VoiceAppSearch.mapsUri(" "))
        assertNull(VoiceAppSearch.mapsUri("a".repeat(501)))
    }

    @Test fun changedLeaseProducesDifferentAction() {
        val first = VoiceCommandPolicy.interpret("search here for Test",context(state))
        val second = VoiceCommandPolicy.interpret("search here for Test",context(state.copy(window=window.copy(lease=13))))
        assertNotEquals(first,second)
    }
}
