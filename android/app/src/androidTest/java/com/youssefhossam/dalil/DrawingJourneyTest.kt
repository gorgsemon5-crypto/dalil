package com.youssefhossam.dalil

import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/**
 * The journeys that were breaking in the field, run on a real emulator against the real service.
 *
 * The drawing bug of 1.0.19/1.0.20 shipped because every layer answered politely and no test ever looked
 * at the screen. These journeys look at the screen.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DrawingJourneyTest {

    private val instr get() = InstrumentationRegistry.getInstrumentation()

    private fun service(): AgentService {
        val end = SystemClock.uptimeMillis() + 25_000
        while (SystemClock.uptimeMillis() < end) {
            AgentService.instance?.let { return it }
            SystemClock.sleep(250)
        }
        throw AssertionError(
            "The accessibility service never bound. The run has to enable it before the tests: " +
                "settings put secure enabled_accessibility_services " +
                "com.youssefhossam.dalil/com.youssefhossam.dalil.AgentService",
        )
    }

    @Test(timeout = 90_000)
    fun t01_theAppOpensAndTheServiceIsRunning() {
        val intent = Intent(instr.targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        instr.startActivitySync(intent)
        SystemClock.sleep(1_500)
        val shot = ScreenProof.shot()
        assertTrue("the screenshot came back empty", shot.width > 100 && shot.height > 100)
        assertTrue(
            "the app window is a blank screen: ${ScreenProof.colours(shot)} colours",
            ScreenProof.colours(shot) > 20,
        )
        // The service is what draws everything else in this file.
        service()
    }

    @Test(timeout = 90_000)
    fun t02_paperOpensASheetOnTheScreen() {
        val svc = service()
        val before = ScreenProof.shot()
        assertTrue("startPaper() reported that the sheet did not open", svc.overlay.startPaper())
        val sheet = ScreenProof.rectOf(svc.overlay.paperFrame())
        assertTrue("the sheet has no area: $sheet", sheet.width() > 200 && sheet.height() > 200)
        ScreenProof.await("the paper appears on screen") {
            ScreenProof.changedPixels(before, ScreenProof.shot(), sheet) > 5_000
        }
    }

    @Test(timeout = 90_000)
    fun t03_paperAddPutsInkOnThePaper() {
        val svc = service()
        assertTrue("the sheet did not open", svc.overlay.startPaper())
        val sheet = ScreenProof.rectOf(svc.overlay.paperFrame())
        SystemClock.sleep(800) // let the blank sheet paint before it is the baseline
        val before = ScreenProof.darkPixels(ScreenProof.shot(), sheet)
        // Two long strokes, in the same `paper add colour width x y ...` shape the model sends.
        assertTrue("stroke one was rejected", svc.overlay.paperStroke(listOf(0, 5, 120, 200, 880, 200)))
        assertTrue("stroke two was rejected", svc.overlay.paperStroke(listOf(0, 7, 120, 260, 880, 800)))
        ScreenProof.await("ink appears on the paper") {
            ScreenProof.darkPixels(ScreenProof.shot(), sheet) > before + 500
        }
    }

    @Test(timeout = 90_000)
    fun t04_paperEndLeavesTheDrawingAndClosesTheSheet() {
        val svc = service()
        assertTrue("the sheet did not open", svc.overlay.startPaper())
        val sheet = ScreenProof.rectOf(svc.overlay.paperFrame())
        assertTrue(svc.overlay.paperStroke(listOf(0, 5, 150, 150, 850, 850)))
        ScreenProof.await("the drawing shows") {
            ScreenProof.darkPixels(ScreenProof.shot(), sheet) > 200
        }
        val drawn = ScreenProof.shot()
        svc.overlay.finishPaper(keep = false)
        ScreenProof.await("the sheet goes away", timeoutMs = 15_000) {
            ScreenProof.changedPixels(drawn, ScreenProof.shot(), sheet) > 5_000
        }
    }

    @Test(timeout = 90_000)
    fun t05_guideDrawsAMarkOnTheScreen() {
        val svc = service()
        val obs = svc.screen.tree(forceFresh = true)
        val area = Rect(
            obs.pxX(200).toInt(),
            obs.pxY(300).toInt(),
            obs.pxX(800).toInt(),
            obs.pxY(600).toInt(),
        )
        val before = ScreenProof.shot()
        val out = runBlocking {
            svc.executor.run(
                Cmd("guide", nums = listOf(200, 300, 800, 600), word = "circle", raw = "guide circle 200 300 800 600"),
                obs,
            )
        }
        assertTrue("guide was not answered: ${out.note}", out.ok)
        ScreenProof.await("the guide mark appears") {
            ScreenProof.changedPixels(before, ScreenProof.shot(), area) > 300
        }
    }

    @Test(timeout = 90_000)
    fun t06_theExecutorAnswersThePaperVerbs() {
        // This is the 1.0.20 bug exactly: the live voice path hands the paper lines to the executor, and
        // the executor did not know them, so the turn died with "unknown command" and nothing was drawn.
        val svc = service()
        val obs = svc.screen.tree(forceFresh = true)
        val open = runBlocking { svc.executor.run(Cmd("paper", raw = "paper"), obs) }
        assertTrue("paper was not answered: ${open.note}", open.ok)
        val add = runBlocking {
            svc.executor.run(
                Cmd("paper_add", nums = listOf(0, 4, 200, 200, 800, 800), raw = "paper add 0 4 200 200 800 800"),
                obs,
            )
        }
        assertTrue("paper add was not answered: ${add.note}", add.ok)
        val end = runBlocking { svc.executor.run(Cmd("paper_end", raw = "paper end"), obs) }
        assertTrue("paper end was not answered: ${end.note}", end.ok)
        val sheet = ScreenProof.rectOf(svc.overlay.paperFrame())
        ScreenProof.await("the stroke sent through the executor shows on the paper", timeoutMs = 15_000) {
            ScreenProof.darkPixels(ScreenProof.shot(), sheet) > 200
        }
    }

    @Test(timeout = 240_000)
    fun t07_everyGrammarVerbIsAnswered() {
        val svc = service()
        val obs = svc.screen.tree(forceFresh = true)
        val unanswered = ArrayList<String>()
        val threw = ArrayList<String>()
        for (verb in Grammar.known.sorted()) {
            if (verb in Executor.HANDLED_UPSTREAM) continue // the live loops answer these before the executor
            val cmd = sampleCommand(verb)
            val out = runCatching {
                runBlocking { withTimeoutOrNull(8_000) { svc.executor.run(cmd, obs) } }
            }
            out.exceptionOrNull()?.let { threw += "$verb: ${it.message}" }
            if (out.getOrNull()?.note == "unknown command") unanswered += verb
        }
        // A verb that needs a real target throws when the test cannot supply one, and that is not the
        // failure this journey is for; the grammar never teaching a verb the executor cannot answer is.
        if (threw.isNotEmpty()) println("verbs that threw with test arguments: $threw")
        assertEquals("verbs the grammar teaches but the executor does not answer", emptyList<String>(), unanswered)
    }

    /** A valid line for each verb, so the sweep proves answering rather than argument checking. */
    private fun sampleCommand(verb: String): Cmd = when (verb) {
        "open" -> Cmd(verb, text = "Settings", raw = "open \"Settings\"")
        "type", "replace", "type_enter" -> Cmd(verb, text = "dalil", raw = "$verb \"dalil\"")
        "search", "appsearch", "websearch", "yt", "playstore", "maps", "navigate" ->
            Cmd(verb, text = "weather", raw = "$verb \"weather\"")
        "whatsapp", "sms", "mail", "call" -> Cmd(verb, text = "100", raw = "$verb \"100\"")
        "settings", "default", "url", "set_clip", "volume", "key", "note", "ask", "answer", "confirm" ->
            Cmd(verb, text = "x", raw = "$verb \"x\"")
        "scroll", "scroll_until", "wait_for" -> Cmd(verb, text = "Settings", word = "down", raw = "$verb down")
        "tap", "long", "double", "point", "box" -> Cmd(verb, nums = listOf(500, 500), raw = "$verb 500 500")
        "drag", "arrow" -> Cmd(verb, nums = listOf(200, 200, 800, 800), raw = "$verb 200 200 800 800")
        "swipe" -> Cmd(verb, nums = listOf(500, 800, 500, 200), raw = "$verb 500 800 500 200")
        "stroke" -> Cmd(verb, nums = listOf(200, 200, 800, 800), raw = "$verb 200 200 800 800")
        "circle" -> Cmd(verb, nums = listOf(500, 500, 100), raw = "$verb 500 500 100")
        "draw" -> Cmd(verb, nums = listOf(4, 200, 200, 800, 800), word = "blue", raw = "draw blue 4 200 200 800 800")
        "guide" -> Cmd(verb, nums = listOf(200, 300, 800, 600), word = "circle", raw = "guide circle 200 300 800 600")
        "paper_add" -> Cmd(verb, nums = listOf(0, 4, 200, 200, 800, 800), raw = "paper add 0 4 200 200 800 800")
        "timer", "alarm", "wait" -> Cmd(verb, nums = listOf(1), raw = "$verb 1")
        else -> Cmd(verb, raw = verb)
    }
}
