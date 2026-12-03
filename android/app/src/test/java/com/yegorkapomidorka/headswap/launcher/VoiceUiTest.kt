package com.yegorkapomidorka.headswap.launcher

import org.junit.Assert.*
import org.junit.Test
import com.yegorkapomidorka.headswap.launcher.VoiceUi.Operation

class VoiceUiTest {
    private val ref = AppRef("selected.app","Main")
    private val window = VoiceUi.Window(ref,5,8,12,false)
    private val state = VoiceUi.State(window,true,true,"app")

    private fun context(ui: VoiceUi.State, selected: Boolean = true): VoiceCommandPolicy.Context {
        val slots = DriveProfile.slots(DriveProfile.Selection(listOf(if(selected) ref else null,null,null)),
            listOf(ref),"com.dstream",null,false)
        return VoiceCommandPolicy.Context(slots,listOf(VoiceCommandPolicy.App(ref,"Selected")),ui=ui)
    }

    @Test fun directionalCommandsRequireParkedReadySelectedWindow() {
        assertEquals(VoiceCommandPolicy.Result.Ready(VoiceCommandPolicy.Action.Ui(Operation.UP,state)),
            VoiceCommandPolicy.interpret("تحرك للأعلى",context(state)))
        assertEquals(VoiceCommandPolicy.Result.Ready(VoiceCommandPolicy.Action.Ui(Operation.DOWN,state)),
            VoiceCommandPolicy.interpret("scroll down",context(state)))
        for (blocked in listOf(state.copy(parked=false),state.copy(window=null),state.copy(embedded=false),
            state.copy(window=window.copy(child=0)),state.copy(window=window.copy(lease=-1))))
            assertEquals(VoiceCommandPolicy.Result.Rejected(VoiceCommandPolicy.Reason.NOT_AVAILABLE),
                VoiceCommandPolicy.interpret("up",context(blocked)))
        assertEquals(VoiceCommandPolicy.Result.Rejected(VoiceCommandPolicy.Reason.NOT_SELECTED),
            VoiceCommandPolicy.interpret("up",context(state,false)))
    }

    @Test fun backIsBoundToReadyWindowAndHomeDoesNotRequireAnApp() {
        val moving = state.copy(parked=false)
        assertEquals(VoiceCommandPolicy.Result.Ready(VoiceCommandPolicy.Action.Ui(Operation.BACK,moving)),
            VoiceCommandPolicy.interpret("ارجع",context(moving)))
        val disconnectedWindow = moving.copy(window=null)
        assertEquals(VoiceCommandPolicy.Result.Rejected(VoiceCommandPolicy.Reason.NOT_AVAILABLE),
            VoiceCommandPolicy.interpret("back",context(disconnectedWindow)))
        assertEquals(VoiceCommandPolicy.Result.Ready(VoiceCommandPolicy.Action.Ui(Operation.HOME,disconnectedWindow)),
            VoiceCommandPolicy.interpret("home",context(disconnectedWindow)))
    }

    @Test fun settingsAndCallHistoryRequireParkedState() {
        val parked = VoiceUi.State(parked=true,screen="home")
        assertEquals(VoiceCommandPolicy.Result.Ready(VoiceCommandPolicy.Action.Ui(Operation.SETTINGS,parked)),
            VoiceCommandPolicy.interpret("افتح إعدادات دي ستريم",context(parked)))
        assertEquals(VoiceCommandPolicy.Result.Rejected(VoiceCommandPolicy.Reason.NOT_AVAILABLE),
            VoiceCommandPolicy.interpret("open call history",context(parked.copy(parked=false))))
    }

    @Test fun arbitraryClicksAndKeyCodesAreNotAccepted() {
        for (text in listOf("click 100 200","keycode 66","send enter"))
            assertEquals(VoiceCommandPolicy.Result.Rejected(VoiceCommandPolicy.Reason.UNRECOGNIZED),
                VoiceCommandPolicy.interpret(text,context(state)))
    }
}
