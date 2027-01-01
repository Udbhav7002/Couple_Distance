package com.closer.app

import android.content.Context
import android.widget.TextView
import com.closer.app.backend.AuthValidator
import com.closer.app.backend.BackendLinkState
import com.closer.app.backend.relay.NtfyState
import com.closer.app.backend.relay.RelayJson
import com.closer.app.backend.relay.RelayOutbox
import com.closer.app.backend.relay.RelayRateLimitException
import com.closer.app.util.suspendRunCatching
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicInteger
import com.closer.app.data.AppThemeMode
import com.closer.app.data.AvatarBadge
import com.closer.app.data.CoupleState
import com.closer.app.data.DeepLinkParser
import com.closer.app.data.GeoPoint
import com.closer.app.data.LocationSample
import com.closer.app.data.MemberProfile
import com.closer.app.data.NudgeType
import com.closer.app.location.ConnectionHealth
import com.closer.app.location.OverallHealth
import com.closer.app.widget.WidgetMapper
import com.closer.app.widget.WidgetRenderer
import com.closer.app.widget.WidgetSize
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
@Config(sdk = [33])
class CloserV2Test {

    @Test
    fun deepLinkParser_extractsQueryAndPathCodes() {
        assertEquals("ABCD1234", DeepLinkParser.extractCodeFromUriString("closer://pair?code=abcd-1234"))
        assertEquals("WXYZ9876", DeepLinkParser.extractCodeFromUriString("closer://pair/wxyz9876"))
        assertEquals("closer://pair?code=ABCD1234", DeepLinkParser.buildInviteUri("abcd 1234"))
        assertNull(DeepLinkParser.extractCodeFromUriString("https://example.com/pair?code=ABCD1234"))
        assertNull(DeepLinkParser.extractCodeFromUriString("closer://other?code=ABCD1234"))
        assertNull(DeepLinkParser.extractCodeFromUriString("closer://pair?code=ABC"))
    }

    @Test
    fun deepLinkParser_extractsCodeFromSharedMessages() {
        assertEquals("ABCD1234", DeepLinkParser.extractCodeFromText("abcd 1234"))
        assertEquals("ABCD1234", DeepLinkParser.extractCodeFromText("ABCD-1234"))
        assertEquals("HKPQWXYZ", DeepLinkParser.extractCodeFromText("Come closer with me on Closer!\nPair with me using code: HKPQ WXYZ"))
        assertEquals("AB12CD34", DeepLinkParser.extractCodeFromText("Hey love, closer://pair?code=AB12CD34"))
        assertEquals("AB12CD34", DeepLinkParser.extractCodeFromText("Try AB12 CD34 in the app"))
        assertNull(DeepLinkParser.extractCodeFromText("Come closer with me today"))
    }

    @Test
    fun authValidator_checksEmailPasswordAndConfirm() {
        assertNull(AuthValidator.validateEmail("love@gmail.com"))
        assertNotNull(AuthValidator.validateEmail("not-an-email"))
        assertNotNull(AuthValidator.validatePassword("123", isSignUp = true))
        assertNull(AuthValidator.validatePassword("123", isSignUp = false))
        assertNotNull(AuthValidator.validateSignUp("Sam", "sam@gmail.com", "secret1", "secret2"))
        assertNull(AuthValidator.validateSignUp("Sam", "sam@gmail.com", "secret1", "secret1"))
    }

    @Test
    fun relayJson_roundTripsAvatarChargingAndNudgeType() {
        val sample = LocationSample(GeoPoint(12.34, 56.78), 8f, 1000L, batteryPct = 18, isCharging = true)
        val me = MemberProfile("u1", "Maya", 0, true, sample, 18, 2000L, "bunny", true, NudgeType.HUG)
        val partner = MemberProfile("u2", "Leo", 4, true, null, 85, 3000L, "bear", false, NudgeType.HEARTBEAT)
        val restored = RelayJson.coupleStateFromJson(
            RelayJson.coupleStateToJson(CoupleState("c_1", "ABCD1234", 200, me, partner)),
        )
        assertEquals("bunny", restored.me.avatarId)
        assertEquals(true, restored.me.charging)
        assertEquals(NudgeType.HUG, restored.me.lastNudgeType)
        assertEquals("bear", restored.partner?.avatarId)
        assertEquals(NudgeType.HEARTBEAT, restored.partner?.lastNudgeType)
    }

