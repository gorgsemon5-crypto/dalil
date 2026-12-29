package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenTextTest {

    private fun snap(vararg items: SnapItem) = Snap("app", items.toList())

    @Test fun theScreenIsReadTopToBottom() {
        val text = ScreenText.digest(snap(
            SnapItem("الرصيد"),
            SnapItem("١٢٣٤ جنيه"),
            SnapItem("آخر عملية: سحب"),
        ))
        assertTrue(text, text.contains("الرصيد"))
        assertTrue(text.indexOf("الرصيد") < text.indexOf("آخر عملية"))
    }

    @Test fun repeatedFurnitureAppearsOnce() {
        val text = ScreenText.digest(snap(
            SnapItem("تم"),
            SnapItem("تم"),
            SnapItem("تم"),
            SnapItem("الحفظ نجح"),
        ))
        assertEquals(1, text.lines().count { it == "تم" })
    }

    @Test fun aScreenOfNumbersIsNotText() {
        val text = ScreenText.digest(snap(SnapItem("12"), SnapItem("34%"), SnapItem("5/6")))
        assertEquals("", text)
    }

    @Test fun aLongFeedIsCapped() {
        val items = (1..60).map { SnapItem("خبر رقم $it عن حاجة حصلت النهاردة") }
        val text = ScreenText.digest(Snap("app", items), maxLines = 10)
        assertEquals(10, text.lines().size)
    }

    @Test fun explainingAndTranslatingAreRecognised() {
        assertTrue(ScreenText.isScreenRequest("اشرح الشاشة"))
        assertTrue(ScreenText.isScreenRequest("ترجم ده"))
        assertTrue(ScreenText.isScreenRequest("what is this screen"))
        assertFalse(ScreenText.isScreenRequest("افتح واتساب"))
        assertFalse(ScreenText.isScreenRequest("ابعت رسالة"))
    }

    @Test fun translateIsNotExplain() {
        assertEquals(ScreenText.Mode.TRANSLATE, ScreenText.mode("ترجم الشاشة"))
        assertEquals(ScreenText.Mode.EXPLAIN, ScreenText.mode("اشرح الشاشة"))
    }
}
