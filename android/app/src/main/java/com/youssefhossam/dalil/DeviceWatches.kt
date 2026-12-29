package com.youssefhossam.dalil

import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.io.File

/**
 * «قوللي لما السماعة تفصل» / «لما تتوصل بالعربية»: a watch on a device, not on a person's message.
 *
 * The phone already announces every connect and disconnect; this listens for it, matches the device the
 * user named, and says it once. The matching rules are pure Kotlin, so they are unit tests, and the
 * receiver does nothing except hand the event over.
 */
data class DeviceWatch(
    val id: String,
    val label: String,
    val event: String,
    val fired: Boolean = false,
) {
    fun encode(): String = listOf(id, label, event, if (fired) 1 else 0).joinToString("\t")

    companion object {
        fun decode(raw: String): DeviceWatch? {
            val p = raw.split('\t')
            if (p.size < 4) return null
            val label = p[1].trim()
            if (p[0].isBlank() || label.isEmpty()) return null
            return DeviceWatch(p[0], label, p[2].ifBlank { "disconnect" }, p[3] == "1")
        }
    }
}

class DeviceWatches(private val file: File) {

    fun all(): List<DeviceWatch> = runCatching {
        if (!file.exists()) emptyList() else file.readLines().mapNotNull { DeviceWatch.decode(it) }
    }.getOrDefault(emptyList())

    fun save(watch: DeviceWatch): Boolean = runCatching {
        val kept = all().filterNot { it.id == watch.id }
        file.parentFile?.mkdirs()
        file.writeText((kept + watch).joinToString("\n") { it.encode() })
        true
    }.getOrDefault(false)

    fun delete(id: String): Boolean = runCatching {
        file.writeText(all().filterNot { it.id == id }.joinToString("\n") { it.encode() })
        true
    }.getOrDefault(false)

    companion object {
        fun of(context: Context) = DeviceWatches(File(context.filesDir, "device_watches.txt"))
    }
}

object DeviceEvent {

    private val headset = listOf("سماعه", "السماعه", "هيدفون", "هيدسيت", "headset", "headphones", "earbuds", "buds", "ايربودز")
    private val car = listOf("عربيه", "العربيه", "السياره", "car")
    private val anything = listOf("بلوتوث", "البلوتوث", "bluetooth")

    private val off = listOf("تفصل", "فصلت", "تنقطع", "انقطعت", "تقطع", "تقفل", "disconnect", "تخرج")
    private val on = listOf("تتوصل", "اتوصلت", "توصل", "ترتبط", "connect", "تشتغل")

    /** «قوللي لما السماعة تفصل» → a watch on the headset going away. Null when it is not a device watch. */
    fun parse(spoken: String, now: Long): DeviceWatch? {
        val t = Words.norm(spoken)
        val trigger = listOf("لما", "قوللي", "بلغني", "خبرني", "عرفني", "tell me", "let me know").any { t.contains(it) }
        if (!trigger) return null
        val label = label(t) ?: return null
        val goes = off.any { t.contains(it) }
        val comes = on.any { t.contains(it) }
        val event = when {
            goes && !comes -> "disconnect"
            comes && !goes -> "connect"
            else -> return null
        }
        return DeviceWatch("d$now", label, event)
    }

    /** The device the sentence is about, in the words Dalil will use back. */
    fun label(text: String): String? {
        val t = Words.norm(text)
        return when {
            headset.any { t.contains(it) } -> "السماعة"
            car.any { t.contains(it) } -> "العربية"
            anything.any { t.contains(it) } -> "البلوتوث"
            else -> null
        }
    }

    /**
     * True when the watch the user made is about this device and this event. «السماعة» means any headset
     * the phone announces, which is every A2DP/headset event that is not a car.
     */
    fun matches(watch: DeviceWatch, event: String, deviceName: String): Boolean {
        if (watch.event != event) return false
        val name = Words.norm(deviceName)
        val wanted = Words.norm(watch.label)
        if (wanted.isEmpty()) return false
        return when (wanted) {
            Words.norm("البلوتوث") -> true
            Words.norm("السماعة") -> !car.any { name.contains(it) }
            Words.norm("العربية") -> car.any { name.contains(it) } || name.contains("car")
            else -> name.contains(wanted) || wanted.contains(name)
        }
    }

    /** The device watch that this event satisfies, if any. */
    fun hit(watches: List<DeviceWatch>, event: String, deviceName: String): DeviceWatch? =
        watches.filterNot { it.fired }.firstOrNull { matches(it, event, deviceName) }

    /** The event a broadcast is about, and the name of the device, or null when it is not one we watch. */
    fun of(action: String, state: Int, deviceName: String): Pair<String, String>? {
        val event = when (action) {
            BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
            BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
            -> when (state) {
                2 -> "connect" // STATE_CONNECTED
                0 -> "disconnect" // STATE_DISCONNECTED
                else -> return null
            }
            BluetoothDevice.ACTION_ACL_CONNECTED -> "connect"
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> "disconnect"
            else -> return null
        }
        return event to deviceName
    }
}

/** Registered while the switch is on; it only forwards the event, the service does the rest. */
class DeviceWatchReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val svc = AgentService.instance ?: return
        runCatching { svc.onDeviceEvent(intent) }
    }
}
