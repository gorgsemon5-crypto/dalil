package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TorchTest {

    @Test fun arabicOnAndOffAreUnderstood() {
        assertEquals(true, Torch.intent("شغل الكشاف"))
        assertEquals(true, Torch.intent("افتح الفلاش"))
        assertEquals(false, Torch.intent("اقفل الكشاف"))
        assertEquals(false, Torch.intent("طفي الفلاش"))
    }

    @Test fun englishWorksToo() {
        assertEquals(true, Torch.intent("torch on"))
        assertEquals(false, Torch.intent("torch off"))
    }

    @Test fun justTheWordFlipsWhateverItIsNow() {
        assertNull(Torch.intent("الكشاف"))
        assertNull(Torch.intent("torch"))
    }

    @Test fun anotherRequestIsNotATorchRequest() {
        assertNull(Torch.intent("افتح واتساب"))
        assertNull(Torch.intent("شغل الموسيقى"))
    }
}
