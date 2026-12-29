package com.youssefhossam.dalil

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The device side: what the user asks for, and what the phone's own broadcast means. */
class DeviceWatchesTest {

    @get:Rule val tmp = TemporaryFolder()
    private val now = 1_767_225_600_000L

    @Test fun aHeadsetDropIsUnderstood() {
        val w = DeviceEvent.parse("قوللي لما السماعة تفصل", now)
        assertNotNull(w)
        assertEquals("disconnect", w!!.event)
        assertEquals("السماعة", w.label)
    }

    @Test fun aCarConnectingIsUnderstood() {
        val w = DeviceEvent.parse("لما تتوصل بالعربية", now)
        assertNotNull(w)
        assertEquals("connect", w!!.event)
        assertEquals("العربية", w.label)
    }

    @Test fun anOrdinarySentenceIsNotAWatch() {
        assertNull(DeviceEvent.parse("افتح واتساب", now))
        // A place watch keeps its own path: «لما أوصل البيت» is not a device.
        assertNull(DeviceEvent.parse("لما أوصل البيت شغّل الكشاف", now))
    }

    @Test fun theBroadcastIsReadTheWayThePhoneSendsIt() {
        assertEquals("connect" to "AirPods", DeviceEvent.of(android.bluetooth.BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED, 2, "AirPods"))
        assertEquals("disconnect" to "AirPods", DeviceEvent.of(android.bluetooth.BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED, 0, "AirPods"))
        assertEquals("disconnect" to "WH-1000XM4", DeviceEvent.of(android.bluetooth.BluetoothDevice.ACTION_ACL_DISCONNECTED, -1, "WH-1000XM4"))
        assertNull(DeviceEvent.of(android.bluetooth.BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED, 1, "AirPods"))
        assertNull(DeviceEvent.of("android.intent.action.SOMETHING_ELSE", 2, "AirPods"))
    }

    @Test fun aHeadsetWatchCatchesAHeadset() {
        val watch = DeviceWatch("1", "السماعة", "disconnect")
        assertNotNull(DeviceEvent.hit(listOf(watch), "disconnect", "AirPods Pro"))
        assertNull(DeviceEvent.hit(listOf(watch), "connect", "AirPods Pro"))
    }

    @Test fun aWatchIsSaidOnceThenStops() {
        val watch = DeviceWatch("1", "السماعة", "connect", fired = true)
        assertNull(DeviceEvent.hit(listOf(watch), "connect", "AirPods"))
    }

    @Test fun theStoreKeepsAndDropsAWatch() {
        val store = DeviceWatches(java.io.File(tmp.newFolder(), "d.tsv"))
        assertTrue(store.save(DeviceWatch("d1", "السماعة", "disconnect")))
        assertEquals(1, store.all().size)
        assertEquals("disconnect", store.all().first().event)
        assertTrue(store.delete("d1"))
        assertTrue(store.all().isEmpty())
    }
}
