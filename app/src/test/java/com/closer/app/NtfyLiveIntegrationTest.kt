package com.closer.app

import com.closer.app.backend.MemberInit
import com.closer.app.backend.relay.CodeGenerator
import com.closer.app.backend.relay.LiveRelayBackend
import com.closer.app.data.GeoPoint
import com.closer.app.data.LocationSample
import com.closer.app.location.DistanceMath
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * End-to-end integration test verifying that two independent clients
 * pair and stream coordinates in real time over the global public relay (ntfy.sh).
 */
class NtfyLiveIntegrationTest {

    private val publicRelayUrl = "https://ntfy.sh"

    private fun isNtfyReachable(): Boolean = try {
        val conn = java.net.URL(publicRelayUrl).openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 1500
        conn.readTimeout = 1500
        conn.requestMethod = "HEAD"
        conn.responseCode in 200..399
    } catch (_: Throwable) {
        false
    }

    @Test
    fun testLiveDualDevicePairingAndProximitySyncOverPublicRelay() = runBlocking {
        // Opt-in only: this hits a public third-party relay and posts test data.
        assumeTrue(
            "Set CLOSER_LIVE_NTFY_TEST=1 to run the live ntfy.sh integration test",
            System.getenv("CLOSER_LIVE_NTFY_TEST") == "1",
        )
        assumeTrue("Public ntfy.sh relay unreachable (offline mode)", isNtfyReachable())
        val clientDev = LiveRelayBackend(explicitBaseUrl = publicRelayUrl)
        val clientNandhini = LiveRelayBackend(explicitBaseUrl = publicRelayUrl)

        // 1. Dev creates couple
        val devState = clientDev.createCouple(MemberInit(name = "Dev", colorIndex = 0))
        assertNotNull(devState.code)
        assertEquals(8, devState.code.length)
        assertEquals("Dev", devState.me.name)
        assertNull("Partner must be null before join", devState.partner)

        // 2. Nandhini joins using the 8-character code
        val nanState = clientNandhini.joinCouple(devState.code, MemberInit(name = "Nandhini", colorIndex = 1))
        assertEquals("Nandhini", nanState.me.name)
        assertNotNull("Nandhini must see Dev as partner", nanState.partner)
        assertEquals("Dev", nanState.partner?.name)

        // 3. Dev observes couple and sees Nandhini attached
        val devObserved = withTimeout(10_000) {
            clientDev.observeCouple(devState.coupleId, devState.me.uid)
                .first { it?.partner != null }
        }
        assertNotNull(devObserved)
        assertEquals("Nandhini", devObserved?.partner?.name)

        // 4. Test Co-Location: Nandhini and Dev are 1.5 meters apart
        val devLocation = LocationSample(GeoPoint(12.971600, 77.594600), 2.0f, System.currentTimeMillis())
        val nanLocation = LocationSample(GeoPoint(12.971614, 77.594600), 2.0f, System.currentTimeMillis())

        clientDev.pushLocation(devState.coupleId, devState.me.uid, devLocation)
        clientNandhini.pushLocation(devState.coupleId, nanState.me.uid, nanLocation)

        // 5. Verify Dev receives Nandhini's location and distance is < 10m.
        // Wait for a complete fold: over the public relay, replayed messages can
        // arrive in either order, so one intermediate emission may hold only
        // half the locations.
        val updatedDev = withTimeout(10_000) {
            clientDev.observeCouple(devState.coupleId, devState.me.uid)
                .first { it?.partner?.lastLocation != null && it.me.lastLocation != null }
        }
        assertNotNull(updatedDev?.partner?.lastLocation)
        val dist = DistanceMath.haversineM(
            updatedDev!!.me.lastLocation!!.point,
            updatedDev.partner!!.lastLocation!!.point
        )
        assertTrue("Distance must be < 10m for co-located devices, was: $dist", dist < 10.0)
    }
}
