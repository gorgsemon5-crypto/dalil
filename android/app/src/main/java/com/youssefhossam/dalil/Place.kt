package com.youssefhossam.dalil

import android.Manifest
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Where the user is, in words, for «فين أنا» and for anything that has to know the place.
 *
 * One fix, then an address. It never tracks in the background, never asks for a location it does not need,
 * and gives up after a few seconds with a sentence instead of waiting forever. Off in Settings until the
 * user turns it on.
 */
class Place(private val svc: AgentService) {

    fun allowed(): Boolean =
        svc.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            svc.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** The current place as a readable line, or a sentence saying why it could not be found. */
    suspend fun here(timeoutMs: Long = 8_000L): Outcome {
        if (!svc.prefs.placeEnabled) return Outcome(false, "location is off in Dalil settings")
        if (!allowed()) return Outcome(false, "location permission is off in Dalil settings")
        val fix = withTimeoutOrNull(timeoutMs) { fix() } ?: return Outcome(false, "could not get a location fix in time")
        val address = withTimeoutOrNull(4_000L) { addressOf(fix) }
        val coords = "%.5f, %.5f".format(Locale.US, fix.latitude, fix.longitude)
        return Outcome(true, if (address.isNullOrBlank()) "you are at $coords" else "$address ($coords)")
    }

    private suspend fun fix(): Location? = suspendCancellableCoroutine { cont ->
        // The permission is checked here as well as by the caller: lint and a real revoke both matter.
        val fine = svc.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = svc.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) {
            cont.resume(null)
            return@suspendCancellableCoroutine
        }
        val lm = svc.getSystemService(LocationManager::class.java)
        if (lm == null) {
            cont.resume(null)
            return@suspendCancellableCoroutine
        }
        val provider = when {
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> null
        }
        if (provider == null) {
            cont.resume(null)
            return@suspendCancellableCoroutine
        }
        runCatching {
            @Suppress("MissingPermission")
            lm.getCurrentLocation(provider, null, svc.mainExecutor) { loc -> cont.resume(loc) }
        }.onFailure { cont.resume(null) }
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
}
