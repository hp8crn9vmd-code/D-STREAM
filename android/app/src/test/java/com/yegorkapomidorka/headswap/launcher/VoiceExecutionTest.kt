package com.yegorkapomidorka.headswap.launcher

import org.junit.Assert.*
import org.junit.Test
import com.yegorkapomidorka.headswap.launcher.VoiceExecution.Outcome
import com.yegorkapomidorka.headswap.launcher.VoiceCommandPolicy.Action

class VoiceExecutionTest {
    private val maps = AppRef(DriveProfile.MAPS_PACKAGE,"Maps")
    private val phone = AppRef("phone.default","Dialer")
    private val contact = VoiceContact.Target(1,"Ahmed","0791234567")
    private val whatsapp = AppRef("com.whatsapp","Main")
    private fun testContext(dialer: AppRef = phone, selected: AppRef? = whatsapp): VoiceCommandPolicy.Context =
        VoiceCommandPolicy.Context(
            DriveProfile.slots(DriveProfile.Selection(listOf(selected,null,null)),
                listOf(maps,dialer,whatsapp),"com.dstream",dialer.pkg,false),
            listOf(VoiceCommandPolicy.App(whatsapp,"WhatsApp"))
        )

    private inner class Fake : VoiceExecution.Port {
        var state = VoiceExecution.Gates(true,true,true)
        var profile: VoiceCommandPolicy.Context = testContext()
        var time = 0L
        var active: Long? = null
        var request: Pair<Long,Action>? = null
        var contactRequest: Triple<Long,String,VoiceExecution.Lookup>? = null
        var confirmedTarget: VoiceContact.Target? = null
        val actions = mutableListOf<Action>()
        val results = mutableListOf<Pair<Long,Outcome>>()
        val trace = mutableListOf<String>()
        var failure = false
        override fun gates() = state
        override fun context(): VoiceCommandPolicy.Context = profile
        override fun now() = time
        override fun lifecycle(effect: OneShotVoice.Effect) { trace.add(effect.javaClass.simpleName) }
        override fun wakeDetector(generation: Long, enabled: Boolean) {
            active = if (enabled) generation else null
            trace.add(if (enabled) "wake-on" else "wake-off")
        }
        override fun confirm(id: Long, action: Action) { request = id to action }
        override fun requestContact(id: Long, name: String, lookup: VoiceExecution.Lookup): Boolean {
            contactRequest = Triple(id,name,lookup)
            return true
        }
        override fun confirmCall(id: Long, contact: VoiceContact.Target): Boolean {
            confirmedTarget = contact
            request = id to Action.Call(contact.name)
            return true
        }
        override fun confirmMessage(id: Long, contact: VoiceContact.Target, app: AppRef, body: String): Boolean {
            confirmedTarget = contact
            request = id to Action.Message(app,contact.name,body)
            return true
        }
        override fun dispatchMessage(contact: VoiceContact.Target, app: AppRef, body: String): Outcome {
            assertEquals(confirmedTarget,contact)
            actions.add(Action.Message(app,contact.name,body))
            return Outcome.DRAFT_SUBMITTED
        }
        override fun dispatchCall(contact: VoiceContact.Target, dialer: AppRef): Outcome {
            assertEquals(confirmedTarget,contact)
            return dispatch(Action.Call(contact.name))
        }
        override fun dispatch(action: Action): Outcome {
            trace.add("dispatch")
            if (failure) error("dispatch failed")
            actions.add(action)
            return Outcome.SUBMITTED
        }
        override fun outcome(id: Long, result: Outcome) { results.add(id to result) }
    }

    @Test fun oneActionAndStaleWakeGenerationCannotRepeat() {
        val p = Fake(); val v = VoiceExecution(p); v.refresh()
        val token = p.active!!
        v.wakeWithCommand(token,"جوجل","افتح الخرائط")
        assertEquals(listOf(Action.Open(maps)),p.actions)
        assertEquals(listOf("wake-on","wake-off","dispatch","wake-on"),p.trace)
        assertEquals(1L to Outcome.SUBMITTED,p.results.single())
        assertNotEquals(token,p.active)
        v.wakeWithCommand(token,"جوجل","افتح الخرائط")
        assertEquals(1,p.actions.size)
        v.wakeWithCommand(p.active!!,"جيمني","ارفع الصوت")
        assertEquals(2,p.actions.size)
    }

