package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouterSuggestTest {

    private fun route(intent: String, confidence: Double): (String) -> FastRouter.Route? =
        { FastRouter.Route(intent, confidence) }

    @Test fun aConfidentWholeCommandIsOffered() {
        val s = RouterSuggest.suggestion(route("torch on", 0.93), "شغل الكشاف")
        assertEquals("torch on", s)
    }

    @Test fun anUnsureModelOffersNothing() {
        assertNull(RouterSuggest.suggestion(route("torch on", 0.79), "شغل الكشاف"))
        assertNull(RouterSuggest.suggestion(route("torch on", 0.5), "شغل الكشاف"))
    }

    @Test fun unknownIsNeverASuggestion() {
        assertNull(RouterSuggest.suggestion(route("unknown", 0.99), "الجو حر النهاردة"))
    }

    @Test fun aMissingModelChangesNothing() {
        assertNull(RouterSuggest.suggestion(null, "شغل الكشاف"))
    }

    @Test fun theObjectIsReadFromTheWordsForAnInstalledApp() {
        val s = RouterSuggest.suggestion(
            route("open \"يوتيوب\"", 0.9), "افتح واتساب", apps = listOf("واتساب", "يوتيوب"),
        )
        assertEquals("open \"واتساب\"", s)
    }

    @Test fun aSettingsPanelIsReadFromTheWords() {
        val s = RouterSuggest.suggestion(route("open \"الاعدادات\"", 0.9), "افتح اعدادات الواي فاي")
        assertEquals("settings \"wifi\"", s)
    }

    @Test fun aCommandWithNoObjectIsLeftAlone() {
        assertEquals("volume mute", RouterSuggest.repair("volume mute", "اقفل الصوت خالص"))
    }

    @Test fun theCardSaysWhatWillRun() {
        assertTrue(RouterSuggest.card("torch on", arabic = true).contains("torch on"))
    }
}
