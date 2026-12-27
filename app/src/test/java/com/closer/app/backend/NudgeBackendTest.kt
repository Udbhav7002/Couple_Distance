package com.closer.app.backend

import com.closer.app.backend.relay.LiveRelayBackend
import com.closer.app.backend.relay.RelayServer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NudgeBackendTest {

    private lateinit var server: RelayServer

    @Before
    fun setUp() {
        server = RelayServer(requestedPort = 0)
        server.start()
    }

    @After
    fun tearDown() {
        server.stop()
    }

    @Test
    fun `nudge timestamp propagates to partner and is visible to sender`() = runBlocking {
        val dev = LiveRelayBackend(explicitBaseUrl = server.baseUrl)
        val partner = LiveRelayBackend(explicitBaseUrl = server.baseUrl)
        val created = dev.createCouple(MemberInit("Dev", 0))
        val joined = partner.joinCouple(created.code, MemberInit("Nandhini", 1))
        assertNull(joined.partner?.nudgeAtMs)

        val before = System.currentTimeMillis()
        dev.nudge(created.coupleId, created.me.uid)

        val partnerView = withTimeout(5_000) {
            partner.observeCouple(joined.coupleId, joined.me.uid)
                .first { it?.partner?.nudgeAtMs != null }
        }
        val at = partnerView?.partner?.nudgeAtMs
        assertNotNull(at)
        assertTrue("Nudge timestamp should be fresh", at!! >= before)
        assertEquals("Dev", partnerView?.partner?.name)
        assertNull("Recipient's own profile must not be stamped", partnerView?.me?.nudgeAtMs)

        val senderView = withTimeout(5_000) {
            dev.observeCouple(created.coupleId, created.me.uid)
                .first { it?.me?.nudgeAtMs != null }
        }
        assertEquals(at, senderView?.me?.nudgeAtMs)
    }
}
