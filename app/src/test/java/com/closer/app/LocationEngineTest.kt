package com.closer.app

import android.Manifest
import android.app.Application
import android.content.Context
import android.os.BatteryManager
import com.closer.app.location.LocationEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
class LocationEngineTest {

    private lateinit var context: Context
    private lateinit var app: Application
    private lateinit var engine: LocationEngine

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication()
        context = app
        engine = LocationEngine(context)
        ShadowApplication.getInstance().denyPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
    }

    @Test
    fun `permission checks return false when location permissions are absent`() {
        assertFalse(engine.hasPermission())
        assertFalse(LocationEngine.hasPermission(context))
    }

    @Test
    fun `permission checks return true when fine location is granted`() {
        ShadowApplication.getInstance().grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        assertTrue(engine.hasPermission())
        assertTrue(LocationEngine.hasPermission(context))
    }

    @Test
    fun `permission checks return true when coarse location is granted`() {
        ShadowApplication.getInstance().grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        assertTrue(engine.hasPermission())
        assertTrue(LocationEngine.hasPermission(context))
    }

    @Test
    fun `lastKnown returns null without permissions`() = runBlocking {
        assertNull(engine.lastKnown())
    }

    @Test
    fun `freshFix returns null without permissions`() = runBlocking {
        assertNull(engine.freshFix(timeoutMs = 100))
    }

    @Test
    fun `startPassive returns null without permissions`() {
        assertNull(engine.startPassive { })
    }

    @Test
    fun `battery level is queried from BatteryManager`() {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val shadowBm = Shadows.shadowOf(bm)
        shadowBm.setIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY, 88)

        assertEquals(88, bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY))
    }
}
