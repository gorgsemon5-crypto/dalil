package com.youssefhossam.dalil

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraAccessException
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

    /** Why the last set() did not obey, in words the user can act on. */
    private var why: String? = null

    fun problem(): String = why ?: "the torch did not answer"

    fun set(context: Context, want: Boolean): Boolean {
        // The torch is the camera's flash, and the platform refuses setTorchMode without the camera
        // permission: without this check the answer was "no torch on this phone" on a phone that has one.
        if (context.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            why = "the torch needs the camera permission; allow camera for Dalil in the phone's app permissions"
            return false
        }
        return try {
            val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            val id = manager?.cameraIdList?.firstOrNull { CAMERA_ID == it }
                ?: manager?.cameraIdList?.firstOrNull()
            if (manager == null || id == null) {
                why = "this phone reports no camera to flash"
                false
            } else {
                manager.setTorchMode(id, want)
                why = null
                on = want
                true
            }
        } catch (e: CameraAccessException) {
            // A camera another app holds open is not a phone without a flash, and saying so sends the
            // user looking for the wrong problem.
            why = when (e.reason) {
                CameraAccessException.CAMERA_IN_USE, CameraAccessException.MAX_CAMERAS_IN_USE ->
                    "the camera is open in another app, so the torch cannot switch"
                CameraAccessException.CAMERA_DISABLED -> "the camera is disabled on this phone"
                else -> "the camera refused the torch (reason ${e.reason})"
            }
            false
        } catch (e: Exception) {
            why = "the torch failed: ${e.message ?: e.javaClass.simpleName}"
            false
        }
    }

    fun toggle(context: Context): Boolean = set(context, !on)

    fun isOn(): Boolean = on

    /** «شغل الكشاف» / «اقفله» / just «الكشاف» — the last one flips whatever it is now. */
    fun handle(context: Context, raw: String): Boolean = when (intent(raw)) {
        true -> set(context, true)
        false -> set(context, false)
        null -> toggle(context)
    }
}
