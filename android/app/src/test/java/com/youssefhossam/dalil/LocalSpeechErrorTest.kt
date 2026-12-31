package com.youssefhossam.dalil

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The phone's own answer for «no on-device Arabic» must read as that, not as advice to try the settings.
 * Error 12 is what the owner's phone returned.
 */
class LocalSpeechErrorTest {

    @Test fun error12SaysThePhoneHasNoLocalArabic() {
        val text = LocalSpeech.errorMessage(LocalSpeech.ERROR_LANGUAGE_NOT_SUPPORTED)
        assertTrue(text, text.contains("على الجهاز"))
        assertFalse(text, text.contains("إعدادات"))
    }

    @Test fun error13ReadsTheSameWay() {
        val text = LocalSpeech.errorMessage(LocalSpeech.ERROR_LANGUAGE_UNAVAILABLE)
        assertTrue(text, text.contains("السحاب"))
    }

    @Test fun otherErrorsKeepTheirNumber() {
        val text = LocalSpeech.errorMessage(5)
        assertTrue(text, text.contains("5"))
    }
}