    @Test
    fun ntfyState_rejectsStaleUpdatesAndSpoofedRadius() {
        val state = NtfyState("ABCD1234")
        state.apply(JSONObject().put("action", "create").put("uid", "u1").put("name", "Maya").put("colorIndex", 0))
        state.apply(JSONObject().put("action", "join").put("uid", "u2").put("name", "Leo").put("colorIndex", 4))

        // Newer location wins over stale older location.
        state.apply(JSONObject().put("action", "loc").put("uid", "u1").put("lat", 10.0).put("lng", 20.0).put("ts", 5000L))
        state.apply(JSONObject().put("action", "loc").put("uid", "u1").put("lat", 99.0).put("lng", 99.0).put("ts", 1000L))
        assertEquals(10.0, state.creator?.lastLocation?.point?.lat ?: -1.0, 0.0001)

        // Newer sharing state wins over stale older sharing state.
        state.apply(JSONObject().put("action", "sharing").put("uid", "u1").put("sharingOn", false).put("updatedAtMs", 6000L))
        state.apply(JSONObject().put("action", "sharing").put("uid", "u1").put("sharingOn", true).put("updatedAtMs", 2000L))
        assertFalse(state.creator?.sharingOn ?: true)

        // Non-member radius update is rejected; valid member newer update applies.
        state.apply(JSONObject().put("action", "radius").put("uid", "u1").put("radiusM", 500).put("updatedAtMs", 7000L))
        state.apply(JSONObject().put("action", "radius").put("uid", "stranger").put("radiusM", 100).put("updatedAtMs", 9000L))
        state.apply(JSONObject().put("action", "radius").put("uid", "u2").put("radiusM", 100).put("updatedAtMs", 3000L))
        assertEquals(500, state.radius)

        // Unpair removes joiner cleanly.
        state.apply(JSONObject().put("action", "unpair").put("uid", "u2"))
        assertNull(state.joiner)

        // Creator unpair also clears partner for a re-joined partner.
        state.apply(JSONObject().put("action", "join").put("uid", "u2").put("name", "Leo").put("colorIndex", 4))
        state.apply(JSONObject().put("action", "unpair").put("uid", "u1"))
        val joinerView = state.build("c_ABCD1234", "u2")
        assertNotNull(joinerView)
        assertNull(joinerView?.partner)
    }

    @Test
    fun relayJson_toleratesMissingNameSafely() {
        val member = RelayJson.memberFromJson(JSONObject().put("uid", "u1"))
        assertEquals("u1", member.uid)
        assertEquals("", member.name)
    }

    @Test
    fun suspendRunCatching_rethrowsCancellationAndCatchesOtherFailures() = runBlocking {
        val normalFailure = suspendRunCatching<Unit> { throw IllegalStateException("boom") }
        assertTrue(normalFailure.isFailure)

        var caughtCancellation = false
        try {
            suspendRunCatching<Unit> { throw CancellationException("stop") }
        } catch (_: CancellationException) {
            caughtCancellation = true
        }
        assertTrue("CancellationException must never be swallowed", caughtCancellation)
    }

    @Test
    fun relayOutbox_isSingleFlightAndStopsOnRateLimit() = runBlocking {
        var stored: String? = null
        val outbox = RelayOutbox(loadRaw = { stored }, saveRaw = { stored = it })
        outbox.enqueue("c_1", "nudge", JSONObject().put("n", 1))
        outbox.enqueue("c_1", "loc", JSONObject().put("n", 2))
        assertEquals(2, outbox.pendingCount)

        // Concurrent flushes must not double-send the same item.
        val calls = AtomicInteger(0)
        val first = async {
            outbox.flush { _, _, _ ->
                calls.incrementAndGet()
                delay(80)
            }
        }
        val second = async {
            delay(10)
            outbox.flush { _, _, _ ->
                calls.incrementAndGet()
            }
        }
        first.await()
        second.await()
        assertEquals(2, calls.get())
        assertEquals(0, outbox.pendingCount)

        // HTTP 429 must short-circuit instead of hammering remaining queued items.
        outbox.enqueue("c_1", "nudge", JSONObject().put("n", 1))
        outbox.enqueue("c_1", "loc", JSONObject().put("n", 2))
        val rateCalls = AtomicInteger(0)
        val rateLimited = outbox.flush { _, _, _ ->
            rateCalls.incrementAndGet()
            throw RelayRateLimitException(10_000L)
        }
        assertTrue(rateLimited)
        assertEquals(1, rateCalls.get())
        assertEquals(2, outbox.pendingCount)
    }

