package com.closer.app.backend

import com.closer.app.data.CoupleState
import com.closer.app.data.LocationSample
import com.closer.app.data.NudgeType
import kotlinx.coroutines.flow.Flow

data class MemberInit(
    val name: String,
    val colorIndex: Int,
    val avatarId: String? = null,
)

class PairingException(message: String) : Exception(message)

/** Raised when a write could not reach the network immediately and was queued for auto-retry. */
class QueuedOfflineException(message: String, cause: Throwable? = null) : Exception(message, cause)

enum class BackendLinkState(val label: String) {
    IDLE("Ready"),
    CONNECTING("Connecting"),
    CONNECTED("Connected"),
    RECONNECTING("Reconnecting"),
    OFFLINE("Offline"),
    RATE_LIMITED("Cooling down"),
}

interface Backend {
    /** Account/device uid used for couple membership. */
    suspend fun ensureAuth(): String

    suspend fun createCouple(me: MemberInit): CoupleState
    suspend fun joinCouple(code: String, me: MemberInit): CoupleState

    /** Live stream of the couple (both members, radius); null until pairing exists. */
    fun observeCouple(coupleId: String, myUid: String): Flow<CoupleState?>

    suspend fun pushLocation(coupleId: String, uid: String, sample: LocationSample)
    suspend fun setSharing(coupleId: String, uid: String, on: Boolean)
    suspend fun setRadius(coupleId: String, radiusM: Int)
    suspend fun updateMe(coupleId: String, uid: String, name: String, colorIndex: Int)

    /** Extended profile update supporting cute avatar badges. */
    suspend fun updateMe(
        coupleId: String,
        uid: String,
        name: String,
        colorIndex: Int,
        avatarId: String?,
    ) = updateMe(coupleId, uid, name, colorIndex)

    /** Sends a lightweight nudge timestamp to the partner (same private couple channel). */
    suspend fun nudge(coupleId: String, uid: String)

    /** Extended nudge supporting quick-reaction types (Miss you, Hug, Kiss, On my way, Heartbeat). */
    suspend fun nudge(coupleId: String, uid: String, type: NudgeType) = nudge(coupleId, uid)

    /** Looks up an existing couple for a returning signed-in account (Firestore `users/{uid}`). */
    suspend fun findExistingCoupleId(uid: String): String? = null

    /** Leaves the couple cleanly on the backend when unpairing. */
    suspend fun unpair(coupleId: String, uid: String) {}

    /** Removes user-owned backend data during account deletion. */
    suspend fun deleteUserData(coupleId: String?, uid: String) {}

    /** Current backend transport health (optional for fakes/tests). */
    val linkState: BackendLinkState get() = BackendLinkState.IDLE

    /** Number of operations queued locally awaiting network delivery. */
    val pendingOutboxCount: Int get() = 0

    /** Flushes any queued offline operations when connectivity returns. */
    suspend fun flushOutbox(coupleId: String, uid: String) {}
}
