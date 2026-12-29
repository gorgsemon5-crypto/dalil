package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The wiring audit as tests: for each capability, the words the user actually says are followed all the
 * way to the command the executor answers. A capability whose sentence does not reach a verb, or whose
 * verb the executor never learned, is "not working" even when all of its code is there, and this is what
 * catches that.
 *
 * What a JVM test cannot cover is the phone itself (a real fix, a real notification action, a real torch),
 * so those are listed in the report as needing the device, not claimed here.
 */
class WiringTest {

    private fun verbOf(line: String): String? = Grammar.parse(line)?.verb

    // ---- the sentences, one per capability ----

    @Test fun whereAmIGetsTheWhereVerb() {
        assertEquals("where", verbOf("where"))
        assertTrue("where", "where" in Executor.VERBS)
    }

    @Test fun mediaControlGetsTheMediaVerb() {
        assertEquals("media", verbOf("media play"))
        assertEquals("media", verbOf("media next"))
        assertTrue("media", "media" in Executor.VERBS)
    }

    @Test fun readingAndReplyingToNotificationsHasVerbs() {
        assertEquals("notif_list", verbOf("notif_list"))
        assertEquals("notif_reply", verbOf("notif_reply \"تمام يا باشا\""))
        assertTrue("notif_list", "notif_list" in Executor.VERBS)
        assertTrue("notif_reply", "notif_reply" in Executor.VERBS)
    }

    @Test fun askingForAContactHasAVerb() {
        assertEquals("contact", verbOf("contact \"ماما\""))
        assertTrue("contact", "contact" in Executor.VERBS)
    }

    @Test fun theTorchWordIsUnderstood() {
        assertEquals(true, Torch.intent("شغل الكشاف"))
        assertEquals(false, Torch.intent("اقفل الكشاف"))
        assertEquals("torch", verbOf("torch"))
    }

    // ---- a name becomes a number, or an honest question ----

    private val phone = listOf(
        "ماما ❤" to "+20 100 111 2222",
        "محمد أحمد" to "+20 100 333 4444",
        "أحمد محمد" to "+20 100 555 6666",
    )

    @Test fun aNumberSaidOutLoudIsUsedAsItIs() {
        val pick = PhoneTarget.pick("0100 777 8888", phone)
        assertTrue(pick is PhoneTarget.Pick.Number)
        assertEquals("01007778888", (pick as PhoneTarget.Pick.Number).digits)
    }

    @Test fun aNameFindsTheNumberThePhoneAlreadyHas() {
        val pick = PhoneTarget.pick("ماما", phone) as PhoneTarget.Pick.Contact
        assertEquals("ماما ❤", pick.name)
        assertEquals("+201001112222", pick.digits)
    }

    @Test fun twoPeopleWithTheSameNameAreNotGuessed() {
        val twins = listOf("محمد" to "111", "محمد" to "222")
        assertTrue(PhoneTarget.pick("محمد", twins) is PhoneTarget.Pick.Many)
    }

    @Test fun anUnknownNameSaysSo() {
        assertTrue(PhoneTarget.pick("سامي", phone) is PhoneTarget.Pick.None)
    }

    // ---- the phrases that never reach the model ----

    @Test fun aWatchPhraseBecomesAWatch() {
        val watch = SmartWatches.parse("قوللي لما محمد يبعت", 1_767_225_600_000L)
        assertNotNull(watch)
        assertTrue(watch!!.phrase, watch.phrase.contains("محمد"))
    }

    @Test fun aPlacePhraseBecomesAPlace() {
        assertNotNull(PlacePhrases.parse("سجّل المكان ده اسمه البيت"))
        assertNotNull(PlacePhrases.parse("لما أوصل البيت شغّل الكشاف"))
    }

    @Test fun studyPhraseStartsAndStopsASession() {
        assertEquals(25, StudyMode.parse("ذاكرة ٢٥ دقيقة"))
        assertTrue(StudyMode.isStop("خلص المذاكرة"))
        assertNull(StudyMode.parse("عايز آكل حاجة"))
    }

    @Test fun visualMemoryIsAskedWithItsOwnWords() {
        assertNotNull(VisualMemory.query("فاكر حاجة عن الفاتورة"))
        assertNull(VisualMemory.query("افتح واتساب"))
    }

    @Test fun explainingTheScreenIsRecognised() {
        assertTrue(ScreenText.isScreenRequest("اشرح ده"))
        assertTrue(ScreenText.isScreenRequest("ترجم ده"))
        assertTrue(!ScreenText.isScreenRequest("شغل الكشاف"))
    }

    @Test fun aTaughtPhraseKeepsTheLineAndACommandLineStillParses() {
        val arabic = UserCommands.parse("لما أقول يلا ننام اعمل شغل الكشاف")
        assertNotNull(arabic)
        assertEquals("شغل الكشاف", arabic!!.line)
        // An Arabic line is not a command: it is routed to the model, which is what Agent.handle does.
        assertNull(Grammar.parse(arabic.line))
        // A line that is already a command runs as it is, with no model call.
        val english = UserCommands.parse("لما أقول يلا ننام اعمل torch")!!
        assertNotNull(Grammar.parse(english.line))
    }

    @Test fun devicesAndAudioHaveVerbs() {
        assertEquals("devices", verbOf("devices"))
        assertEquals("audio", verbOf("audio out"))
        assertEquals("audio", verbOf("audio headset"))
        assertEquals("bluetooth", verbOf("bluetooth connect"))
        assertTrue("devices", "devices" in Executor.VERBS)
        assertTrue("audio", "audio" in Executor.VERBS)
        assertTrue("bluetooth", "bluetooth" in Executor.VERBS)
    }

    @Test fun screenAndTaskVerbsAreAnswered() {
        assertEquals("wake", verbOf("wake"))
        assertEquals("lock", verbOf("lock"))
        assertEquals("tasks", verbOf("tasks"))
        assertEquals("task", verbOf("task stop"))
        for (verb in listOf("wake", "lock", "tasks", "task")) {
            assertTrue(verb, verb in Executor.VERBS)
        }
    }

    @Test fun theWakeRuleIsTheOneAPersonWouldExpect() {
        assertTrue(ScreenWake.ready(interactive = true, locked = false))
        assertTrue(!ScreenWake.ready(interactive = false, locked = false))
        assertTrue(!ScreenWake.ready(interactive = true, locked = true))
    }

    @Test fun aFactSaidOutLoudIsKeptWithoutTheModel() {
        assertEquals("أختي اسمها نور", LongMemory.saidFact("افتكر إن أختي اسمها نور"))
        assertNull(LongMemory.saidFact("افتح واتساب"))
    }

    // ---- the model has to be told the verbs exist, or it never emits them ----

    @Test fun thePromptTellsTheModelTheNewVerbs() {
        val prompt = ModelPrompts.RUN_COMMANDS_DESC
        for (verb in listOf("where", "notif_list", "notif_reply", "contact", "media", "devices", "audio", "bluetooth", "tasks")) {
            assertTrue("the model is never told about $verb", prompt.contains(verb))
        }
    }
}
