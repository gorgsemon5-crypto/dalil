package com.youssefhossam.dalil

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/**
 * «خلّص وهو في جيبك»: telling the user a task finished when they are not looking at the screen.
 *
 * While the phone is in hand the overlay says it. When the screen is off or the app is not in front, a
 * notification is the only honest way to land the result — otherwise the work is done and nobody knows.
 * One line, the same words the card would show, and nothing else.
 */
object ResultNotifier {

    const val CHANNEL = "results"
    const val ID = 77

    /** A notification is right when the user cannot see the screen; otherwise the overlay already told them. */
    fun shouldNotify(screenOn: Boolean, appInFront: Boolean): Boolean = !screenOn || !appInFront

    fun ensureChannel(context: Context) {
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL, "Dalil results", NotificationManager.IMPORTANCE_DEFAULT),
                )
            }
        }
    }

    /** Posts the result. Returns false when it could not be shown (no permission, no manager). */
    fun show(context: Context, title: String, text: String): Boolean = runCatching {
        ensureChannel(context)
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val pending = open?.let {
            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val views = NotificationViews.build(
            context,
            NotificationViews.State.DONE,
            title.take(60),
            context.getString(R.string.notif_state_done),
            text.take(400),
            null,
            pending,
        )
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification_logo)
            .apply { NotificationLogo.bitmap(context)?.let { setLargeIcon(it) } }
            .setContentTitle(title.take(60))
            .setContentText(text.take(160))
            .setStyle(Notification.BigTextStyle().bigText(text.take(400)))
            .setAutoCancel(true)
            // A reminder is worth seeing on a locked screen, which is where the phone usually is.
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .apply { pending?.let { setContentIntent(it) } }
            .apply {
                views?.let { setCustomContentView(it.content) }
                views?.big?.let { setCustomBigContentView(it) }
            }
            .build()
        context.getSystemService(NotificationManager::class.java)?.notify(ID, notification)
        true
    }.getOrDefault(false)
}
