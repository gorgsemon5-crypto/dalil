package com.youssefhossam.dalil

import com.youssefhossam.dalil.ElementMatcher.Element
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The matcher is the part that saves a model call, so it is tested on the wording people really use. */
class ElementMatcherTest {

    private fun el(id: Int, text: String, desc: String = "", cls: String = "android.widget.Button") =
        Element(id, text = text, desc = desc, className = cls)

    @Test
    fun arabicIsFoldedToOneForm() {
        assertEquals(ElementMatcher.normalize("إرسال"), ElementMatcher.normalize("ارسال"))
        assertEquals(ElementMatcher.normalize("مُحَمَّد"), ElementMatcher.normalize("محمد"))
        assertEquals(ElementMatcher.normalize("على"), ElementMatcher.normalize("علي"))
        assertEquals(ElementMatcher.normalize("رسالة"), ElementMatcher.normalize("رساله"))
        assertEquals(ElementMatcher.normalize("محمـــد"), ElementMatcher.normalize("محمد"))
        assertEquals("123", ElementMatcher.normalize("١٢٣"))
    }

    @Test
    fun theExactLabelWins() {
        val screen = listOf(el(1, "إرسال"), el(2, "إرسال للكل"), el(3, "رجوع"))
        val result = ElementMatcher.best("إرسال", screen)
        assertEquals(1, result.element?.id)
        assertFalse(result.ambiguous)
    }

    @Test
    fun aSynonymFindsTheEnglishButton() {
        val screen = listOf(el(1, "Send"), el(2, "Cancel"))
        assertEquals(1, ElementMatcher.best("ابعت", screen).element?.id)
        assertEquals(1, ElementMatcher.best("إرسال", screen).element?.id)
    }

    @Test
    fun anEnglishWordFindsTheArabicButton() {
        val screen = listOf(el(1, "إرسال"), el(2, "إلغاء"))
        assertEquals(1, ElementMatcher.best("send", screen).element?.id)
        assertEquals(2, ElementMatcher.best("cancel", screen).element?.id)
    }

    @Test
    fun aShortenedNameStillFindsTheContact() {
        val screen = listOf(el(1, "محمد أحمد"), el(2, "منى"))
        assertEquals(1, ElementMatcher.best("محمد", screen).element?.id)
        assertEquals(2, ElementMatcher.best("مني", screen).element?.id)
    }

    @Test
    fun theDescriptionIsUsedWhenTheLabelIsEmpty() {
        val screen = listOf(Element(7, text = "", desc = "إرسال", className = "android.widget.ImageButton"))
        assertEquals(7, ElementMatcher.best("send", screen).element?.id)
    }

    @Test
    fun nothingOnScreenMeansNoMatch() {
        val screen = listOf(el(1, "رجوع"), el(2, "إلغاء"))
        assertNull(ElementMatcher.best("إرسال", screen).element)
        assertNull(ElementMatcher.best("", screen).element)
    }

    @Test
    fun twoNearlyIdenticalButtonsAreFlaggedInsteadOfGuessed() {
        val screen = listOf(el(1, "إرسال"), el(2, "إرسال"))
        assertTrue(ElementMatcher.best("إرسال", screen).ambiguous)
    }

    @Test
    fun aClearWinnerIsNotFlagged() {
        val screen = listOf(el(1, "إرسال"), el(2, "رجوع"))
        val result = ElementMatcher.best("إرسال", screen)
        assertFalse(result.ambiguous)
        assertEquals(1, result.element?.id)
    }

    @Test
    fun aButtonClassBreaksTheTieInFavourOfTheRealControl() {
        val screen = listOf(el(1, "إرسال", cls = "android.widget.TextView"), el(2, "إرسال", cls = "android.widget.Button"))
        assertEquals(2, ElementMatcher.best("إرسال", screen).element?.id)
    }

    @Test
    fun aWholeSentenceStillFindsItsButton() {
        val screen = listOf(el(1, "إرسال"), el(2, "رجوع"))
        assertEquals(1, ElementMatcher.best("دوس على إرسال", screen).element?.id)
    }
}
