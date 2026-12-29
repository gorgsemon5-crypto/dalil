package com.youssefhossam.dalil

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRouter2
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build

/**
 * «إيه المتصل» و«حوّل الصوت»: what is attached to the phone right now, and which speaker the sound
 * should come out of.
 *
 * Everything here is public API and read only unless the user asks for a change: `AudioManager` for the
 * outputs, the Bluetooth profile list for what is connected, and the connectivity transport for the
 * network. Where Android does not allow something it says so instead of pretending: connecting or
 * disconnecting a paired headset from an app is not public API, so that command opens the Bluetooth panel
 * and says that is what it did.
 *
 * Off in Settings until the user turns it on, and it needs only BLUETOOTH_CONNECT to read.
 */
class Devices(private val svc: AgentService) {

    /** Reading Bluetooth needs this on 12+; below that the old permissions are granted at install. */
    fun allowed(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            svc.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun audio(): AudioManager? = runCatching { svc.getSystemService(AudioManager::class.java) }.getOrNull()

    /** What is connected, in words a person would use. */
    fun describe(): Outcome {
        if (!svc.prefs.deviceAware) return Outcome(false, "device awareness is off in Dalil settings")
        val lines = ArrayList<String>()

        val am = audio()
        val outs = runCatching { am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.toList() }.getOrNull().orEmpty()
        val currentId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { am?.communicationDevice?.id }.getOrNull()
        } else {
            null
        }
        val current = outs.firstOrNull { it.id == currentId }
        lines += "audio out: " + (current?.let { label(it) } ?: "the phone decides")
        outs.map { label(it) }.distinct().filter { it != (current?.let { label(it) }) }.forEach { lines += "also: $it" }

        val paired = connectedBluetooth()
        if (outs.none { it.type in bluetoothTypes } && paired.isEmpty()) {
            lines += "no headset or speaker is connected"
        }
        paired.forEach { lines += "bluetooth: $it" }
        if (paired.isNotEmpty()) lines += "headset battery: not readable on this Android version"

        network().let { lines += "network: $it" }
        return Outcome(true, lines.joinToString("\n"))
    }

    /**
     * «حوّل الصوت للتليفون / للسماعة». Communication audio can be moved with public API; media routing is
     * the app's own choice, so it is attempted through the system media router and reported honestly.
     */
    fun route(target: String): Outcome {
        if (!svc.prefs.deviceAware) return Outcome(false, "device awareness is off in Dalil settings")
        val want = target.trim().lowercase()
        if (want.isEmpty() || want == "out" || want == "list" || want == "now") return describe()
        val am = audio() ?: return Outcome(false, "this phone did not give Dalil an audio service")
        val outs = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.toList() }.getOrNull().orEmpty()

        val pick = when (want) {
            "phone", "mobile", "التليفون", "الموبايل" ->
                outs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                    ?: outs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            "speaker", "سبيكر", "الاسبيكر" -> outs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            "headset", "headphones", "bluetooth", "السماعة", "سماعة" ->
                outs.firstOrNull { it.type in bluetoothTypes }
                    ?: outs.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET }
                    ?: outs.firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
            else -> null
        } ?: return Outcome(false, "no «$want» output is connected right now; ask «devices» to see what is")

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return Outcome(false, "switching the audio output needs Android 12 or newer on this phone")
        }
        val moved = runCatching { am.setCommunicationDevice(pick) }.getOrDefault(false)
        val media = moveMedia(pick)
        val said = buildString {
            append(if (moved) "call audio is on ${label(pick)}" else "the phone would not move call audio to ${label(pick)}")
            append(if (media) "; media moved too" else "; media apps still choose their own output")
        }
        return Outcome(moved, said)
    }

    /**
     * «وصل السماعة» / «اقطع البلوتوث». Android does not expose connect or disconnect for a paired headset
     * to an ordinary app (the classic connect needs a hidden API, BLE connectGatt needs a GATT service and
     * is not the same thing), so this opens the Bluetooth panel and says exactly that. Pretending otherwise
     * would be a command that never does anything.
     */
    fun bluetoothPanel(action: String): Outcome {
        if (!svc.prefs.deviceAware) return Outcome(false, "device awareness is off in Dalil settings")
        val opened = runCatching {
            svc.startActivity(
                android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            true
        }.getOrDefault(false)
        if (!opened) return Outcome(false, "could not open the Bluetooth panel on this phone")
        val paired = connectedBluetooth()
        val state = if (paired.isEmpty()) "nothing is connected right now" else "connected: " + paired.joinToString(", ")
        return Outcome(
            true,
            "connecting or dropping a headset is not something an app is allowed to do, so the Bluetooth " +
                "panel is open: $state. Pick the device there.",
        )
    }

    /** Best effort on the media stream: the system router takes a route when one matches the device. */
    private fun moveMedia(pick: AudioDeviceInfo): Boolean = runCatching {
        val router = MediaRouter2.getInstance(svc)
        val route = router.routes.firstOrNull { r ->
            r.description?.toString()?.contains(label(pick), ignoreCase = true) == true
        } ?: return false
        router.transferTo(route)
        true
    }.getOrDefault(false)

    /** Paired-and-connected Bluetooth devices, or an empty list when the permission is not there. */
    fun connectedBluetooth(): List<String> {
        // Written out rather than through allowed(), because lint and the platform both want the check here.
        val canRead = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            svc.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        if (!canRead) return emptyList()
        return runCatching {
            val manager = svc.getSystemService(BluetoothManager::class.java) ?: return emptyList()
            val adapter: BluetoothAdapter = manager.adapter ?: return emptyList()
            val devices = LinkedHashMap<String, BluetoothDevice>()
            for (profile in listOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET, BluetoothProfile.GATT)) {
                manager.getConnectedDevices(profile).orEmpty().forEach { d -> devices[d.address] = d }
            }
            devices.values.map { d ->
                val name = runCatching { d.name }.getOrNull()?.takeIf { it.isNotBlank() }
                    ?: "a device with no name"
                "$name (${addressTail(d)})"
            }
        }.getOrDefault(emptyList())
    }

    private fun addressTail(d: BluetoothDevice): String =
        runCatching { d.address.takeLast(5) }.getOrDefault("")

    /** Wi-Fi or mobile data, from the transport the phone is actually using. */
    fun network(): String = runCatching {
        val cm = svc.getSystemService(ConnectivityManager::class.java) ?: return "unknown"
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "offline"
        when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "bluetooth tethering"
            else -> "connected"
        }
    }.getOrDefault("unknown")

    companion object {
        val bluetoothTypes = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
        )

        /** The phone's own words for an output, so the answer reads like a person said it. */
        fun label(d: AudioDeviceInfo): String = when (d.type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "the phone's speaker"
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "the phone"
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER -> {
                val name = runCatching { d.productName?.toString() }.getOrNull()
                if (name.isNullOrBlank()) "a bluetooth headset" else "bluetooth: $name"
            }
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "wired headphones"
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> "usb audio"
            AudioDeviceInfo.TYPE_HEARING_AID -> "a hearing aid"
            else -> "an audio output (type ${d.type})"
        }

        /** «قوللي لما السماعة تفصل» is a different capability; this is only the reading side. */
        fun contextOf(svc: Context): Devices? =
            if (svc is AgentService) Devices(svc) else null
    }
}