    @Test
    fun coupleHub_sharesSingleStateAndClearsCleanly() {
        val hub = com.closer.app.data.CoupleHub()
        val couple = CoupleState(
            coupleId = "c_1",
            code = "ABCD1234",
            radiusM = 200,
            me = MemberProfile("u1", "Maya", 0),
            partner = MemberProfile("u2", "Leo", 4),
        )
        assertNull(hub.current("c_1"))
        assertFalse(hub.observerActive.value)
        assertEquals(0L, hub.lastSyncAtMs.value)
        hub.setObserverActive(true)
        assertTrue(hub.observerActive.value)
        hub.publish(couple, syncTimestampMs = 12345L)
        assertEquals("c_1", hub.current("c_1")?.coupleId)
        assertEquals(12345L, hub.lastSyncAtMs.value)
        assertNull(hub.current("c_other"))
        hub.clear()
        assertNull(hub.current("c_1"))
        assertEquals(0L, hub.lastSyncAtMs.value)
    }

    @Test
    fun avatarBadgeArt_drawsAllBadgesWithoutCrashing() {
        val bmp = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        for (badge in AvatarBadge.entries) {
            com.closer.app.ui.components.AvatarBadgeArt.draw(canvas, badge, 32f, 32f, 24f)
        }
    }

    @Test
    fun widgetMapperAndRenderer_supportDualThemesBadgesAndNudgeTypes() {
        val context: Context = RuntimeEnvironment.getApplication()
        val now = System.currentTimeMillis()
        val couple = CoupleState(
            coupleId = "c_1",
            code = "ABCD1234",
            radiusM = 200,
            me = MemberProfile("u1", "Maya", 0, true, LocationSample(GeoPoint(0.0, 0.0), 5f, now, 80, false), 80, avatarId = AvatarBadge.BUNNY.id),
            partner = MemberProfile(
                "u2",
                "Leo",
                4,
                true,
                LocationSample(GeoPoint(0.0005, 0.0), 5f, now, 15, true),
                15,
                nudgeAtMs = now,
                avatarId = AvatarBadge.BEAR.id,
                isCharging = true,
                lastNudgeType = NudgeType.HUG,
            ),
        )
        val snap = WidgetMapper.fromState(couple, isLive = true)
        assertEquals("bunny", snap.myAvatarId)
        assertEquals("bear", snap.partnerAvatarId)
        assertEquals(15, snap.partnerBatteryPct)
        assertEquals(true, snap.partnerIsCharging)
        assertEquals(NudgeType.HUG, snap.partnerNudgeType)

        for (size in WidgetSize.entries) {
            for (theme in listOf(AppThemeMode.BLUSH_LIGHT, AppThemeMode.AFTERGLOW_DARK)) {
                val rv = WidgetRenderer.remoteViews(context, snap, size, theme)
                val view = rv.apply(context, null)
                val footer = view.findViewById<TextView>(R.id.footer)
                assertTrue("Expected hug footer for $size / $theme", footer.text.toString().contains("sent a hug"))
            }
        }
    }

    @Test
    fun connectionHealth_resolvesOverallStates() {
        val good = ConnectionHealth(true, BackendLinkState.CONNECTED, true, true, true, true, true, true, true, 0, 1000L)
        assertEquals(OverallHealth.GOOD, good.overall)

        val offline = good.copy(online = false)
        assertEquals(OverallHealth.OFFLINE, offline.overall)

        val needsGps = good.copy(gpsEnabled = false)
        assertEquals(OverallHealth.ACTION_NEEDED, needsGps.overall)

        val queued = good.copy(pendingOutboxCount = 2)
        assertEquals(OverallHealth.SYNCING, queued.overall)
    }
}
