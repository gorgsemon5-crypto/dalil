package com.youssefhossam.dalil

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.media.ImageReader
import android.os.Build
import android.os.IBinder
import java.io.File

/**
 * «صوّر»: a photo taken by Dalil itself, with the phone in a pocket.
 *
 * Android will not let an app use the camera quietly: from Android 11 a camera in the background needs a
 * foreground service of type camera, with a notification the user can see. So that is exactly what this
 * is — a service that shows a notification, takes one picture, and stops. It says so out loud in the
 * answer, and it says when the phone refused.
 *
 * The camera permission is the one the torch already asked for; without it, nothing is taken.
 */
object CameraCapture {

    /** Where the last picture went, or the reason it did not. */
    @Volatile var lastPath: String? = null
        private set

    @Volatile var lastError: String? = null
        private set

    fun clear() {
        lastPath = null
        lastError = null
    }

    fun ok(path: String) {
        lastPath = path
        lastError = null
    }

    fun fail(reason: String) {
        lastError = reason
    }

    fun captures(context: Context): File = File(context.filesDir, "captures").apply { mkdirs() }
}

class CameraService : Service() {

    private var device: CameraDevice? = null
    private var reader: ImageReader? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundWithNotice()
        if (checkSelfPermission(android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            CameraCapture.fail("the camera permission is not granted to Dalil")
            stopSelf()
            return START_NOT_STICKY
        }
        runCatching { open() }.onFailure {
            CameraCapture.fail(it.message ?: it.javaClass.simpleName)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startForegroundWithNotice() {
        val channelId = "camera"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm?.getNotificationChannel(channelId) == null) {
                nm?.createNotificationChannel(
                    NotificationChannel(channelId, getString(R.string.camera_channel), NotificationManager.IMPORTANCE_LOW),
                )
            }
        }
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }.apply { NotificationLogo.bitmap(this@CameraService)?.let { setLargeIcon(it) } }
            .setContentTitle(getString(R.string.camera_notice_title))
            .setContentText(getString(R.string.camera_notice_text))
            .setSmallIcon(R.drawable.ic_notification_logo)
            .apply {
                NotificationViews.build(
                    this@CameraService,
                    NotificationViews.State.THINKING,
                    getString(R.string.camera_notice_title),
                    getString(R.string.notif_state_thinking),
                    getString(R.string.camera_notice_text),
                    null,
                    null,
                )?.let { setCustomContentView(it.content) }
            }
            .build()
        startForeground(NOTIFICATION_ID, notification)
    }

    private fun open() {
        val manager = getSystemService(CameraManager::class.java) ?: run {
            CameraCapture.fail("this phone reports no camera service")
            stopSelf()
            return
        }
        val id = manager.cameraIdList.firstOrNull { it == "0" } ?: manager.cameraIdList.firstOrNull()
        if (id == null) {
            CameraCapture.fail("this phone has no camera")
            stopSelf()
            return
        }
        val imageReader = ImageReader.newInstance(WIDTH, HEIGHT, ImageFormat.JPEG, 1)
        reader = imageReader
        imageReader.setOnImageAvailableListener({ r ->
            val image = r.acquireLatestImage()
            if (image != null) {
                runCatching {
                    val bytes = image.planes[0].buffer.let { buf ->
                        ByteArray(buf.remaining()).also { buf.get(it) }
                    }
                    val file = File(CameraCapture.captures(this), "photo-${System.currentTimeMillis()}.jpg")
                    file.writeBytes(bytes)
                    CameraCapture.ok(file.absolutePath)
                }.onFailure { CameraCapture.fail(it.message ?: "could not save the picture") }
                image.close()
            }
            finish()
        }, null)
        @Suppress("MissingPermission")
        manager.openCamera(id, object : CameraDevice.StateCallback() {
            override fun onOpened(camera: CameraDevice) {
                device = camera
                runCatching {
                    camera.createCaptureSession(
                        listOf(imageReader.surface),
                        object : CameraCaptureSession.StateCallback() {
                            override fun onConfigured(session: CameraCaptureSession) {
                                runCatching {
                                    val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                                        addTarget(imageReader.surface)
                                    }.build()
                                    session.capture(request, null, null)
                                }.onFailure {
                                    CameraCapture.fail(it.message ?: "the camera refused the capture")
                                    finish()
                                }
                            }

                            override fun onConfigureFailed(session: CameraCaptureSession) {
                                CameraCapture.fail("the camera could not set up a capture")
                                finish()
                            }
                        },
                        null,
                    )
                }.onFailure {
                    CameraCapture.fail(it.message ?: "the camera could not start")
                    finish()
                }
            }

            override fun onDisconnected(camera: CameraDevice) {
                CameraCapture.fail("the camera is open in another app")
                finish()
            }

            override fun onError(camera: CameraDevice, error: Int) {
                CameraCapture.fail("the camera failed (error $error)")
                finish()
            }
        }, null)
    }

    private fun finish() {
        runCatching { reader?.close() }
        runCatching { device?.close() }
        reader = null
        device = null
        stopSelf()
    }

    override fun onDestroy() {
        runCatching { reader?.close() }
        runCatching { device?.close() }
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 4712
        private const val WIDTH = 1280
        private const val HEIGHT = 720
    }
}
