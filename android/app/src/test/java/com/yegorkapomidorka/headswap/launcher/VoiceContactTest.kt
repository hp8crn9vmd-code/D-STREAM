package com.yegorkapomidorka.headswap.launcher

import org.junit.Assert.*
import org.junit.Test
import com.yegorkapomidorka.headswap.launcher.VoiceContact.Row
import com.yegorkapomidorka.headswap.launcher.VoiceContact.Target
import com.yegorkapomidorka.headswap.launcher.VoiceContact.Result
import com.yegorkapomidorka.headswap.launcher.VoiceContact.Failure

class VoiceContactTest {
    private val ahmed = Row(1,"أحمد علي","+962 79 123 4567")

    @Test fun exactArabicAndEnglishNamesPreserveIdentity() {
        assertEquals(Result.Found(Target(1,"أحمد علي","+962791234567")),
            VoiceContact.resolve("أَحمد  علي",listOf(ahmed),true))
        assertEquals(Result.Found(Target(2,"Ahmed Ali","0791234567")),
            VoiceContact.resolve(" ahmed ALI ",listOf(Row(2,"Ahmed Ali","0791234567")),true))
        assertEquals(Result.Rejected(Failure.MISSING),VoiceContact.resolve("أحمد",listOf(ahmed),true))
    }

    @Test fun identicalContactRowsDeduplicateButDifferentContactsDoNot() {
        assertEquals(Result.Found(Target(1,"أحمد علي","+962791234567")),
            VoiceContact.resolve(ahmed.name,listOf(ahmed,ahmed.copy(number="+962791234567")),true))
        assertEquals(Result.Rejected(Failure.AMBIGUOUS),
            VoiceContact.resolve(ahmed.name,listOf(ahmed,ahmed.copy(contactId=2)),true))
    }

    @Test fun multipleNumbersRequireExplicitDisambiguation() {
        assertEquals(Result.Rejected(Failure.AMBIGUOUS),
            VoiceContact.resolve(ahmed.name,listOf(ahmed,ahmed.copy(number="0799999999")),true))
        assertEquals(Result.Rejected(Failure.INVALID),
            VoiceContact.resolve(ahmed.name,listOf(ahmed,ahmed.copy(number="*123#")),true))
    }

    @Test fun incompleteAndMalformedLookupCannotAuthorizeCalls() {
        assertEquals(Result.Rejected(Failure.INCOMPLETE),VoiceContact.resolve(ahmed.name,listOf(ahmed),false))
        assertEquals(Result.Rejected(Failure.INVALID),VoiceContact.resolve("",listOf(ahmed),true))
        assertEquals(Result.Rejected(Failure.INVALID),VoiceContact.resolve(ahmed.name,listOf(ahmed.copy(contactId=0)),true))
        assertEquals(Result.Rejected(Failure.INVALID),VoiceContact.resolve("x\ny",listOf(ahmed),true))
    }

    @Test fun supportsArabicDigitsAndRejectsDialSequences() {
        assertEquals("+962791234567",VoiceContact.numberKey("+٩٦٢ ٧٩ ١٢٣٤٥٦٧"))
        assertEquals("0791234567",VoiceContact.numberKey("۰۷۹۱۲۳۴۵۶۷"))
        for (value in listOf("*123#","112","tel:0791234567","0791234567,123","0791234567;123",
                "0791234567#","++962791234567","1234567890123456","0791234567\n"))
            assertNull(value,VoiceContact.numberKey(value))
    }
}
