package com.closer.app

import android.app.Application
import android.os.Bundle
import android.appwidget.AppWidgetManager
import com.closer.app.backend.relay.LiveRelayBackend
import com.closer.app.backend.relay.NtfyState
import com.closer.app.backend.relay.RelayJson
import com.closer.app.backend.relay.RelayOutbox
import com.closer.app.backend.relay.RelayServer
import com.closer.app.backend.MemberInit
import com.closer.app.data.CoupleState
import com.closer.app.data.DeepLinkParser
import com.closer.app.data.GeoPoint
import com.closer.app.data.LocationSample
import com.closer.app.data.MemberProfile
import com.closer.app.data.SnapshotStore
import com.closer.app.data.WidgetSnapshot
import com.closer.app.location.DistanceMath
import com.closer.app.widget.WidgetMapper
import com.closer.app.widget.WidgetSize
import com.closer.app.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BugHuntRegressionTest {

    @Test
    fun `deep link parser decodes percent-encoded spaces cleanly`() {
        assertEquals("ABCD1234", DeepLinkParser.extractCodeFromUriString("closer://pair?code=ABCD%201234"))
        assertEquals("ABCD1234", DeepLinkParser.extractCodeFromText("Join me: closer://pair?code=ABCD%201234"))
    }

    @Test
    fun `ntfy state ignores malformed loc, null avatar strings, clock skew, and replayed create`() {
        val state = NtfyState("ABCD1234")
        state.apply(
            JSONObject()
                .put("action", "create")
                .put("uid", "u1")
                .put("name", "Maya")
                .put("colorIndex", 0)
                .put("avatarId", JSONObject.NULL),
            serverTimeSec = 100L,
        )
        assertNull(state.creator?.avatarId)

        // Profile edit should survive a replayed create message.
        state.apply(
            JSONObject()
                .put("action", "profile")
                .put("uid", "u1")
                .put("name", "Maya Rose")
                .put("colorIndex", 2)
                .put("avatarId", "bunny")
                .put("updatedAtMs", 5_000L),
            serverTimeSec = 110L,
        )
        state.apply(
            JSONObject()
                .put("action", "create")
                .put("uid", "u1")
                .put("name", "Maya")
                .put("colorIndex", 0)
                .put("avatarId", JSONObject.NULL),
            serverTimeSec = 100L,
        )
        assertEquals("Maya Rose", state.creator?.name)
        assertEquals("bunny", state.creator?.avatarId)

        // Malformed loc must not crash or corrupt state.
        state.apply(JSONObject().put("action", "loc").put("uid", "u1").put("point", JSONObject.NULL))
        assertNull(state.creator?.lastLocation)

        // Server time orders radius across skewed device clocks.
        state.apply(
            JSONObject()
                .put("action", "join")
                .put("uid", "u2")
                .put("name", "Leo")
                .put("colorIndex", 4),
            serverTimeSec = 120L,
        )
        state.apply(
            JSONObject().put("action", "radius").put("uid", "u1").put("radiusM", 500).put("updatedAtMs", 9_999_999L),
            serverTimeSec = 130L,
        )
        state.apply(
            JSONObject().put("action", "radius").put("uid", "u2").put("radiusM", 100).put("updatedAtMs", 1_000L),
            serverTimeSec = 140L,
        )
        assertEquals(100, state.radius)
    }

    @Test
    fun `relay json treats JSON null avatarId as kotlin null`() {
        val m = RelayJson.memberFromJson(
            JSONObject()
                .put("uid", "u1")
                .put("name", "Alex")
                .put("avatarId", JSONObject.NULL)
                .put("nudgeType", JSONObject.NULL),
        )
        assertNull(m.avatarId)
        assertNull(m.lastNudgeType)
    }

    @Test
    fun `relay outbox isolates baseUrl, removes couple entries, drops corrupt items, keeps concurrent duplicate`() = runBlocking {
        var raw: String? = null
        val outbox = RelayOutbox(loadRaw = { raw }, saveRaw = { raw = it })

        outbox.enqueue("c1", "nudge", JSONObject().put("nudgeType", "miss_you"), targetBaseUrl = "https://relay-a")
        outbox.enqueue("c2", "loc", JSONObject().put("lat", 1.0), targetBaseUrl = "https://relay-b")
        assertEquals(2, outbox.pendingCount)

        // Flushing relay-a must leave relay-b untouched, and a second identical nudge added mid-flush must survive.
        val seen = mutableListOf<String>()
        outbox.flush(activeBaseUrl = "https://relay-a") { coupleId, kind, _ ->
            seen.add("$coupleId:$kind")
            outbox.enqueue("c1", "nudge", JSONObject().put("nudgeType", "miss_you"), targetBaseUrl = "https://relay-a")
        }
        assertEquals(listOf("c1:nudge"), seen)
        assertEquals(2, outbox.pendingCount)

        outbox.removeForCouple("c1")
        assertEquals(1, outbox.pendingCount)
    }

    @Test
    fun `distance smooth reports newest accuracy rather than optimistic min`() {
        val samples = listOf(
            LocationSample(GeoPoint(10.0, 20.0), accuracyM = 5f, timestampMs = 1_000L),
            LocationSample(GeoPoint(10.0, 20.0), accuracyM = 45f, timestampMs = 2_000L),
            LocationSample(GeoPoint(10.0, 20.0), accuracyM = 50f, timestampMs = 3_000L),
        )
        val smoothed = DistanceMath.smooth(samples)
        assertNotNull(smoothed)
        assertEquals(50f, smoothed!!.accuracyM, 0.01f)
    }

    @Test
    fun `widget mapper marks solo invite room as not paired`() {
        val me = MemberProfile("u1", "Maya", 0)
        val solo = CoupleState("c1", "ABCD1234", 200, me, partner = null)
        assertFalse(WidgetMapper.fromState(solo).paired)

        val paired = solo.copy(partner = MemberProfile("u2", "Leo", 3))
        assertTrue(WidgetMapper.fromState(paired).paired)
    }

    @Test
    fun `snapshot store safely ignores NaN and Infinity metrics`() {
        val app = RuntimeEnvironment.getApplication()
        val store = SnapshotStore(app)
        store.save(WidgetSnapshot(paired = true, distanceM = Double.NaN, myAccuracyM = Float.POSITIVE_INFINITY))
        val loaded = store.load()
        assertTrue(loaded.paired)
        assertNull(loaded.distanceM)
        assertNull(loaded.myAccuracyM)
    }

    @Test
    fun `widget updater keeps 200dp width in 2x3 layout`() {
        val opts200 = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 200)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 120)
        }
        assertEquals(WidgetSize.SIZE_2x3, WidgetUpdater.resolveSize(opts200, WidgetSize.SIZE_2x3))

        val opts280 = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 280)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 120)
        }
        assertEquals(WidgetSize.SIZE_4x2, WidgetUpdater.resolveSize(opts280, WidgetSize.SIZE_4x3))
    }

    @Test
    fun `relay server unpair never sends ex-partner state as me`() = runBlocking {
        val server = RelayServer(requestedPort = 0)
        server.start()
        try {
            val clientA = LiveRelayBackend(explicitBaseUrl = server.baseUrl)
            val clientB = LiveRelayBackend(explicitBaseUrl = server.baseUrl)
            val created = clientA.createCouple(MemberInit("Alice", 0))
            val joined = clientB.joinCouple(created.code, MemberInit("Bob", 2))

            val eventsForA = mutableListOf<CoupleState?>()
            val collectJob = launch(Dispatchers.IO) {
                clientA.observeCouple(created.coupleId, created.me.uid).collect { eventsForA.add(it) }
            }
            // Wait for initial event
            withTimeoutOrNull(2_000L) {
                clientA.observeCouple(created.coupleId, created.me.uid).first { it?.partner != null }
            }
            clientA.unpair(created.coupleId, created.me.uid)
            clientB.pushLocation(created.coupleId, joined.me.uid, LocationSample(GeoPoint(12.3, 45.6), 5f, 10_000L))
            kotlinx.coroutines.delay(250)
            collectJob.cancel()

            assertTrue(
                "Unpaired user A must never receive Bob as me",
                eventsForA.filterNotNull().none { it.me.uid == joined.me.uid },
            )
            clientA.close()
            clientB.close()
        } finally {
            server.stop()
        }
    }
}
