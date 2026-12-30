package com.youssefhossam.dalil

import android.content.Context
import java.io.File

/**
 * Learns how loud this person's voice actually is, and lowers the bar to match.
 *
 * The first version used one fixed loudness floor for everyone. On this phone the owner had to raise his
 * voice three or four times to be heard, which means the floor was above his normal speaking level. So the
 * wake loop now writes down the peak level of every burst of speech it hears, and the floor becomes a
 * fraction of his own median: a whisper is still under it, his ordinary voice is not. The number it settled
 * on is shown in the report, so the change is visible instead of invisible.
 */
object WakeCalibration {
    private const val FILE = "wake_levels.tsv"
    private const val CAP = 300
    private const val MIN_SAMPLES = 8

    private fun file(context: Context) = File(context.filesDir, FILE)

    /** One burst of speech, by its peak int16 RMS. Room noise never gets here. */
    @Synchronized
    fun record(context: Context, peakRms: Double) {
        if (peakRms < 150.0) return
        runCatching {
            val f = file(context)
            val lines = if (f.exists()) f.readLines() else emptyList()
            val kept = (lines + peakRms.toInt().toString()).takeLast(CAP)
            f.writeText(kept.joinToString("\n"))
        }
    }

    fun samples(context: Context): List<Double> = runCatching {
        val f = file(context)
        if (!f.exists()) emptyList() else f.readLines().mapNotNull { it.trim().toDoubleOrNull() }
    }.getOrDefault(emptyList())

    /** His usual speaking level: the median of what was recorded, or null until there is enough. */
    fun median(context: Context): Double? {
        val list = samples(context).sorted()
        if (list.size < MIN_SAMPLES) return null
        return list[list.size / 2]
    }

    /** The loudness a wake must clear: well under his normal voice, well over a whisper. */
    fun peakFloor(context: Context): Double =
        median(context)?.let { (it * 0.55).coerceIn(260.0, 900.0) } ?: WakeGate.NEAR_FIELD_PEAK_RMS

    fun meanFloor(context: Context): Double =
        median(context)?.let { (it * 0.30).coerceIn(140.0, 600.0) } ?: WakeGate.NEAR_FIELD_MEAN_RMS

    /** One line for the report: what it measured and what it now requires. */
    fun summary(context: Context, arabic: Boolean): String {
        val n = samples(context).size
        val m = median(context)
        return if (m == null) {
            if (arabic) "معايرة الصوت: لسه بتتعلم ($n عينة) — الحد الأدنى المؤقت ${peakFloor(context).toInt()}"
            else "voice calibration: still learning ($n samples) - temporary floor ${peakFloor(context).toInt()}"
        } else {
            val floor = peakFloor(context).toInt()
            if (arabic) "معايرة الصوت: كلامك العادي ${m.toInt()} · الحد الأدنى $floor · من $n عينة"
            else "voice calibration: your normal level ${m.toInt()} - floor $floor - from $n samples"
        }
    }
}
