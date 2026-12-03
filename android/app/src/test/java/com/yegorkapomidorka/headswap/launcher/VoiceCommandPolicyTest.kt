package com.yegorkapomidorka.headswap.launcher

import org.junit.Assert.*
import org.junit.Test
import com.yegorkapomidorka.headswap.launcher.VoiceCommandPolicy.Action
import com.yegorkapomidorka.headswap.launcher.VoiceCommandPolicy.App
import com.yegorkapomidorka.headswap.launcher.VoiceCommandPolicy.Context
import com.yegorkapomidorka.headswap.launcher.VoiceCommandPolicy.Reason
import com.yegorkapomidorka.headswap.launcher.VoiceCommandPolicy.Result

class VoiceCommandPolicyTest {
    private val maps = AppRef(DriveProfile.MAPS_PACKAGE, "Maps")
    private val phone = AppRef("phone.default", "Dialer")
    private val whatsapp = AppRef("com.whatsapp", "Main")
    private val music = AppRef("music.example", "Main")
    private val other = AppRef("other.example", "Main")
    private val unselected = AppRef("unselected.example", "Main")
    private val catalog = listOf(maps,phone,whatsapp,music,other,unselected)
    private fun ctx(selected: List<AppRef?> = listOf(whatsapp,music,other), installed: List<AppRef> = catalog): Context =
        Context(DriveProfile.slots(DriveProfile.Selection(selected),installed,"com.dstream.app",phone.pkg,false),
            listOf(App(whatsapp,"WhatsApp"),App(music,"Music",true),App(other,"Other"),App(unselected,"Unselected",true)))

    @Test fun navigationPreservesDestinationAndRequiresMaps() {
        assertEquals(Result.Ready(Action.Navigate("مطار الملكة علياء")),
            VoiceCommandPolicy.interpret("ابدأ رحلة إلى مطار الملكة علياء",ctx()))
        assertEquals(Result.Ready(Action.Navigate("Queen Alia Airport")),
            VoiceCommandPolicy.interpret("Navigate to Queen Alia Airport",ctx()))
        assertEquals(Result.Rejected(Reason.NOT_AVAILABLE),
            VoiceCommandPolicy.interpret("خذني إلى المطار",ctx(installed=catalog-maps)))
        assertEquals(Result.Rejected(Reason.MISSING_ARGUMENT),VoiceCommandPolicy.interpret("navigate to",ctx()))
    }

    @Test fun callsRequireConfirmationAndPreserveContact() {
        assertEquals(Result.Ready(Action.Call("أحمد"),true),VoiceCommandPolicy.interpret("اتصل ب أحمد",ctx()))
        assertEquals(Result.Ready(Action.Call("Ahmed Ali"),true),VoiceCommandPolicy.interpret("Call Ahmed Ali",ctx()))
        assertEquals(Result.Rejected(Reason.MISSING_ARGUMENT),VoiceCommandPolicy.interpret("اتصل ب",ctx()))
        assertEquals(Result.Rejected(Reason.NOT_AVAILABLE),VoiceCommandPolicy.interpret("call Ahmed",ctx(installed=catalog-phone)))
    }

    @Test fun messagesRequireRecipientBodyAndSelectedWhatsApp() {
        val raw = "أرسل واتساب ل أحمد نص الرسالة سأصل إلى المطار الساعة 5"
        assertEquals(Result.Ready(Action.Message(whatsapp,"أحمد","سأصل إلى المطار الساعة 5"),true),
            VoiceCommandPolicy.interpret(raw,ctx()))
        assertEquals(Result.Ready(Action.Message(whatsapp,"Ahmed","I LOVE Amman!"),true),
            VoiceCommandPolicy.interpret("WhatsApp Ahmed message I LOVE Amman!",ctx()))
        assertEquals(Result.Rejected(Reason.NOT_SELECTED),VoiceCommandPolicy.interpret(raw,ctx(listOf(null,music,other))))
        assertEquals(Result.Rejected(Reason.MISSING_ARGUMENT),VoiceCommandPolicy.interpret("ارسل واتساب ل أحمد",ctx()))
        assertEquals(Result.Rejected(Reason.MISSING_ARGUMENT),VoiceCommandPolicy.interpret("WhatsApp Ahmed message",ctx()))
    }

    @Test fun openOnlyAvailableSelectedAppsAndFixedRoles() {
        assertEquals(Result.Ready(Action.Open(maps)),VoiceCommandPolicy.interpret("افتح الخرائط",ctx()))
        assertEquals(Result.Ready(Action.Open(phone)),VoiceCommandPolicy.interpret("open phone",ctx()))
        assertEquals(Result.Ready(Action.Open(whatsapp)),VoiceCommandPolicy.interpret("Open WhatsApp",ctx()))
        assertEquals(Result.Ready(Action.Open(other)),VoiceCommandPolicy.interpret("افتح التطبيق الخامس",ctx()))
        assertEquals(Result.Rejected(Reason.NOT_SELECTED),VoiceCommandPolicy.interpret("open Unselected",ctx()))
        assertEquals(Result.Rejected(Reason.NOT_AVAILABLE),VoiceCommandPolicy.interpret("open app 3",ctx(installed=catalog-whatsapp)))
        assertEquals(Result.Rejected(Reason.NOT_AVAILABLE),VoiceCommandPolicy.interpret("open app 3",ctx(listOf(null,music,other))))
    }

    @Test fun musicRequiresVerifiedCapabilityAndUnambiguousSelectedProvider() {
        assertEquals(Result.Ready(Action.SearchMusic(music,"My Song")),VoiceCommandPolicy.interpret("search for song My Song",ctx()))
        assertEquals(Result.Rejected(Reason.NOT_AVAILABLE),VoiceCommandPolicy.interpret("ابحث عن اغنية سلام",ctx(listOf(whatsapp,null,other))))
        val ambiguous=ctx(listOf(whatsapp,music,unselected))
        assertEquals(Result.Rejected(Reason.AMBIGUOUS),VoiceCommandPolicy.interpret("search for song Test",ambiguous))
        assertEquals(Result.Ready(Action.SearchMusic(music,"Test")),VoiceCommandPolicy.interpret("search for song Test",ambiguous.copy(musicPackage=music.pkg)))
    }

    @Test fun unknownCommandsAndInvalidInputFailClosed() {
        assertEquals(Result.Rejected(Reason.UNRECOGNIZED),VoiceCommandPolicy.interpret("مرحبا",ctx()))
        assertEquals(Result.Rejected(Reason.UNRECOGNIZED),VoiceCommandPolicy.interpret("جوجل افتح الخرائط",ctx()))
        assertEquals(Result.Rejected(Reason.MISSING_ARGUMENT),VoiceCommandPolicy.interpret(" ",ctx()))
        assertEquals(Result.Rejected(Reason.INVALID_INPUT),VoiceCommandPolicy.interpret("a".repeat(501),ctx()))
        assertEquals(Result.Rejected(Reason.INVALID_INPUT),VoiceCommandPolicy.interpret("open\nphone",ctx()))
        assertEquals(Result.Ready(Action.Volume(1)),VoiceCommandPolicy.interpret("ارفع الصوت",ctx()))
        assertEquals(Result.Ready(Action.Volume(-1)),VoiceCommandPolicy.interpret("volume down",ctx()))
    }
}
