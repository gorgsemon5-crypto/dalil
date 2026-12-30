package com.youssefhossam.dalil

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * After a restart, bring back the session the user left on.
 *
 * An accessibility service is started by the system itself, so this receiver does not start one: it waits
 * for the one the system already runs, and asks it to reopen the session. When the system has not brought
 * the service up yet, the session is left to [AgentService]'s own watcher, which retries every minute.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != "android.intent.action.QUICKBOOT_POWERON" &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        val prefs = Prefs(context)
        L.init(context.filesDir)
        // Alarms do not survive a restart; every reminder still inside its window is armed again.
        runCatching { ReminderAlarm.rescheduleAll(context) }
        L.i("Dalil", "boot: $action received; the session was ${if (prefs.sessionWanted) "wanted" else "off"}")
        val service = AgentService.instance ?: run {
            L.i("Dalil", "boot: the accessibility service is not up yet; its watcher will resume the session")
            return
        }
        runCatching { service.resumeAfterBoot() }
            .onFailure { L.w("Dalil", "boot: could not resume the session: ${it.message}") }
    }
}
