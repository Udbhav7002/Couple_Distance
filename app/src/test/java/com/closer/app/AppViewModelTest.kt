package com.closer.app

import android.Manifest
import android.app.Application
import android.content.Context
import com.closer.app.backend.MemberInit
import com.closer.app.backend.relay.CodeGenerator
import com.closer.app.backend.relay.LiveRelayBackend
import com.closer.app.backend.relay.RelayServer
import com.closer.app.data.Pairing
import com.closer.app.data.ShareMode
import com.closer.app.di.AppContainer
import com.closer.app.di.Locator
import com.closer.app.ui.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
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
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowApplication
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AppViewModelTest {

    private lateinit var app: Application
    private lateinit var server: RelayServer
    private lateinit var container: AppContainer

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        app = RuntimeEnvironment.getApplication()
        ShadowApplication.getInstance().denyPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
        server = RelayServer(requestedPort = 0)
        server.start()

        // Create container pointing to the in-process local relay server
        val localBackend = LiveRelayBackend(context = app, explicitBaseUrl = server.baseUrl)
        container = AppContainer(app, localBackend)
        runBlocking {
            container.settings.setRelayUrl(server.baseUrl)
        }
        Locator.setForTesting(container)
    }

    @After
    fun tearDown() {
        server.stop()
        Dispatchers.resetMain()
    }

    @Test
    fun `createCouple success updates profile, pairing, onboarded and calls onDone`() = runBlocking {
        val vm = AppViewModel(app)
        val latch = CountDownLatch(1)
        var doneCalled = false

        vm.createCouple("Dev", 2) {
            doneCalled = true
            latch.countDown()
        }

        assertTrue("onDone must be called", latch.await(5, TimeUnit.SECONDS))
        assertTrue(doneCalled)

        assertEquals("Dev", container.settings.myName.first())
        assertEquals(2, container.settings.myColorIndex.first())
        assertTrue("User must be marked onboarded", container.settings.onboarded.first())
        val pairing = container.settings.pairing.first()
        assertNotNull("Pairing must be created", pairing)
        assertEquals(CodeGenerator.DEFAULT_LENGTH, pairing?.code?.length)
    }

    @Test
    fun `joinCouple failure invokes onDone and updates lastError`() = runBlocking {
        val vm = AppViewModel(app)
        val latch = CountDownLatch(1)
        var doneCalled = false

        // Attempt joining with a nonexistent code
        vm.joinCouple("NOCODE", "Nandhini", 1) {
            doneCalled = true
            latch.countDown()
        }

        assertTrue("onDone must be called even on failure", latch.await(5, TimeUnit.SECONDS))
        assertTrue(doneCalled)
        assertNotNull("lastError must be populated on failure", vm.lastError.value)
    }

    @Test
    fun `joinCouple success pairs both devices and calls onDone`() = runBlocking {
        // First create couple directly on server
        val devBackend = LiveRelayBackend(explicitBaseUrl = server.baseUrl)
        val devState = devBackend.createCouple(MemberInit("Dev", 0))

        val vm = AppViewModel(app)
        val latch = CountDownLatch(1)
        var doneCalled = false

        vm.joinCouple(devState.code, "Nandhini", 3) {
            doneCalled = true
            latch.countDown()
        }

        assertTrue("onDone must be called on successful join", latch.await(5, TimeUnit.SECONDS))
        assertTrue(doneCalled)

        assertEquals("Nandhini", container.settings.myName.first())
        assertEquals(3, container.settings.myColorIndex.first())
        assertTrue(container.settings.onboarded.first())
        val pairing = container.settings.pairing.first()
        assertNotNull(pairing)
        assertEquals(devState.coupleId, pairing?.coupleId)
    }

    @Test
    fun `unpair clears pairing, resets onboarded to false, and resets widget snapshot`() = runBlocking {
        container.settings.setPairing(Pairing("c_test", "PAIR12", "uid1"))
        container.settings.setOnboarded(true)

        val vm = AppViewModel(app)
        vm.unpair().join()

        assertNull("Pairing must be null after unpair", container.settings.pairing.first())
        assertFalse("Onboarded must be false after unpair", container.settings.onboarded.first())
        val snap = container.snapshots.load()
        assertFalse("Widget snapshot must not be paired after unpair", snap.paired)
    }

    @Test
    fun `repairPairing resets pairing and onboarding`() = runBlocking {
        container.settings.setPairing(Pairing("c_test", "PAIR12", "uid1"))
        container.settings.setOnboarded(true)

        val vm = AppViewModel(app)
        vm.repairPairing().join()

        assertNull(container.settings.pairing.first())
        assertFalse(container.settings.onboarded.first())
    }

    @Test
    fun `setMode updates settings store mode`() = runBlocking {
        val vm = AppViewModel(app)
        vm.setMode(ShareMode.LIVE).join()
        assertEquals(ShareMode.LIVE, container.settings.mode.first())

        vm.setMode(ShareMode.ECO).join()
        assertEquals(ShareMode.ECO, container.settings.mode.first())
    }
}
