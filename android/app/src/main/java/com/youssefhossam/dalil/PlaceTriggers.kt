package com.youssefhossam.dalil

import java.io.File

/**
 * «لما أوصل البيت، افتح الواي فاي» — a place, a condition, and an action the user wrote themselves.
 *
 * A watch is a circle on the map plus a rule: tell me when I get there, or when I leave, once a day at most.
 * Nothing here decides anything on its own beyond that: it says whether a fix fires the watch, and the app
 * runs the command the user attached to it — the same command lines a spoken request could produce.
 *
 * Pure Kotlin over a directory with the clock passed in, so the distance and the once-a-day rule are tests.
 */
data class PlaceWatch(
    val id: String,
    val label: String,
    val lat: Double,
    val lon: Double,
    val radiusM: Double = 150.0,
    val onArrive: Boolean = true,
    val onLeave: Boolean = false,
    val action: String = "",
    val lastFired: Long = 0L,
    val lastInside: Boolean = false,
) {
    fun encode(): String = listOf(
        id, label.replace('\t', ' ').take(40), lat.toString(), lon.toString(), radiusM.toString(),
        if (onArrive) "1" else "0", if (onLeave) "1" else "0",
        action.replace('\t', ' ').take(200), lastFired.toString(), if (lastInside) "1" else "0",
    ).joinToString("\t")

    companion object {
        fun decode(raw: String): PlaceWatch? {
            val p = raw.split('\t')
            if (p.size < 8) return null
            val lat = p[2].toDoubleOrNull() ?: return null
            val lon = p[3].toDoubleOrNull() ?: return null
            return PlaceWatch(
                id = p[0], label = p[1], lat = lat, lon = lon,
                radiusM = p[4].toDoubleOrNull() ?: 150.0,
                onArrive = p[5] == "1", onLeave = p[6] == "1",
                action = p[7],
                lastFired = p.getOrNull(8)?.toLongOrNull() ?: 0L,
                lastInside = p.getOrNull(9) == "1",
            )
        }
    }
}

class PlaceTriggers(private val file: File) {

    fun all(): List<PlaceWatch> = runCatching {
        if (!file.exists()) emptyList() else file.readLines().mapNotNull { PlaceWatch.decode(it) }
    }.getOrDefault(emptyList())

    fun save(watch: PlaceWatch): Boolean = runCatching {
        val kept = all().filterNot { it.id == watch.id }
        file.parentFile?.mkdirs()
        file.writeText((kept + watch).joinToString("\n") { it.encode() })
        true
    }.getOrDefault(false)

    fun delete(id: String): Boolean = runCatching {
        file.writeText(all().filterNot { it.id == id }.joinToString("\n") { it.encode() })
        true
    }.getOrDefault(false)

    companion object {
        const val DAY_MS = 86_400_000L

        fun of(context: android.content.Context) = PlaceTriggers(File(context.filesDir, "place_watches.tsv"))

        /** Metres between two points, good enough for a 150 m circle. */
        fun distanceM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val r = 6_371_000.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
                Math.sin(dLon / 2) * Math.sin(dLon / 2)
            return r * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
        }

        /**
         * Whether this fix fires the watch. Arriving only counts when it was outside last time (so standing
         * at home does not fire again), and nothing fires twice in the same day.
         */
        fun fires(watch: PlaceWatch, lat: Double, lon: Double, now: Long): Boolean {
            val inside = distanceM(watch.lat, watch.lon, lat, lon) <= watch.radiusM
            val crossed = inside && watch.onArrive && !watch.lastInside
            val left = !inside && watch.onLeave && watch.lastInside
            if (!crossed && !left) return false
            // Never fired before means there is no day to wait out yet.
            return watch.lastFired == 0L || now - watch.lastFired >= DAY_MS
        }

        /** The watch updated after a fix: the crossing is remembered whether or not it fired. */
        fun after(watch: PlaceWatch, lat: Double, lon: Double, now: Long): PlaceWatch {
            val inside = distanceM(watch.lat, watch.lon, lat, lon) <= watch.radiusM
            val fired = fires(watch, lat, lon, now)
            return watch.copy(lastInside = inside, lastFired = if (fired) now else watch.lastFired)
        }
    }
}
