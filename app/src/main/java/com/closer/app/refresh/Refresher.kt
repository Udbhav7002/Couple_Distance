package com.closer.app.refresh

import android.content.Context
import com.closer.app.data.CoupleState
import com.closer.app.data.LocationSample
import com.closer.app.data.NudgeType
import com.closer.app.data.Pairing
import com.closer.app.data.ShareMode
import com.closer.app.data.firstInitial
import com.closer.app.di.AppContainer
import com.closer.app.di.Locator
import com.closer.app.notify.ProximityChecker
import com.closer.app.util.suspendRunCatching
import com.closer.app.widget.WidgetMapper
import com.closer.app.widget.WidgetUpdater
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Single refresh path fetching partner state in parallel with fresh GPS so cold
 * opens update quickly without blocking up to 8 s on a GPS lock, while keeping
 * widget redraws minimal (at most 2 per tap: spinner + final state).
 */
object Refresher {

    suspend fun refresh(context: Context) {
        val c = Locator.init(context)
        val pairing = c.settings.snapshotPairing()
        if (pairing == null) return renderUnpaired(context)

        c.snapshots.save(c.snapshots.load().copy(refreshing = true))
        WidgetUpdater.renderAll(context)

        coroutineScope {
            val remoteDeferred = async { fetchState(c, pairing) }
            val fixDeferred = async { c.locationEngine.freshFix() ?: c.locationEngine.lastKnown() }

            val initial = remoteDeferred.await()
            val sample = fixDeferred.await()

            // If we got no GPS sample to push, avoid a duplicate intermediate redraw.
            if (initial != null && sample == null) {
                applyState(context, c, initial, c.settings.mode.first() == ShareMode.LIVE)
            } else {
                sync(context, pairing, sample, preFetchedState = initial)
            }
        }
    }

    suspend fun nudge(context: Context, type: NudgeType = NudgeType.MISS_YOU) {
        val c = Locator.init(context)
        val pairing = c.settings.snapshotPairing()
        if (pairing == null) return renderUnpaired(context)

        c.snapshots.save(c.snapshots.load().copy(refreshing = true))
        WidgetUpdater.renderAll(context)
        suspendRunCatching { c.backend.nudge(pairing.coupleId, pairing.uid, type) }
        sync(context, pairing, sample = null)
    }

    suspend fun sync(
        context: Context,
        pairing: Pairing? = null,
        sample: LocationSample?,
        isLive: Boolean? = null,
        preFetchedState: CoupleState? = null,
    ) {
        val c = Locator.init(context)
        val p = pairing ?: c.settings.snapshotPairing()
        if (p == null) return renderUnpaired(context)

        suspendRunCatching { c.backend.flushOutbox(p.coupleId, p.uid) }

        val sharingOn = c.settings.sharingOn.first()
        var pushed = false
        if (sample != null && sharingOn) {
            pushed = suspendRunCatching { c.backend.pushLocation(p.coupleId, p.uid, sample) }.isSuccess
        }

        val state = if (!pushed && preFetchedState != null) {
            preFetchedState
        } else {
            fetchState(c, p) ?: preFetchedState
        }

        val liveMode = isLive ?: (c.settings.mode.first() == ShareMode.LIVE)
        if (state != null) {
            applyState(context, c, state, liveMode)
        } else {
            val cached = c.snapshots.load()
            val fallback = if (cached.paired) cached.copy(refreshing = false, isLive = liveMode)
            else WidgetMapper.fromState(null, isLive = liveMode)
            c.snapshots.save(fallback)
            WidgetUpdater.renderAll(context, fallback)
            ProximityChecker.check(c, null, fallback)
        }
    }

    private suspend fun applyState(
        context: Context,
        c: AppContainer,
        state: CoupleState,
        liveMode: Boolean,
    ) {
        c.coupleHub.publish(state)
        val snap = WidgetMapper.fromState(state, isLive = liveMode)
        c.snapshots.save(snap)
        WidgetUpdater.renderAll(context, snap)
        ProximityChecker.check(c, state, snap)
    }

    private suspend fun fetchState(c: AppContainer, p: Pairing): CoupleState? =
        c.coupleHub.current(p.coupleId)?.takeIf { c.coupleHub.isObserverActive }
            ?: withTimeoutOrNull(15_000) {
                suspendRunCatching { c.backend.observeCouple(p.coupleId, p.uid).first() }.getOrNull()
            }

    private suspend fun renderUnpaired(context: Context) {
        val c = Locator.init(context)
        c.coupleHub.clear()
        val name = c.settings.myName.first()
        val color = c.settings.myColorIndex.first()
        val avatarId = c.settings.myAvatarId.first()
        val liveMode = c.settings.mode.first() == ShareMode.LIVE
        val snap = com.closer.app.data.WidgetSnapshot(
            paired = false,
            myInitial = name.firstInitial(),
            myColorIndex = color,
            myAvatarId = avatarId,
            isLive = liveMode,
        )
        c.snapshots.save(snap)
        WidgetUpdater.renderAll(context, snap)
    }
}
