package com.youssefhossam.dalil

import android.app.Activity
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.WindowManager
import kotlinx.coroutines.delay

/**
 * «صحّي الشاشة» و«اقفل الشاشة»: the phone in a pocket, and a request that has to be seen.
 *
 * Waking is a real Activity with the screen-on and keyguard flags, because a wake lock alone no longer
 * turns a modern screen on; the activity dismisses the keyguard when there is no secure lock, and it is
 * gone a moment later. Locking is the device-admin call, and the admin is the user's choice in Settings.
 *
 * What it cannot do is said out loud: a secure lock (PIN, pattern, fingerprint) cannot be dismissed by an
 * app, so on a locked phone the work waits at the keyguard instead of pretending it ran.
 */
class ScreenWake(private val svc: AgentService) {

    private var wakeLock: PowerManager.WakeLock? = null

    /**
     * A wake lock is not enough on its own to light a panel, but with ACQUIRE_CAUSES_WAKEUP it is what
     * turns the screen on when the phone is asleep and the work starts from a notification or a service.
     */
    private fun holdAwake() {
        runCatching {
            if (wakeLock?.isHeld == true) return@runCatching
            val power = svc.getSystemService(PowerManager::class.java) ?: return@runCatching
            @Suppress("DEPRECATION")
            wakeLock = power.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "Dalil:wake",
            ).apply {
                setReferenceCounted(false)
                acquire(12_000L)
            }
            L.i("Dalil", "screen: wake lock held to bring the screen up")
        }.onFailure { L.w("Dalil", "screen: wake lock refused (${it.message})") }
    }

    fun releaseAwake() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
            wakeLock = null
        }
    }

    /** Turn the screen on and get past a non-secure keyguard, then wait until it is really usable. */
    suspend fun on(timeoutMs: Long = 5_000L): Outcome {
        if (!svc.prefs.screenControl) return Outcome(false, "screen control is off in Dalil settings")
        val power = runCatching { svc.getSystemService(PowerManager::class.java) }.getOrNull()
            ?: return Outcome(false, "this phone did not give Dalil a power service")
        if (ready(power.isInteractive, locked())) return Outcome(true, "the screen is already on")
        holdAwake()

        val started = runCatching {
            svc.startActivity(
                Intent(svc, WakeActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
            true
        }.getOrDefault(false)

        if (awaitReady(timeoutMs)) {
            releaseAwake()
            return Outcome(true, "the screen is on and ready")
        }
        releaseAwake()

        return Outcome(
            false,
            if (!started) "Android did not let Dalil bring a screen up from the background; open Dalil once and ask again"
            else "the screen stayed off (a secure lock screen cannot be passed by an app)",
        )
    }

    /** Lock the phone now. Needs Dalil as a device admin, which is the user's switch to flip. */
    fun off(): Outcome {
        if (!svc.prefs.screenControl) return Outcome(false, "screen control is off in Dalil settings")
        val dpm = runCatching { svc.getSystemService(DevicePolicyManager::class.java) }.getOrNull()
            ?: return Outcome(false, "this phone did not give Dalil a device policy service")
        val admin = ComponentName(svc, DalilAdmin::class.java)
        if (!runCatching { dpm.isAdminActive(admin) }.getOrDefault(false)) {
            return Outcome(false, "locking the screen needs Dalil as a device admin; turn on «device admin» in Dalil settings")
        }
        return runCatching {
            dpm.lockNow()
            Outcome(true, "the screen is locked")
        }.getOrElse { Outcome(false, "the phone refused to lock: ${it.message ?: it.javaClass.simpleName}") }
    }

    fun adminActive(): Boolean = runCatching {
        val dpm = svc.getSystemService(DevicePolicyManager::class.java) ?: return false
        dpm.isAdminActive(ComponentName(svc, DalilAdmin::class.java))
    }.getOrDefault(false)

    /** The system screen that turns the admin on, for the settings row. */
    fun adminRequest(): Intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
        .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(svc, DalilAdmin::class.java))
        .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, svc.getString(R.string.admin_explain))

    private fun locked(): Boolean = runCatching {
        svc.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true
    }.getOrDefault(false)

    /** Poll the real screen instead of sleeping a fixed time: it is ready when it says it is. */
    private suspend fun awaitReady(timeoutMs: Long): Boolean {
        val power = runCatching { svc.getSystemService(PowerManager::class.java) }.getOrNull() ?: return false
        val until = System.currentTimeMillis() + timeoutMs.coerceIn(500L, 15_000L)
        while (System.currentTimeMillis() < until) {
            if (ready(power.isInteractive, locked())) return true
            delay(80)
        }
        return false
    }

    companion object {
        /** The rule, on its own, so it is a unit test: a screen is usable when it is on and not locked. */
        fun ready(interactive: Boolean, locked: Boolean): Boolean = interactive && !locked
    }
}

/**
 * The one screen Dalil shows to wake a phone: no layout of its own, on for a moment, gone.
 *
 * It exists because the flags that turn a screen on belong to a window, and a service has none. Nothing
 * is drawn over the user's app: the activity finishes before anything could be read.
 */
class WakeActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true)
                setTurnScreenOn(true)
            } else {
                @Suppress("DEPRECATION")
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD,
                )
            }
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            // No secure lock: this passes the swipe keyguard. With a PIN it does nothing, and the work
            // waits there, which is the honest outcome rather than a promise Dalil cannot keep.
            getSystemService(android.app.KeyguardManager::class.java)?.requestDismissKeyguard(this, null)
        }
        Handler(Looper.getMainLooper()).postDelayed({ runCatching { finish() } }, 900)
    }
}

/** The admin that is allowed to lock the screen, and nothing else. */
class DalilAdmin : DeviceAdminReceiver()
