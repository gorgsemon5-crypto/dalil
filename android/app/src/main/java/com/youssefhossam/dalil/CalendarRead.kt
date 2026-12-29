package com.youssefhossam.dalil

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Today's appointments, read from the phone's own calendar and nothing else.
 *
 * Read-only: no event is ever created, changed or deleted here, the permission is READ_CALENDAR alone, and
 * a refused permission simply means the answer is empty — the rest of the assistant carries on as before.
 * The wording is pure Kotlin so it is a unit test; only the query touches Android.
 */
data class Appointment(val title: String, val start: Long, val end: Long, val place: String)

object CalendarRead {

    fun allowed(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** Appointments between now and the end of the day, in start order. Empty when not permitted. */
    fun today(context: Context, now: Long = System.currentTimeMillis()): List<Appointment> {
        if (!allowed(context)) return emptyList()
        val from = now
        val to = endOfDay(now)
        return runCatching {
            val cursor = context.contentResolver.query(
                CalendarContract.Events.CONTENT_URI,
                arrayOf(
                    CalendarContract.Events.TITLE,
                    CalendarContract.Events.DTSTART,
                    CalendarContract.Events.DTEND,
                    CalendarContract.Events.EVENT_LOCATION,
                    CalendarContract.Events.ALL_DAY,
                    CalendarContract.Events.DELETED,
                ),
                "${CalendarContract.Events.DTSTART} >= ? AND ${CalendarContract.Events.DTSTART} <= ?",
                arrayOf(from.toString(), to.toString()),
                "${CalendarContract.Events.DTSTART} ASC",
            ) ?: return emptyList()
            val out = ArrayList<Appointment>()
            cursor.use { c ->
                while (c.moveToNext() && out.size < 20) {
                    if (c.getInt(5) == 1) continue
                    val title = c.getString(0)?.trim().orEmpty()
                    if (title.isEmpty()) continue
                    val start = c.getLong(1)
                    val end = if (c.isNull(2)) start else c.getLong(2)
                    out += Appointment(title, start, end, c.getString(3)?.trim().orEmpty())
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    /** «عندك اجتماع الساعة ٢:٣٠، وبعدها دكتور الساعة ٥» — or "" when the day is clear. */
    fun text(items: List<Appointment>, now: Long, max: Int = 3, hourOf: (Long) -> Int = ::hourOf): String {
        if (items.isEmpty()) return ""
        val soon = items.filter { it.start >= now }.take(max)
        if (soon.isEmpty()) return ""
        return soon.joinToString("، ") { appt ->
            val hour = hourOf(appt.start)
            val suffix = if (hour < 12) "ص" else "م"
            val h12 = when {
                hour == 0 -> 12
                hour > 12 -> hour - 12
                else -> hour
            }
            val minute = SimpleDateFormat("mm", Locale.US).format(Date(appt.start))
            "«${appt.title.take(40)}» الساعة $h12:$minute $suffix" + if (appt.place.isNotBlank()) " في ${appt.place.take(30)}" else ""
        }
    }

    private fun endOfDay(now: Long): Long = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
    }.timeInMillis

    private fun hourOf(ts: Long): Int =
        Calendar.getInstance().apply { timeInMillis = ts }.get(Calendar.HOUR_OF_DAY)
}
