package com.closer.app

import android.app.Application
import android.content.Context
import com.closer.app.backend.relay.LiveRelayBackend
import com.closer.app.backend.relay.RelayServer
import com.closer.app.data.Pairing
import com.closer.app.data.SnapshotStore
import com.closer.app.data.WidgetSnapshot
import com.closer.app.di.AppContainer
import com.closer.app.di.Locator
import com.closer.app.refresh.Refresher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowApplication
import android.Manifest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RefresherTest {

    private lateinit var context: Context
    private lateinit var snapshots: SnapshotStore
    private lateinit var server: RelayServer

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        ShadowApplication.getInstance().denyPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
        server = RelayServer(requestedPort = 0)
        server.start()

        val localBackend = LiveRelayBackend(context = context, explicitBaseUrl = server.baseUrl)
        val container = AppContainer(context, localBackend)
        runBlocking {
            container.settings.setRelayUrl(server.baseUrl)
        }
        Locator.setForTesting(container)
        snapshots = SnapshotStore(context)
    }

    @After
    fun tearDown() {
        server.stop()
    }

    @Test
    fun `offline sync preserves existing cached snapshot when state cannot be fetched`() = runBlocking {
        val container = Locator.container
        container.settings.setPairing(Pairing("c_offline_test", "OFF999", "uid_dev"))

        // Seed cached snapshot as paired with known partner data
        val cached = WidgetSnapshot(
            paired = true,
            myInitial = "D",
            myColorIndex = 0,
            partnerInitial = "N",
            partnerColorIndex = 1,
            distanceM = 152.0,
            nearby = true,
            refreshing = true,
        )
        snapshots.save(cached)

        // Perform sync without live state available (simulating offline timeout)
        Refresher.sync(
            context = context,
            pairing = Pairing("c_offline_test", "OFF999", "uid_dev"),
            sample = null,
            isLive = false,
        )

        val preserved = snapshots.load()
        assertTrue("Widget must retain paired = true in offline mode", preserved.paired)
        assertEquals("D", preserved.myInitial)
        assertEquals("N", preserved.partnerInitial)
        assertEquals(152.0, preserved.distanceM ?: 0.0, 0.01)
        assertFalse("Refreshing indicator must be cleared", preserved.refreshing)
    }

    @Test
    fun `refresh when unpaired saves unpaired snapshot`() = runBlocking {
        val container = Locator.container
        container.settings.setPairing(null)
        container.settings.setProfile("Dev", 0)
        container.settings.myName.first { it == "Dev" }

        Refresher.refresh(context)

        val snap = snapshots.load()
        assertFalse("Snapshot must not be paired when no pairing exists", snap.paired)
        assertEquals("D", snap.myInitial)
    }
}