    @Test fun captureStopsBeforeDispatchAndOnlyOneRecognitionAccepted() {
        val p = Fake(); val v = VoiceExecution(p); v.refresh()
        v.wake(p.active!!,"Gemini")
        v.command(1,"open WhatsApp")
        v.command(1,"open phone")
        assertEquals(listOf(Action.Open(whatsapp)),p.actions)
        assertTrue(p.trace.indexOf("StopCapture") < p.trace.indexOf("dispatch"))
    }

    @Test fun confirmationIsSingleUseAndCanBeDenied() {
        val p = Fake(); val v = VoiceExecution(p); v.refresh()
        v.wakeWithCommand(p.active!!,"Google","call Ahmed")
        v.contactResolved(p.contactRequest!!.first,VoiceExecution.Lookup.INITIAL,VoiceContact.Result.Found(contact))
        assertEquals(1L to Action.Call("Ahmed"),p.request)
        assertTrue(p.actions.isEmpty())
        v.confirmation(1,false)
        assertEquals(1L to Outcome.CANCELLED,p.results.single())
        v.confirmation(1,true)
        assertTrue(p.actions.isEmpty())
        v.wakeWithCommand(p.active!!,"Google","call Ahmed")
        v.contactResolved(p.contactRequest!!.first,VoiceExecution.Lookup.INITIAL,VoiceContact.Result.Found(contact))
        v.confirmation(2,true)
        v.confirmation(2,true)
        v.contactResolved(2,VoiceExecution.Lookup.RECHECK,VoiceContact.Result.Found(contact))
        v.contactResolved(2,VoiceExecution.Lookup.RECHECK,VoiceContact.Result.Found(contact))
        assertEquals(listOf(Action.Call("Ahmed")),p.actions)
    }

    @Test fun changedDialerOrSelectionInvalidatesConfirmation() {
        val p = Fake(); val v = VoiceExecution(p); v.refresh()
        v.wakeWithCommand(p.active!!,"Google","call Ahmed")
        v.contactResolved(p.contactRequest!!.first,VoiceExecution.Lookup.INITIAL,VoiceContact.Result.Found(contact))
        p.profile = testContext(AppRef("phone.changed","Dialer"))
        v.confirmation(1,true)
        v.contactResolved(1,VoiceExecution.Lookup.RECHECK,VoiceContact.Result.Found(contact))
        assertEquals(1L to Outcome.REJECTED,p.results.last())
        v.wakeWithCommand(p.active!!,"Gemini","WhatsApp Ahmed message Hello")
        v.contactResolved(2,VoiceExecution.Lookup.INITIAL,VoiceContact.Result.Found(contact))
        p.profile = testContext(selected=null)
        v.confirmation(2,true)
        v.contactResolved(2,VoiceExecution.Lookup.RECHECK,VoiceContact.Result.Found(contact))
        assertEquals(2L to Outcome.REJECTED,p.results.last())
        assertTrue(p.actions.isEmpty())
    }

    @Test fun disconnectAndExpiredConfirmationNeverDispatch() {
        val p = Fake(); val v = VoiceExecution(p); v.refresh()
        val token = p.active!!
        v.wakeWithCommand(token,"Google","call Ahmed")
        v.contactResolved(1,VoiceExecution.Lookup.INITIAL,VoiceContact.Result.Found(contact))
        p.state = VoiceExecution.Gates(false,true,true)
        v.confirmation(1,true)
        assertEquals(OneShotVoice.Phase.OFF,v.phase)
        assertEquals(1L to Outcome.CANCELLED,p.results.last())
        p.state = VoiceExecution.Gates(true,true,true)
        v.refresh()
        v.wakeWithCommand(token,"Google","open maps")
        assertTrue(p.actions.isEmpty())
        v.wakeWithCommand(p.active!!,"Google","call Ahmed")
        v.contactResolved(p.contactRequest!!.first,VoiceExecution.Lookup.INITIAL,VoiceContact.Result.Found(contact))
        p.time = OneShotVoice.EXECUTION_TIMEOUT_MS
        v.confirmation(2,true)
        assertEquals(2L to Outcome.CANCELLED,p.results.last())
        assertTrue(p.actions.isEmpty())
    }

