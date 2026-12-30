package com.youssefhossam.dalil

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager

/**
 * A reminder that fires whether or not Dalil is running.
 *
 * The standing-task ticker only works while the service is up, and the whole point of «فكرني بكرة ٨» is
 * that it works when the phone was asleep and Dalil was not. So the reminder is an alarm: exact when the
 * phone allows it, and never silent about the difference.
 */
object ReminderAlarm {

    const val EXTRA_TEXT = "reminder_text"
    const val EXTRA_ID = "reminder_id"

    private fun pending(context: Context, id: String, text: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .putExtra(EXTRA_ID, id)
            .putExtra(EXTRA_TEXT, text)
        return PendingIntent.getBroadcast(
            context,
            id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Arms one reminder. Returns false when the phone would not take it. */
    fun schedule(context: Context, id: String, at: Long, text: String): Boolean = runCatching {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return false
        val pi = pending(context, id, text)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
        if (exact) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            // Without the exact-alarm grant the phone may delay it; better late than never, and said out loud.
            L.w("Dalil", "reminder: exact alarms are not allowed; scheduling an inexact alarm")
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
        L.i("Dalil", "reminder armed for ${Reminders.describe(at)} (exact=$exact)")
        true
    }.getOrDefault(false)

    fun cancel(context: Context, id: String) {
        runCatching {
            val manager = context.getSystemService(AlarmManager::class.java) ?: return
            manager.cancel(pending(context, id, ""))
        }
    }

    /** After a restart: every time task still inside its window gets its alarm back. */
    fun rescheduleAll(context: Context) {
        runCatching {
            val now = System.currentTimeMillis()
            StandingTaskStore.of(context).active()
                .filter { it.trigger.startsWith("time:") && (it.until == 0L || it.until > now) }
                .forEach { task ->
                    val parts = task.trigger.removePrefix("time:").split(":")
                    val hour = parts.getOrNull(0)?.toIntOrNull() ?: return@forEach
                    val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0
                    val next = nextOccurrence(hour, minute, now)
                    if (task.until != 0L && next > task.until) return@forEach
                    schedule(context, task.id, next, task.action.removePrefix("say:"))
                }
        }.onFailure { L.w("Dalil", "reminder: could not reschedule after boot (${it.message})") }
    }

    /** The next time the clock shows this hour and minute. */
    fun nextOccurrence(hour: Int, minute: Int, now: Long): Long {
        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = now
            set(java.util.Calendar.HOUR_OF_DAY, hour)
            set(java.util.Calendar.MINUTE, minute)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= now) cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }
}

/**
 * The alarm itself: wake the phone briefly, say the reminder, and put it on screen even when locked.
 *
 * A broadcast receiver has no window to show, so the reminder is a notification - high importance, shown
 * on the lock screen - and a spoken line when Dalil's service happens to be running.
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val text = intent?.getStringExtra(ReminderAlarm.EXTRA_TEXT)?.takeIf { it.isNotBlank() } ?: return
        val id = intent.getStringExtra(ReminderAlarm.EXTRA_ID).orEmpty()
        L.init(context.filesDir)

        // The screen may be off and locked: a short wake-up is what makes the notification visible now.
        val power = runCatching { context.getSystemService(PowerManager::class.java) }.getOrNull()
        val lock = runCatching {
            @Suppress("DEPRECATION")
            power?.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "Dalil:reminder")
                ?.apply {
                    setReferenceCounted(false)
                    acquire(8_000L)
                }
        }.getOrNull()

        runCatching { ResultNotifier.show(context, context.getString(R.string.notif_reminder_title), text) }
        runCatching { AgentService.instance?.voice?.say(text) }
        runCatching { AgentService.instance?.ledger?.add(LogEntry(System.currentTimeMillis(), "reminder", text.take(120), true)) }
        runCatching { lock?.release() }
        L.i("Dalil", "reminder fired ($id): ${text.take(60)}")
    }
}
