package com.youssefhossam.dalil

import android.content.Context
import android.hardware.camera2.CameraManager

/**
 * The torch, because «افتح الكشاف» should not need a model call or a walk through the quick settings.
 *
 * The word parsing is pure Kotlin so the Arabic and English phrasings are a unit test; the camera call is
 * one guarded line that answers false when the phone has no flash instead of throwing.
 */
object Torch {

    private const val CAMERA_ID = "0"
    private var on = false

    private val torchWords = setOf("الكشاف", "كشاف", "الفلاش", "فلاش", "torch", "flash", "flashlight")
    private val onWords = setOf("on", "open", "شغل", "افتح", "فتح", "ولع")
    private val offWords = setOf("off", "close", "قفل", "اقفل", "اطفي", "طفي")

    /** true = turn on, false = turn off, null = the request did not say (so flip it). */
    fun intent(raw: String): Boolean? {
        val words = Words.norm(raw).split(' ').filter { it.isNotEmpty() }.toSet()
        if (words.isEmpty()) return null
        val mentionsTorch = words.any { it in torchWords }
        val wantsOn = words.any { it in onWords }
        val wantsOff = words.any { it in offWords }
        // «افتح واتساب» is an open request, not a torch request: the word alone proves nothing.
        if (!mentionsTorch) return null
        if (wantsOn && !wantsOff) return true
        if (wantsOff && !wantsOn) return false
        return null
    }

    fun set(context: Context, want: Boolean): Boolean = runCatching {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = manager.cameraIdList.firstOrNull { CAMERA_ID == it } ?: manager.cameraIdList.firstOrNull()
            ?: return false
        manager.setTorchMode(id, want)
        on = want
        true
    }.getOrDefault(false)

    fun toggle(context: Context): Boolean = set(context, !on)

    fun isOn(): Boolean = on

    /** «شغل الكشاف» / «اقفله» / just «الكشاف» — the last one flips whatever it is now. */
    fun handle(context: Context, raw: String): Boolean = when (intent(raw)) {
        true -> set(context, true)
        false -> set(context, false)
        null -> toggle(context)
    }
}