    @Test fun unsupportedSpeechAndFailedDispatchCloseSession() {
        val p = Fake(); val v = VoiceExecution(p); v.refresh()
        v.wakeWithCommand(p.active!!,"Google","unknown command")
        assertEquals(1L to Outcome.REJECTED,p.results.last())
        p.failure = true
        v.wakeWithCommand(p.active!!,"Gemini","open maps")
        assertEquals(2L to Outcome.FAILED,p.results.last())
        assertEquals(OneShotVoice.Phase.WAITING_WAKE,v.phase)
        assertTrue(p.actions.isEmpty())
    }
    @Test fun changedNumberAndStaleLookupCannotAuthorizeCall() {
        val p = Fake(); val v = VoiceExecution(p); v.refresh()
        v.wakeWithCommand(p.active!!,"Google","call Ahmed")
        v.confirmation(1,true)
        assertNull(p.confirmedTarget)
        v.contactResolved(1,VoiceExecution.Lookup.RECHECK,VoiceContact.Result.Found(contact))
        assertNull(p.confirmedTarget)
        v.contactResolved(1,VoiceExecution.Lookup.INITIAL,VoiceContact.Result.Found(contact))
        assertEquals(contact,p.confirmedTarget)
        v.confirmation(1,true)
        v.contactResolved(1,VoiceExecution.Lookup.INITIAL,VoiceContact.Result.Found(contact))
        assertTrue(p.actions.isEmpty())
        v.contactResolved(1,VoiceExecution.Lookup.RECHECK,VoiceContact.Result.Found(contact.copy(number="0799999999")))
        assertTrue(p.actions.isEmpty())
        assertEquals(1L to Outcome.REJECTED,p.results.last())
    }
    @Test fun messageConfirmationBindsRecipientAndExactBody() {
        val p = Fake(); val v = VoiceExecution(p); v.refresh()
        val body = "سأصل إلى المطار! A & B"
        v.wakeWithCommand(p.active!!,"Google","WhatsApp Ahmed message " + body)
        v.confirmation(1,true)
        assertTrue(p.actions.isEmpty())
        v.contactResolved(1,VoiceExecution.Lookup.INITIAL,VoiceContact.Result.Found(contact))
        assertEquals(1L to Action.Message(whatsapp,"Ahmed",body),p.request)
        v.confirmation(1,true)
        v.contactResolved(1,VoiceExecution.Lookup.RECHECK,VoiceContact.Result.Found(contact))
        v.contactResolved(1,VoiceExecution.Lookup.RECHECK,VoiceContact.Result.Found(contact))
        assertEquals(listOf(Action.Message(whatsapp,"Ahmed",body)),p.actions)
        assertEquals(1L to Outcome.DRAFT_SUBMITTED,p.results.single())
    }

    @Test fun changedMessageRecipientCannotDispatch() {
        val p = Fake(); val v = VoiceExecution(p); v.refresh()
        v.wakeWithCommand(p.active!!,"Google","WhatsApp Ahmed message Hello")
        v.contactResolved(1,VoiceExecution.Lookup.INITIAL,VoiceContact.Result.Found(contact))
        v.confirmation(1,true)
        v.contactResolved(1,VoiceExecution.Lookup.RECHECK,VoiceContact.Result.Found(contact.copy(contactId=2)))
        assertTrue(p.actions.isEmpty())
        assertEquals(1L to Outcome.REJECTED,p.results.single())
    }
}
