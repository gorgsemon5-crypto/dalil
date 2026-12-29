package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrainSlotsTest {

    private val apps = listOf("واتساب", "يوتيوب", "فيسبوك")
    private val contacts = listOf("محمد", "احمد", "ساره")
    private val places = listOf("البيت", "المطار")

    @Test fun anAppIsReadFromTheWords() {
        assertEquals("open \"واتساب\"", BrainSlots.resolve("افتح واتساب", "open", apps))
        assertEquals("open \"واتساب\"", BrainSlots.resolve("افتحلي الواتس بسرعة", "open", apps))
    }

    @Test fun aSettingsPanelIsReadInArabic() {
        assertEquals("settings \"wifi\"", BrainSlots.resolve("افتح اعدادات الواي فاي", "settings"))
        assertEquals("settings \"sound\"", BrainSlots.resolve("اعدادات الصوت", "volume_down"))
    }

    @Test fun aContactIsExactNotGuessed() {
        assertEquals("call \"احمد\"", BrainSlots.resolve("اتصل بأحمد", "call", contacts = contacts))
        assertEquals("whatsapp \"ساره\"", BrainSlots.resolve("ابعت واتساب لسارة", "whatsapp", contacts = contacts))
    }

    @Test fun aPlaceWithAPrepositionStillMatches() {
        assertEquals("navigate \"المطار\"", BrainSlots.resolve("وصفلي الطريق للمطار", "navigate", places = places))
    }

    @Test fun numbersAreReadInArabicDigits() {
        assertEquals("alarm 7 30", BrainSlots.resolve("نبهني ٧ و ٣٠", "alarm"))
        assertEquals("timer 1500", BrainSlots.resolve("اعمل مؤقت ٢٥ دقيقة", "timer"))
    }

    @Test fun aFixedCommandNeedsItsAnchorWord() {
        assertEquals("torch on", BrainSlots.resolve("شغل الكشاف", "torch_on"))
        assertNull(BrainSlots.resolve("هستنى ردك", "back"))
    }

    @Test fun anUnknownObjectIsRefusedInsteadOfGuessed() {
        assertNull(BrainSlots.resolve("اتصل بفاطمه", "call", contacts = contacts))
        assertNull(BrainSlots.resolve("افتح تطبيق زوم", "open", apps))
    }

    @Test fun settingsWithoutAPanelBecomesOpenWhenAnAppIsNamed() {
        assertEquals("open \"فيسبوك\"", BrainSlots.resolve("دخلني على الفيسبوك", "settings", apps))
    }

    @Test fun aSuggestionNeedsTheThreshold() {
        val brain = null
        assertNull(BrainSuggest.suggestion(brain, "شغل الكشاف"))
        assertTrue(BrainSuggest.card("torch on", arabic = true).contains("torch on"))
    }

    @Test fun englishObjectsAreUnderstood() {
        assertEquals("call \"ساره\"", BrainSlots.resolve("call sara", "call", contacts = contacts))
        assertEquals("navigate \"البيت\"", BrainSlots.resolve("navigate to home", "navigate", places = places))
    }

    @Test fun ordinaryTalkHasNoAnchor() {
        assertFalse(BrainSlots.anchored("torch_on", "الجو حر النهاردة"))
        assertTrue(BrainSlots.anchored("torch_on", "شغل الكشاف"))
    }
}
