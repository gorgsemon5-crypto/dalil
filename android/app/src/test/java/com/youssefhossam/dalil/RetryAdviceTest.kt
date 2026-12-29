package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RetryAdviceTest {

    private fun failure(text: String, at: Long = 1000) = LogEntry(at, "task", text, false)

    @Test fun aBrandNewRequestGetsNoAdvice() {
        assertNull(RetryAdvice.hint(listOf(failure("الخطوة ٢ مش لاقيها، الشاشة اتغيّرت؟")), "ابعت رسالة لمحمد"))
        assertEquals("", RetryAdvice.prompt(emptyList(), "افتح واتساب"))
    }

    @Test fun theReasonFromLastTimeIsPassedOn() {
        val failures = listOf(failure("ابعت رسالة لمحمد: الخطوة ٢ مش لاقيها"))
        val hint = RetryAdvice.hint(failures, "ابعت رسالة لمحمد بكرة")
        assertTrue(hint != null && hint.contains("مش لاقيها"))
    }

    @Test fun theSameMistakeTwiceIsSaidPlainly() {
        val failures = listOf(
            failure("ابعت رسالة لمحمد: الخطوة ٢ مش لاقيها", 1000),
            failure("ابعت رسالة لمحمد: الخطوة ٢ مش لاقيها", 2000),
        )
        val prompt = RetryAdvice.prompt(failures, "ابعت رسالة لمحمد")
        assertTrue(prompt, prompt.contains("مرتين"))
    }

    @Test fun aSuccessIsNotAFailure() {
        val entries = listOf(LogEntry(1000, "task", "ابعت رسالة لمحمد: تم", true))
        assertNull(RetryAdvice.hint(entries, "ابعت رسالة لمحمد"))
    }
}
