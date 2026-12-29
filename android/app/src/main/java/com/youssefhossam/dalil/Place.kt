package com.youssefhossam.dalil

import android.Manifest
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/**
 * Where the user is, in words, for «فين أنا» and for anything that has to know the place.
 *
 * The answer is built the way a person would build it: the last position the phone already knows comes
 * first, because it is there in milliseconds and is usually right; a fresh fix is asked for only when
 * that is old, and it is asked from every provider at once instead of one after another. Whatever comes
 * back, the user gets a sentence: the place, the last known place, or exactly which of the things that
 * can stop a fix is the one that stopped it (permission, switch, the phone's location toggle, or no
 * provider answering). It never tracks in the background and never waits forever.
 */
class Place(private val svc: AgentService) {

    fun allowed(): Boolean = fine() || coarse()

    private fun fine(): Boolean =
        svc.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun coarse(): Boolean =
        svc.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /**
     * The current place as a readable line, or a sentence saying why it could not be found.
     *
     * [explicit] means the user asked for it themselves. Then the Settings switch does not refuse them:
     * the permission is the real gate, and a switch must never turn a direct question into "I can't".
     * The switch still governs the automatic place reminders, which is what it is for.
     */
    suspend fun here(timeoutMs: Long = 12_000L, explicit: Boolean = true): Outcome =
        when (val found = locate(timeoutMs, explicit)) {
            is Found.At -> answer(found.loc, found.stale)
            is Found.Why -> Outcome(false, found.message)
        }

    /** The position alone, for the code that needs numbers rather than a sentence. */
    suspend fun position(timeoutMs: Long = 12_000L, explicit: Boolean = false): Location? =
        (locate(timeoutMs, explicit) as? Found.At)?.loc

    private sealed class Found {
        class At(val loc: Location, val stale: Boolean) : Found()
        class Why(val message: String) : Found()
    }

    private suspend fun locate(timeoutMs: Long, explicit: Boolean): Found {
        if (!allowed()) return Found.Why(MSG_PERMISSION)
        if (!explicit && !svc.prefs.placeEnabled) return Found.Why(MSG_SWITCH)
        val lm = runCatching { svc.getSystemService(LocationManager::class.java) }.getOrNull()
            ?: return Found.Why(MSG_NO_SERVICE)

        val providers = asking(lm)
        val last = lastKnown(lm)
        if (providers.isEmpty()) {
            // Nothing is switched on in the phone, so the last position it recorded is all there is.
            return last?.let { Found.At(it, stale = true) } ?: Found.Why(MSG_SYSTEM_OFF)
        }

        // The cheap answer first: a position the phone already holds and that is still current.
        if (last != null && ageMs(last) <= FRESH_MS) return Found.At(last, stale = false)

        val fix = withTimeoutOrNull(timeoutMs) { firstFix(lm, providers) }
        val used = fix ?: last ?: return Found.Why(if (coarse() && !fine()) MSG_COARSE_ONLY else MSG_NO_FIX)
        return Found.At(used, stale = ageMs(used) > FRESH_MS)
    }

    /** The providers worth asking right now. GPS needs the precise permission; network needs either. */
    private fun asking(lm: LocationManager): List<String> = runCatching {
        val out = ArrayList<String>(2)
        if (fine() && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) out += LocationManager.GPS_PROVIDER
        if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) out += LocationManager.NETWORK_PROVIDER
        out
    }.getOrDefault(emptyList())

    /**
     * The newest position any provider already holds. Passive is included on purpose: it is the phone's
     * own record of where other apps last saw it, and it is the cheapest true answer there is.
     */
    private fun lastKnown(lm: LocationManager): Location? {
        if (!allowed()) return null
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        )
        return runCatching {
            providers.mapNotNull { p ->
                @Suppress("MissingPermission")
                runCatching { lm.getLastKnownLocation(p) }.getOrNull()
            }.filter { it.latitude != 0.0 || it.longitude != 0.0 }
                .maxByOrNull { it.time }
        }.getOrNull()
    }

    /**
     * One fresh fix from every provider at once, first one back wins. Asking them one after another is
     * what let a slow provider eat the whole timeout while a good answer was already ready.
     */
    private suspend fun firstFix(lm: LocationManager, providers: List<String>): Location? =
        suspendCancellableCoroutine { cont ->
            val done = AtomicBoolean(false)
            val left = AtomicInteger(providers.size)
            val signals = ArrayList<CancellationSignal>(providers.size)

            fun finish(loc: Location?) {
                if (loc == null && left.decrementAndGet() > 0) return
                if (!done.compareAndSet(false, true)) return
                signals.forEach { s -> runCatching { s.cancel() } }
                if (cont.isActive) cont.resume(loc)
            }

            providers.forEach { provider ->
                val signal = CancellationSignal()
                signals += signal
                runCatching {
                    @Suppress("MissingPermission")
                    lm.getCurrentLocation(provider, signal, svc.mainExecutor) { loc -> finish(loc) }
                }.onFailure { finish(null) }
            }
            cont.invokeOnCancellation { signals.forEach { s -> runCatching { s.cancel() } } }
        }

    private fun ageMs(loc: Location): Long = (System.currentTimeMillis() - loc.time).coerceAtLeast(0L)

    /** A place in words plus the numbers in brackets, so the answer reads well and still parses. */
    private suspend fun answer(fix: Location, stale: Boolean): Outcome {
        val address = withTimeoutOrNull(4_000L) { addressOf(fix) }
        val coords = "%.5f, %.5f".format(Locale.US, fix.latitude, fix.longitude)
        val where = if (address.isNullOrBlank()) "($coords)" else "$address ($coords)"
        val accuracy = if (fix.hasAccuracy()) " ±${fix.accuracy.toInt()}m" else ""
        return if (stale) Outcome(true, "last known place: $where$accuracy")
        else Outcome(true, "you are at $where$accuracy")
    }

    @Suppress("DEPRECATION")
    private suspend fun addressOf(loc: Location): String? = withContext(Dispatchers.IO) {
        runCatching {
            val geocoder = Geocoder(svc, Locale("ar", "EG"))
            geocoder.getFromLocation(loc.latitude, loc.longitude, 1)?.firstOrNull()?.let { a ->
                listOfNotNull(a.thoroughfare, a.subLocality, a.locality, a.adminArea)
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString("، ")
            }
        }.getOrNull()
    }

    companion object {
        /** A position younger than this needs no new fix. */
        private const val FRESH_MS = 3 * 60_000L

        // Every way this can fail, each with its own sentence, so the user hears the cause and the fix.
        const val MSG_PERMISSION =
            "location permission is not granted to Dalil; allow it in the phone's app permissions and ask again"
        const val MSG_SWITCH = "location answers are off in Dalil settings"
        const val MSG_NO_SERVICE = "this phone did not give Dalil a location service"
        const val MSG_SYSTEM_OFF =
            "location is switched off in the phone's system settings; turn location on and ask again"
        const val MSG_NO_FIX =
            "no location came back in time; check that location is on in the phone and ask again"
        const val MSG_COARSE_ONLY =
            "only approximate location is allowed for Dalil and no position came back; set location permission to precise and ask again"
    }
}
