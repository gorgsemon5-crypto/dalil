package com.youssefhossam.dalil

import android.content.ComponentName
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.SystemClock
import android.view.KeyEvent

/**
 * Play, pause, skip and "what is playing" for whatever app is making sound right now.
 *
 * It reads the active media sessions the notification listener can already see, so it needs no new
 * permission — only the notification access the user already granted for Phone Brain. When no app is
 * publishing a session it still works, because the phone itself takes a media key: that path needs no
 * permission at all and covers the players that hide their session. It is off in Settings until they
 * turn it on, and it never touches the pill, the executor or any other path.
 */
class MediaKeys(private val svc: AgentService) {

    fun run(cmd: Cmd): Outcome {
        if (!svc.prefs.mediaKeys) return Outcome(false, "media control is off in Dalil settings")
        val action = (cmd.text ?: "").trim().lowercase()
        if (action.isEmpty()) return Outcome(false, "use media play|pause|toggle|next|prev|stop|now")

        val controller = active()
        if (controller == null) {
            // Nothing is publishing a session. A media key is the phone's own channel to whatever plays,
            // so the command still lands instead of answering "nothing is playing" while music is on.
            if (action == "now" || action == "ايه شغال" || action == "شغال ايه") {
                return Outcome(false, if (access()) "nothing is playing right now"
                else "nothing is playing, and notification access is off, so Dalil cannot see the app that is")
            }
            val key = keyCode(action) ?: return Outcome(false, "use media play|pause|toggle|next|prev|stop|now")
            return if (key(key)) Outcome(true, "sent $action to the phone's media")
            else Outcome(false, "no app took the media key; open the player and ask again")
        }

        val state = controller.playbackState?.state ?: PlaybackState.STATE_NONE
        val playing = state == PlaybackState.STATE_PLAYING

        return when (action) {
            "play", "resume", "شغل", "كمل" -> {
                controller.transportControls.play()
                Outcome(true, "playing ${title(controller)}")
            }
            "pause", "وقف", "اقف" -> {
                controller.transportControls.pause()
                Outcome(true, "paused ${title(controller)}")
            }
            "toggle", "بدل" -> {
                if (playing) controller.transportControls.pause() else controller.transportControls.play()
                Outcome(true, (if (playing) "paused " else "playing ") + title(controller))
            }
            "next", "التالي", "بعده" -> {
                controller.transportControls.skipToNext()
                Outcome(true, "next track")
            }
            "prev", "previous", "اللي قبله", "السابق" -> {
                controller.transportControls.skipToPrevious()
                Outcome(true, "previous track")
            }
            "stop", "اقفل" -> {
                controller.transportControls.stop()
                Outcome(true, "stopped")
            }
            "now", "ايه شغال", "شغال ايه" -> Outcome(true, nowPlaying(controller, playing))
            else -> Outcome(false, "use media play|pause|toggle|next|prev|stop|now")
        }
    }

    /** The session that is actually playing, else the first one the system lists. */
    private fun active(): MediaController? = runCatching {
        val manager = svc.getSystemService(android.media.session.MediaSessionManager::class.java) ?: return null
        val listener = ComponentName(svc, DalilNotificationService::class.java)
        val sessions = manager.getActiveSessions(listener)
        sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: sessions.firstOrNull()
    }.getOrNull()

    /** Notification access, which is what lets Dalil see the sessions at all. */
    private fun access(): Boolean = runCatching {
        val nm = svc.getSystemService(android.app.NotificationManager::class.java)
        nm.isNotificationListenerAccessGranted(ComponentName(svc, DalilNotificationService::class.java))
    }.getOrDefault(false)

    private fun keyCode(action: String): Int? = when (action) {
        "play", "resume", "شغل", "كمل", "pause", "وقف", "اقف", "toggle", "بدل" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        "next", "التالي", "بعده" -> KeyEvent.KEYCODE_MEDIA_NEXT
        "prev", "previous", "اللي قبله", "السابق" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        "stop", "اقفل" -> KeyEvent.KEYCODE_MEDIA_STOP
        else -> null
    }

    /** Down and up, the way a headset button arrives; one event alone is ignored by most players. */
    private fun key(code: Int): Boolean = runCatching {
        val am = svc.getSystemService(AudioManager::class.java) ?: return false
        val now = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0))
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0))
        true
    }.getOrDefault(false)

    private fun title(c: MediaController): String =
        c.metadata?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE)?.take(60)
            ?: c.packageName.substringAfterLast('.')

    private fun nowPlaying(c: MediaController, playing: Boolean): String {
        val meta = c.metadata
        val title = meta?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE)
        val artist = meta?.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST)
        val app = runCatching {
            svc.packageManager.getApplicationLabel(svc.packageManager.getApplicationInfo(c.packageName, 0)).toString()
        }.getOrDefault(c.packageName.substringAfterLast('.'))
        return buildString {
            append(if (playing) "Playing" else "Paused")
            if (!title.isNullOrBlank()) append(": ").append(title.take(80))
            if (!artist.isNullOrBlank()) append(" — ").append(artist.take(60))
            append(" (").append(app).append(")")
        }
    }
}
