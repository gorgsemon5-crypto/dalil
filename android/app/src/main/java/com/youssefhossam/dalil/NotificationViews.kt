package com.youssefhossam.dalil

import android.app.PendingIntent
import android.content.Context
import android.view.View
import android.widget.RemoteViews

/**
 * The notification's own layout, drawn by us instead of the system's default row.
 *
 * Three designs live side by side; [style] picks the one that ships, so switching is a single line.
 * What the system draws itself (the card's corners, the app name and time above the card) stays the
 * system's; everything inside the card is ours.
 *
 * Only RemoteViews-safe views are used: LinearLayout, TextView, ImageView, View. No custom views, no
 * ConstraintLayout - the host inflates these in its own process, so the whitelist is the rule.
 */
object NotificationViews {

    enum class Style { SIMPLE, BRAND, TALL }

    enum class State { LISTENING, THINKING, DONE }

    /** The design that ships. Switching to another is this one line; all three layouts are already in res. */
    val style = Style.SIMPLE

    class Views(val content: RemoteViews, val big: RemoteViews?)

    fun build(
        context: Context,
        state: State,
        title: String,
        status: String,
        detail: String?,
        end: PendingIntent?,
        open: PendingIntent?,
        chosen: Style = style,
    ): Views? = runCatching {
        val views = when (chosen) {
            Style.SIMPLE -> Views(
                row(context, R.layout.notification_dalil_simple, title, status, end, open),
                rowBig(context, title, status, detail, end, open),
            )

            Style.BRAND -> Views(
                brand(context, R.layout.notification_dalil_brand, state, title, status, null, end, open),
                brand(context, R.layout.notification_dalil_brand_big, state, title, status, detail, end, open),
            )

            Style.TALL -> Views(
                row(context, R.layout.notification_dalil_tall_compact, title, status, end, open),
                tall(context, title, status, detail, end, open),
            )
        }
        views
    }.getOrNull()

    /** The plain row: logo, name, state, and the end pill when there is something to end. */
    private fun row(
        context: Context,
        layout: Int,
        title: String,
        status: String,
        end: PendingIntent?,
        open: PendingIntent?,
    ): RemoteViews {
        val v = RemoteViews(context.packageName, layout)
        // One line only: the app's name is already in the notification header, so it is not repeated here.
        v.setTextViewText(R.id.notif_status, status)
        if (end != null) {
            v.setTextViewText(R.id.notif_action, context.getString(R.string.notif_action_end))
        } else {
            v.setViewVisibility(R.id.notif_action, View.GONE)
        }
        clicks(v, end, open)
        return v
    }

    /** The plain row, expanded: the same shape with the line of detail under it. */
    private fun rowBig(
        context: Context,
        title: String,
        status: String,
        detail: String?,
        end: PendingIntent?,
        open: PendingIntent?,
    ): RemoteViews {
        val v = row(context, R.layout.notification_dalil_simple_big, title, status, end, open)
        if (detail.isNullOrBlank()) {
            v.setViewVisibility(R.id.notif_detail, View.GONE)
        } else {
            v.setTextViewText(R.id.notif_detail, detail)
        }
        return v
    }

    /** The brand row: same shape, plus the coloured dot that says what the service is doing. */
    private fun brand(
        context: Context,
        layout: Int,
        state: State,
        title: String,
        status: String,
        detail: String?,
        end: PendingIntent?,
        open: PendingIntent?,
    ): RemoteViews {
        val v = RemoteViews(context.packageName, layout)
        // One line only: the app's name is already in the notification header, so it is not repeated here.
        v.setTextViewText(R.id.notif_status, status)
        v.setInt(R.id.notif_dot, "setBackgroundResource", dotFor(state))
        if (detail.isNullOrBlank()) {
            v.setViewVisibility(R.id.notif_detail, View.GONE)
        } else {
            v.setTextViewText(R.id.notif_detail, detail)
        }
        if (end != null) {
            v.setTextViewText(R.id.notif_action, context.getString(R.string.notif_action_end))
        } else {
            v.setViewVisibility(R.id.notif_action, View.GONE)
        }
        clicks(v, end, open)
        return v
    }

    /** The tall card: logo on top, name and state under it, open and end at the bottom. */
    private fun tall(
        context: Context,
        title: String,
        status: String,
        detail: String?,
        end: PendingIntent?,
        open: PendingIntent?,
    ): RemoteViews {
        val v = RemoteViews(context.packageName, R.layout.notification_dalil_tall)
        v.setTextViewText(R.id.notif_title, title)
        v.setTextViewText(R.id.notif_status, status)
        if (detail.isNullOrBlank()) {
            v.setViewVisibility(R.id.notif_detail, View.GONE)
        } else {
            v.setTextViewText(R.id.notif_detail, detail)
        }
        if (end != null) {
            v.setTextViewText(R.id.notif_action, context.getString(R.string.notif_action_end))
        } else {
            v.setViewVisibility(R.id.notif_action, View.GONE)
        }
        if (open == null) v.setViewVisibility(R.id.notif_open, View.GONE)
        clicks(v, end, open)
        return v
    }

    private fun clicks(v: RemoteViews, end: PendingIntent?, open: PendingIntent?) {
        if (end != null) v.setOnClickPendingIntent(R.id.notif_action, end)
        if (open != null) v.setOnClickPendingIntent(R.id.notif_root, open)
    }

    private fun dotFor(state: State): Int = when (state) {
        State.LISTENING -> R.drawable.notif_dot_listen
        State.THINKING -> R.drawable.notif_dot_think
        State.DONE -> R.drawable.notif_dot_done
    }
}
