package com.youssefhossam.dalil

import android.content.ComponentName
import android.media.session.MediaController
import android.media.session.PlaybackState

/**
 * Play, pause, skip and "what is playing" for whatever app is making sound right now.
 *
 * It reads the active media sessions the notification listener can already see, so it needs no new
 * permission — only the notification access the user already granted for Phone Brain. It is off in
 * Settings until they turn it on, and it never touches the pill, the executor or any other path: the
 * command it answers is new and nothing else calls it.
 */
class MediaKeys(private val svc: AgentService) {

    fun run(cmd: Cmd): Outcome {
        if (!svc.prefs.mediaKeys) return Outcome(false, "media control is off in Dalil settings")
        val action = (cmd.text ?: "").trim().lowercase()
        if (action.isEmpty()) return Outcome(false, "use media play|pause|toggle|next|prev|stop|now")
        val controller = active() ?: return Outcome(false, "nothing is playing, or notification access is off")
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
