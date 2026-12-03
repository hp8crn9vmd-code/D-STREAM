package com.yegorkapomidorka.headswap.launcher

import org.junit.Assert.*
import org.junit.Test
import com.yegorkapomidorka.headswap.launcher.VoiceMedia.Operation

class VoiceMediaTest {
    private val player = AppRef("music.example","Main")
    private val second = AppRef("second.example","Main")
    private val maps = AppRef(DriveProfile.MAPS_PACKAGE,"Maps")
    private val phone = AppRef("phone.example","Dialer")
    private val session = VoiceMedia.Session(player.pkg,1,setOf(Operation.SEARCH,Operation.PLAY))

    @Test fun uniqueSessionMustAdvertiseRequestedOperation() {
        assertEquals(session,VoiceMedia.select(listOf(session),player.pkg,Operation.SEARCH))
        assertNull(VoiceMedia.select(listOf(session),player.pkg,Operation.PAUSE))
        assertNull(VoiceMedia.select(listOf(session),second.pkg,Operation.PLAY))
        assertEquals(session,VoiceMedia.select(listOf(session,session),player.pkg,Operation.PLAY))
        assertNull(VoiceMedia.select(listOf(session,session.copy(token=2)),player.pkg,Operation.PLAY))
    }

    @Test fun queryIsBoundedAndPreserved() {
        assertTrue(VoiceMedia.validQuery("أغنية جميلة A & B"))
        for (query in listOf("", " ", "a".repeat(501), "a\nb"))
            assertFalse(VoiceMedia.validQuery(query))
    }

    private fun context(preferred: String? = null, both: Boolean = false): VoiceCommandPolicy.Context {
        val selection = DriveProfile.Selection(listOf(player,if (both) second else null,null))
        val slots = DriveProfile.slots(selection,listOf(maps,phone,player,second),"com.dstream",phone.pkg,false)
        return VoiceCommandPolicy.Context(slots,listOf(
            VoiceCommandPolicy.App(player,"Music",mediaOperations=setOf(Operation.SEARCH,Operation.PLAY,Operation.NEXT)),
            VoiceCommandPolicy.App(second,"Second",mediaOperations=setOf(Operation.PLAY))
        ),preferred)
    }

    @Test fun playbackUsesOnlySelectedCapablePlayer() {
        assertEquals(VoiceCommandPolicy.Result.Ready(VoiceCommandPolicy.Action.Media(player,Operation.PLAY)),
            VoiceCommandPolicy.interpret("شغّل الموسيقى",context()))
        assertEquals(VoiceCommandPolicy.Result.Ready(VoiceCommandPolicy.Action.Media(player,Operation.NEXT)),
            VoiceCommandPolicy.interpret("next song",context()))
        assertEquals(VoiceCommandPolicy.Result.Rejected(VoiceCommandPolicy.Reason.NOT_AVAILABLE),
            VoiceCommandPolicy.interpret("pause music",context()))
        assertEquals(VoiceCommandPolicy.Result.Rejected(VoiceCommandPolicy.Reason.AMBIGUOUS),
            VoiceCommandPolicy.interpret("play music",context(both=true)))
        assertEquals(VoiceCommandPolicy.Result.Ready(VoiceCommandPolicy.Action.Media(second,Operation.PLAY)),
            VoiceCommandPolicy.interpret("play music",context(second.pkg,true)))
    }

    @Test fun liveSearchCapabilitySupportsOriginalSongName() {
        assertEquals(VoiceCommandPolicy.Result.Ready(VoiceCommandPolicy.Action.SearchMusic(player,"My Song")),
            VoiceCommandPolicy.interpret("search for song My Song",context()))
    }
}
