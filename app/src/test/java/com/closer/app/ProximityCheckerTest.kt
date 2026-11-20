package com.closer.app

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import com.closer.app.data.CoupleState
import com.closer.app.data.GeoPoint
import com.closer.app.data.LocationSample
import com.closer.app.data.MemberProfile
import com.closer.app.data.WidgetSnapshot
import com.closer.app.di.AppContainer
import com.closer.app.notify.Notifier
import com.closer.app.notify.ProximityChecker
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowApplication

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ProximityCheckerTest {

    private lateinit var context: Context
    private lateinit var container: AppContainer
    private lateinit var nm: NotificationManager

    @Before
    fun setUp() {
        ShadowApplication.getInstance().grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        context = RuntimeEnvironment.getApplication()
        container = AppContainer(context)
        nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancelAll()
        context.getSharedPreferences("closer_state", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun sampleCoupleState(sharingOn: Boolean = true): CoupleState {
        val me = MemberProfile(
            uid = "u_me",
            name = "Dev",
            colorIndex = 0,
            sharingOn = sharingOn,
            lastLocation = LocationSample(GeoPoint(12.9716, 77.5946), 2f, System.currentTimeMillis()),
        )
        val partner = MemberProfile(
            uid = "u_partner",
            name = "Nandhini",
            colorIndex = 1,
            sharingOn = sharingOn,
            lastLocation = LocationSample(GeoPoint(12.9717, 77.5947), 2f, System.currentTimeMillis()),
        )
        return CoupleState("c_test", "TEST12", 200, me, partner)
    }

    @Test
    fun `proximity alert fires when nearby and sharing is active`() = runBlocking {
        container.settings.setNearAlerts(true)
        // Ensure not in quiet hours: from 3 to 4 AM
        container.settings.setQuietHours(3, 4)

        val state = sampleCoupleState(sharingOn = true)
        val snap = WidgetSnapshot(
            paired = true,
            distanceM = 50.0,
            nearby = true,
            paused = false,
        )

        ProximityChecker.check(container, state, snap)

        val shadowNm = Shadows.shadowOf(nm)
        val notifs = shadowNm.allNotifications
        assertEquals(1, notifs.size)
    }

    @Test
    fun `proximity alert does NOT fire when location sharing is paused`() = runBlocking {
        container.settings.setNearAlerts(true)
        container.settings.setQuietHours(3, 4)

        val state = sampleCoupleState(sharingOn = false)
        val snap = WidgetSnapshot(
            paired = true,
            distanceM = 50.0,
            nearby = true,
            paused = true, // Location sharing is paused
        )

        ProximityChecker.check(container, state, snap)

        val shadowNm = Shadows.shadowOf(nm)
        assertTrue("No proximity alert must fire when sharing is paused", shadowNm.allNotifications.isEmpty())
    }

    @Test
    fun `proximity alert is edge-triggered and does not fire repeatedly`() = runBlocking {
        container.settings.setNearAlerts(true)
        container.settings.setQuietHours(3, 4)

        val state = sampleCoupleState(sharingOn = true)
        val snap = WidgetSnapshot(paired = true, distanceM = 50.0, nearby = true, paused = false)

        val prefs = context.getSharedPreferences("closer_state", Context.MODE_PRIVATE)

        ProximityChecker.check(container, state, snap)
        val shadowNm = Shadows.shadowOf(nm)
        assertEquals(1, shadowNm.allNotifications.size)
        assertTrue("was_nearby must be true", prefs.getBoolean("was_nearby", false))

        // Second check while still nearby — must not send another notification or change state
        ProximityChecker.check(container, state, snap)
        assertEquals(1, shadowNm.allNotifications.size)

        // Move away
        val snapFar = WidgetSnapshot(paired = true, distanceM = 500.0, nearby = false, paused = false)
        ProximityChecker.check(container, state, snapFar)
        assertFalse("was_nearby must be false after moving away", prefs.getBoolean("was_nearby", true))

        // Clear notification to verify re-triggering upon re-entering reach
        nm.cancelAll()
        assertEquals(0, shadowNm.allNotifications.size)

        // Move back in reach — edge triggers again
        ProximityChecker.check(container, state, snap)
        assertEquals(1, shadowNm.allNotifications.size)
        assertTrue("was_nearby must be true again", prefs.getBoolean("was_nearby", false))
    }

    @Test
    fun `proximity alert honors quiet hours`() = runBlocking {
        container.settings.setNearAlerts(true)
        // Set quiet hours all day 0..24
        container.settings.setQuietHours(0, 24)

        val state = sampleCoupleState(sharingOn = true)
        val snap = WidgetSnapshot(paired = true, distanceM = 20.0, nearby = true, paused = false)

        ProximityChecker.check(container, state, snap)

        val shadowNm = Shadows.shadowOf(nm)
        assertTrue("Notification must not fire during quiet hours", shadowNm.allNotifications.isEmpty())
    }
}
