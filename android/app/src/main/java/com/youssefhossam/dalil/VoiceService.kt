package com.youssefhossam.dalil

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** A foreground service of type microphone / mediaProjection so Android lets Dalil listen and capture while another app is in front. */
class VoiceService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        projectionFgsReady.value = false
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_END) {
            AgentService.instance?.endSession("notification")
            stopSelf()
            return START_NOT_STICKY
        }
        val res = Strings.of(this, Prefs(this))
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, res.getString(R.string.notif_channel_session), NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val end = PendingIntent.getService(this, 1, Intent(this, VoiceService::class.java).setAction(ACTION_END), PendingIntent.FLAG_IMMUTABLE)
        val views = NotificationViews.build(
            this,
            NotificationViews.State.LISTENING,
            res.getString(R.string.app_name),
            res.getString(R.string.notif_state_listening),
            res.getString(R.string.notif_listening_text),
            end,
            open,
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification_logo)
            .apply { NotificationLogo.bitmap(this@VoiceService)?.let { setLargeIcon(it) } }
            .setContentTitle(res.getString(R.string.notif_listening_title))
            .setContentText(res.getString(R.string.notif_listening_text))
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, res.getString(R.string.notif_action_end), end).build())
            .setOngoing(true)
            .apply {
                views?.let { setCustomContentView(it.content) }
                views?.big?.let { setCustomBigContentView(it) }
            }
            .build()
        val wantProjection = intent?.getBooleanExtra(EXTRA_WITH_PROJECTION, false) == true
        val hasMic = checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
        var fgType = 0
        if (hasMic) fgType = fgType or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        if (wantProjection) fgType = fgType or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        if (fgType == 0) {
            L.i("Dalil", "voice service not started: neither microphone permission nor screen projection active")
            stopSelf()
            return START_NOT_STICKY
        }
        var started = false
        runCatching { startForeground(1, notification, fgType) }
            .onSuccess {
                started = true
                projectionFgsReady.value = wantProjection
            }
            .onFailure {
                projectionFgsReady.value = false
                L.i("Dalil", "voice service failed with type=$fgType (${it.message}); retrying mic-only")
                if (hasMic && wantProjection) {
                    runCatching { startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) }
                        .onSuccess { started = true }
                        .onFailure { stopSelf() }
                } else {
                    stopSelf()
                }
            }
        // The system may kill this while the user still wants it listening; asking for a restart is the
        // difference between "Dalil is on all day" and "Dalil is on until Samsung decides otherwise".
        return if (started) START_STICKY else START_NOT_STICKY
    }

    companion object {
        const val CHANNEL = "session"
        const val ACTION_END = "com.youssefhossam.dalil.END"
        const val EXTRA_WITH_PROJECTION = "with_projection"
        val projectionFgsReady = MutableStateFlow(false)

        suspend fun awaitProjectionReady(timeoutMs: Long = 2_500L): Boolean {
            if (projectionFgsReady.value) return true
            return withTimeoutOrNull(timeoutMs) { projectionFgsReady.first { it } } == true
        }
    }
}
