package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Only money, and erasing what the user asked Dalil to keep, are worth stopping for. */
class SafetyTest {

    @Test fun moneyOutranksEveryOtherKind() {
        assertEquals(Safety.Kind.MONEY, Safety.kindOf("احذف الطلب وادفع"))
        assertEquals(Safety.Kind.MONEY, Safety.kindOf("buy it and delete the old one"))
    }

    @Test fun ordinaryActionsAreTheirOwnKind() {
        assertEquals(Safety.Kind.MESSAGE, Safety.kindOf("ابعت لمحمد"))
        assertEquals(Safety.Kind.CALL, Safety.kindOf("اتصل بماما"))
        assertEquals(Safety.Kind.SHARE, Safety.kindOf("انشر البوست"))
        assertEquals(Safety.Kind.UNINSTALL, Safety.kindOf("الغاء تثبيت التطبيق"))
    }

    @Test fun erasingSavedMemoryIsAUserContentWipe() {
        assertTrue(Safety.wipesUserContent("امسح الذاكرة كلها"))
        assertTrue(Safety.wipesUserContent("delete all my tasks"))
        assertTrue(Safety.wipesUserContent("امسح الرسمات"))
    }

    @Test fun anOrdinaryDeleteIsNotAUserContentWipe() {
        assertFalse(Safety.wipesUserContent("احذف الصورة دي من المعرض"))
        assertFalse(Safety.wipesUserContent("delete this message"))
    }
}
