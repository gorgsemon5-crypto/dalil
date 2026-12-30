package com.youssefhossam.dalil

import android.app.Notification
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class NotifItem(
    val key: String,
    val pkg: String,
    val app: String,
    val title: String,
    val text: String,
    val postedAt: Long,
)

/**
 * Opt-in "Phone Brain" Notification Listener.
 * Keeps a small rolling ring buffer of recent notifications in RAM only (never written to disk).
 */
class DalilNotificationService : NotificationListenerService() {

    companion object {
        /** The last time a missing agent service was written down, so the report is not flooded. */
        @Volatile private var lastMissingHookLog = 0L

        /** The live listener, so a reply can read the actions the app itself published. */
        @Volatile var instance: DalilNotificationService? = null
            private set
    }

    /** The notifications on screen right now, newest first. */
    fun live(): List<StatusBarNotification> =
        runCatching { activeNotifications?.sortedByDescending { it.postTime } ?: emptyList() }
            .getOrDefault(emptyList())

    override fun onListenerConnected() {
        instance = this
        PhoneBrain.connected = true
        runCatching {
            activeNotifications?.forEach { record(it) }
        }
    }

    override fun onListenerDisconnected() {
        PhoneBrain.connected = false
        if (instance === this) instance = null
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn?.let { record(it) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn?.let { PhoneBrain.remove(it.key) }
    }

    private fun record(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        val n = sbn.notification ?: return
        if ((n.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        val extras = n.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val big = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val body = big.ifEmpty { extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty() }
        if (title.isEmpty() && body.isEmpty()) return
        val app = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)
        PhoneBrain.add(NotifItem(sbn.key, pkg, app, title.take(80), body.take(260), sbn.postTime))
        runCatching { PhoneBrain.onNotification?.invoke(pkg, title, body) }
        val hook = PhoneBrain.onNotificationKey
        if (hook == null) {
            // Nothing can fire without the agent service, and that is worth seeing in the report.
            val now = System.currentTimeMillis()
            if (now - lastMissingHookLog > 60_000L) {
                lastMissingHookLog = now
                runCatching {
                    ActionLog.of(this).add(
                        LogEntry(now, "autoreply", "AR-0 the agent service is not running; no rule can fire", false),
                    )
                }
            }
        } else {
            runCatching { hook.invoke(sbn.key, pkg, title, body) }
        }
        // Off by default: a card that suggests an answer, never one that sends it.
        val importance = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                val nm = getSystemService(android.app.NotificationManager::class.java)
                n.channelId?.let { nm?.getNotificationChannel(it)?.importance } ?: 0
            } else 0
        }.getOrDefault(0)
        if (Prefs(this).proactiveNudges && NotificationScorer.worthNudging(pkg, title, body, importance)) {
            PhoneBrain.maybeNudge(Nudge(NudgeKind.NOTIF, "$app: " + title.take(40) + " — " + body.take(90)))
        }
    }
}

object PhoneBrain {
    @Volatile var connected = false

    /** Set while the agent service runs: the only way a nudge reaches the screen. */
    @Volatile var onNudge: ((String) -> Unit)? = null

    /** Set while the agent service runs: «قوللي لما…» watches look at each notification through this. */
    @Volatile var onNotification: ((String, String, String) -> Unit)? = null

    /** The same event with the notification key, for anything that must answer once per message. */
    @Volatile var onNotificationKey: ((String, String, String, String) -> Unit)? = null

    private val proactive = ProactiveEngine()

    /** True when a card was actually shown; the limits live in [ProactiveEngine], not here. */
    @Synchronized fun maybeNudge(nudge: Nudge): Boolean {
        val decision = proactive.offer(nudge)
        if (!decision.show) return false
        val show = onNudge ?: return false
        runCatching { show(nudge.text) }
        return true
    }

    fun refusedNudge(kind: NudgeKind) { proactive.refused(kind) }
    private val items = ArrayDeque<NotifItem>()
    private val otpRegex = Regex("""(?<!\d)(\d{4,8})(?!\d)""")
    private val otpHint = Regex("""(?i)\b(code|otp|pin|verify|verification|passcode)\b|رمز|كود|تحقق|تفعيل""")

    @Synchronized fun add(item: NotifItem) {
        items.removeAll { it.key == item.key }
        items.addFirst(item)
        while (items.size > 25) items.removeLast()
    }

    @Synchronized fun remove(key: String) {
        items.removeAll { it.key == key }
    }

    @Synchronized fun recent(limit: Int = 10): List<NotifItem> = items.take(limit)

    fun isEnabled(context: Context): Boolean {
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
        val me = ComponentName(context, DalilNotificationService::class.java).flattenToString()
        return flat.split(':').any { it.equals(me, true) || it.contains(context.packageName) }
    }

    @Synchronized fun latestOtp(): String? {
        val now = System.currentTimeMillis()
        for (n in items) {
            if (now - n.postedAt > 10 * 60_000L) continue
            val combined = "${n.title} ${n.text}"
            if (otpHint.containsMatchIn(combined)) {
                otpRegex.find(combined)?.groupValues?.get(1)?.let { return it }
            }
        }
        return null
    }

    @Synchronized fun formatNotifications(limit: Int = 10): String {
        val list = items.take(limit)
        if (list.isEmpty()) return if (connected) "(no recent notifications)" else "(notification access is off in Dalil settings)"
        val fmt = SimpleDateFormat("HH:mm", Locale.US)
        return list.joinToString("\n") { n ->
            "[${fmt.format(Date(n.postedAt))}] ${n.app}: ${n.title} — ${n.text}"
        }
    }

    fun readClipboard(context: Context): String {
        return runCatching {
            val cm = context.getSystemService(ClipboardManager::class.java)
            val clip = cm?.primaryClip
            if (clip == null || clip.itemCount == 0) "(clipboard is empty)"
            else clip.getItemAt(0)?.coerceToText(context)?.toString()?.trim()?.take(800).orEmpty().ifEmpty { "(clipboard is empty)" }
        }.getOrElse { "(could not read clipboard)" }
    }
}
