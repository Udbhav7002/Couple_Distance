package com.closer.app

import android.Manifest
import android.app.Application
import android.app.Service
import android.content.Context
import android.content.Intent
import com.closer.app.di.Locator
import com.closer.app.location.LiveModeService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowApplication

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LiveModeServiceTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication()
        Locator.init(app)
        ShadowApplication.getInstance().denyPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
    }

    @Test
    fun `service onStartCommand with stop action stops self`() {
        val controller = Robolectric.buildService(LiveModeService::class.java)
        val service = controller.create().get()

        val stopIntent = Intent(app, LiveModeService::class.java).apply {
            action = LiveModeService.ACTION_STOP
        }
        val result = service.onStartCommand(stopIntent, 0, 1)
        assertEquals(Service.START_NOT_STICKY, result)
    }

    @Test
    fun `service onStartCommand gracefully halts when location permission is absent`() {
        val controller = Robolectric.buildService(LiveModeService::class.java)
        val service = controller.create().get()

        val startIntent = Intent(app, LiveModeService::class.java)
        val result = service.onStartCommand(startIntent, 0, 1)
        assertEquals(Service.START_NOT_STICKY, result)
    }

    @Test
    fun `service handles repeated start commands and cleans up previous callback without crashing`() {
        ShadowApplication.getInstance().grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.POST_NOTIFICATIONS,
        )

        val controller = Robolectric.buildService(LiveModeService::class.java)
        controller.create()

        val intent1 = Intent(app, LiveModeService::class.java)
        val res1 = controller.get().onStartCommand(intent1, 0, 1)
        assertEquals(Service.START_STICKY, res1)

        // Multiple subsequent start commands (e.g. from app resume or user actions)
        val intent2 = Intent(app, LiveModeService::class.java)
        val res2 = controller.get().onStartCommand(intent2, 0, 2)
        assertEquals(Service.START_STICKY, res2)

        // Clean destruction
        controller.destroy()
    }
}
