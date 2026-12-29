package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InstantSitesTest {

    @Test fun theOwnersSitesOpenByAddress() {
        assertEquals("https://fehhemni.vercel.app", Instant.siteFor("افتح فهّمني"))
        assertEquals("https://3thlab.pages.dev", Instant.siteFor("افتح ٣ث لاب"))
    }

    @Test fun anotherRequestIsNotASite() {
        assertNull(Instant.siteFor("افتح واتساب"))
        assertNull(Instant.siteFor("فهّمني الدرس ده"))
    }
}
