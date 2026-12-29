package com.youssefhossam.dalil

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The guard that would have caught the worst bug of this round: standing tasks shipped, the grammar could
 * run them, and the model had never been told they existed, so it answered «مش قادر». A capability the
 * model does not know about is not a capability.
 *
 * It checks every prompt the app can send, not one of them, because each provider gets its own text.
 */
class PromptCoverageTest {

    private val prompts = ModelPrompts.everyPrompt("ar")

    /** The verbs added by the capabilities of this project: each one must be in every prompt. */
    private val capabilityVerbs = listOf(
        "where", "devices", "audio", "bluetooth", "wake", "lock", "tasks", "task",
        "media", "notif_list", "notif_reply", "contact", "torch", "brief", "read_notifs",
        "remember", "recall", "forget",
    )

    @Test fun everyCapabilityVerbIsInEveryPrompt() {
        val missing = ArrayList<String>()
        for ((name, text) in prompts) {
            for (verb in capabilityVerbs) {
                if (!text.contains(verb)) missing += "$name is missing «$verb»"
            }
        }
        assertTrue(missing.joinToString("\n"), missing.isEmpty())
    }

    @Test fun theModelIsToldThatStandingTasksExist() {
        for ((name, text) in prompts) {
            assertTrue("$name does not mention standing tasks", text.contains("Standing tasks"))
            assertTrue("$name never warns against refusing", text.contains("Never answer that background automation is impossible"))
        }
    }

    /**
     * Every verb the grammar knows is either answered by the executor, handled upstream, or told to the
     * model. A verb that is none of those is a line the model can write and nothing can run.
     */
    @Test fun everyGrammarVerbIsKnownSomewhere() {
        val all = prompts.joinToString("\n") { it.second }
        val orphan = Grammar.known
            .filterNot { it in Executor.VERBS || it in Executor.HANDLED_UPSTREAM }
            .filterNot { all.contains(it) }
        assertTrue("verbs nobody can run and the model is not told about: $orphan", orphan.isEmpty())
    }
}
