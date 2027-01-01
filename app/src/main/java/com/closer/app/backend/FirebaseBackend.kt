package com.closer.app.backend

import com.closer.app.backend.relay.CodeGenerator
import com.closer.app.data.CoupleState
import com.closer.app.data.GeoPoint
import com.closer.app.data.LocationSample
import com.closer.app.data.MemberProfile
import com.closer.app.data.NudgeType
import com.closer.app.util.suspendRunCatching
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Firestore-backed backend:
 *   users/{uid}                            { coupleId, displayName, colorIndex, avatarId, updatedAt }
 *   couples/{coupleId}                     { code, radiusM, createdAt, members }
 *   couples/{coupleId}/members/{uid}       { name, colorIndex, avatarId, sharingOn, loc, nudgeAtMs, nudgeType, updatedAt }
 *
 * Security rules restrict every couple path to the two member UIDs, and
 * `users/{uid}` strictly to its owner so returning sign-ins restore automatically.
 */
class FirebaseBackend : Backend {

    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()

    @Volatile
    private var _linkState: BackendLinkState = BackendLinkState.IDLE
    override val linkState: BackendLinkState get() = _linkState

    init {
        val settings = com.google.firebase.firestore.FirebaseFirestoreSettings.Builder()
            .setLocalCacheSettings(com.google.firebase.firestore.PersistentCacheSettings.newBuilder().build())
            .build()
        runCatching { db.firestoreSettings = settings }
    }

    override suspend fun ensureAuth(): String {
        auth.currentUser?.let { return it.uid }
        return auth.signInAnonymously().await().user?.uid
            ?: error("Anonymous sign-in returned no user")
    }

    override suspend fun findExistingCoupleId(uid: String): String? = suspendRunCatching {
        val doc = db.collection("users").document(uid).get().await()
        doc.getString("coupleId")?.takeIf(String::isNotBlank)
    }.getOrNull()

    override suspend fun createCouple(me: MemberInit): CoupleState {
        val uid = ensureAuth()
        var code = CodeGenerator.generate()
        var coupleRef = db.collection("couples").document(code)
        var attempts = 0
        while (coupleRef.get().await().exists()) {
            if (++attempts >= 5) error("Could not allocate a unique pairing code")
            code = CodeGenerator.generate()
            coupleRef = db.collection("couples").document(code)
        }
        coupleRef.set(
            mapOf(
                "code" to code,
                "radiusM" to 200,
                "createdAt" to System.currentTimeMillis(),
                "members" to listOf(uid),
            )
        ).await()
        writeMember(code, uid, me.name, me.colorIndex, me.avatarId, sharingOn = true)
        writeUserIndex(uid, code, me.name, me.colorIndex, me.avatarId)
        return CoupleState(code, code, 200, myProfile(code, uid, me.name, me.colorIndex, me.avatarId), null)
    }

    override suspend fun joinCouple(code: String, me: MemberInit): CoupleState {
        val uid = ensureAuth()
        val cleanCode = code.trim().uppercase()
        val docRef = db.collection("couples").document(cleanCode)
        val docExists = docRef.get().await().exists()
        if (!docExists) throw PairingException("No couple found for code $cleanCode")

        db.runTransaction { txn ->
            val freshDoc = txn.get(docRef)
            if (!freshDoc.exists()) throw PairingException("No couple found for code $cleanCode")
            val members = (freshDoc.get("members") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
            if (uid !in members) {
                if (members.size >= 2) throw PairingException("That couple already has two members")
                val createdAt = freshDoc.getLong("createdAt") ?: 0L
                if (createdAt > 0L && System.currentTimeMillis() - createdAt > 24 * 60 * 60 * 1000L) {
                    throw PairingException("This pairing code has expired. Ask your partner to create a new couple.")
                }
                txn.update(docRef, "members", members + uid)
            }
        }.await()

        writeMember(cleanCode, uid, me.name, me.colorIndex, me.avatarId, sharingOn = true)
        writeUserIndex(uid, cleanCode, me.name, me.colorIndex, me.avatarId)

        val fresh = docRef.get().await()
        val radius = fresh.getLong("radiusM")?.toInt() ?: 200
        val partnerUid = (fresh.get("members") as? List<*>)?.filterIsInstance<String>()
            ?.firstOrNull { it != uid } ?: ""
        val partner = memberProfile(cleanCode, partnerUid)
        return CoupleState(cleanCode, cleanCode, radius, myProfile(cleanCode, uid, me.name, me.colorIndex, me.avatarId), partner)
    }

    override fun observeCouple(coupleId: String, myUid: String): Flow<CoupleState?> =
        callbackFlow {
            _linkState = BackendLinkState.CONNECTING
            val coupleRef = db.collection("couples").document(coupleId)
            var latestCouple: DocumentSnapshot? = null
            var latestMembers: Map<String, DocumentSnapshot> = emptyMap()

            var coupleReg: ListenerRegistration? = null
            var membersReg: ListenerRegistration? = null

            fun emit() {
                val c = latestCouple ?: return
                if (!c.exists()) {
                    trySend(null)
                    return
                }
                val code = c.getString("code") ?: ""
                val radius = c.getLong("radiusM")?.toInt() ?: 200
                val activeUids = (c.get("members") as? List<*>)?.filterIsInstance<String>()?.toSet() ?: emptySet()
                if (myUid !in activeUids) {
                    trySend(null)
                    return
                }
                val members = latestMembers
                    .filterKeys { it in activeUids }
                    .mapValues { (_, d) -> d.toProfile() }
                val meDoc = members[myUid] ?: return
                val partner = members.entries.firstOrNull { it.key != myUid }?.value
                _linkState = if (c.metadata.isFromCache) BackendLinkState.RECONNECTING else BackendLinkState.CONNECTED
                trySend(
                    CoupleState(
                        coupleId = coupleId,
                        code = code,
                        radiusM = radius,
                        me = meDoc,
                        partner = partner,
                    )
                )
            }

            coupleReg = coupleRef.addSnapshotListener { snap, e ->
                if (e != null) {
                    _linkState = BackendLinkState.RECONNECTING
                    close(e)
                    return@addSnapshotListener
                }
                latestCouple = snap
                emit()
            }
            membersReg = coupleRef.collection("members").addSnapshotListener { snap, e ->
                if (e != null) {
                    _linkState = BackendLinkState.RECONNECTING
                    close(e)
                    return@addSnapshotListener
                }
                latestMembers = snap?.documents?.associateBy { it.id } ?: emptyMap()
                emit()
            }

            awaitClose {
                coupleReg?.remove()
                membersReg?.remove()
                _linkState = BackendLinkState.IDLE
            }
        }

    override suspend fun pushLocation(coupleId: String, uid: String, sample: LocationSample) {
        val loc = buildMap<String, Any> {
            put("lat", sample.point.lat)
            put("lng", sample.point.lng)
            put("acc", sample.accuracyM)
            put("ts", sample.timestampMs)
            sample.batteryPct?.let { put("bat", it) }
            sample.isCharging?.let { put("chg", it) }
        }
        db.collection("couples").document(coupleId)
            .collection("members").document(uid)
            .update(
                "loc", loc,
                "updatedAt", System.currentTimeMillis(),
            ).await()
    }

    override suspend fun setSharing(coupleId: String, uid: String, on: Boolean) {
        db.collection("couples").document(coupleId)
            .collection("members").document(uid)
            .update(
                "sharingOn", on,
                "updatedAt", System.currentTimeMillis(),
            ).await()
    }

    override suspend fun setRadius(coupleId: String, radiusM: Int) {
        db.collection("couples").document(coupleId).update("radiusM", radiusM).await()
    }

    override suspend fun updateMe(coupleId: String, uid: String, name: String, colorIndex: Int) {
        updateMe(coupleId, uid, name, colorIndex, avatarId = null)
    }

    override suspend fun updateMe(
        coupleId: String,
        uid: String,
        name: String,
        colorIndex: Int,
        avatarId: String?,
    ) {
        val updates = buildMap<String, Any> {
            put("name", name)
            put("colorIndex", colorIndex.toLong())
            put("avatarId", avatarId ?: FieldValue.delete())
            put("updatedAt", System.currentTimeMillis())
        }
        db.collection("couples").document(coupleId)
            .collection("members").document(uid)
            .update(updates).await()
        writeUserIndex(uid, coupleId, name, colorIndex, avatarId)
    }

    override suspend fun nudge(coupleId: String, uid: String) {
        nudge(coupleId, uid, NudgeType.MISS_YOU)
    }

    override suspend fun nudge(coupleId: String, uid: String, type: NudgeType) {
        db.collection("couples").document(coupleId)
            .collection("members").document(uid)
            .update(
                "nudgeAtMs", System.currentTimeMillis(),
                "nudgeType", type.id,
                "updatedAt", System.currentTimeMillis(),
            ).await()
    }

    override suspend fun unpair(coupleId: String, uid: String) {
        val coupleRef = db.collection("couples").document(coupleId)
        db.runTransaction { txn ->
            val snap = txn.get(coupleRef)
            if (snap.exists()) {
                val members = (snap.get("members") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
                if (uid in members) {
                    txn.update(coupleRef, "members", members.filter { it != uid })
                }
            }
        }.await()
        suspendRunCatching {
            coupleRef.collection("members").document(uid).delete().await()
        }
        suspendRunCatching {
            db.collection("users").document(uid).set(
                mapOf("coupleId" to FieldValue.delete(), "updatedAt" to System.currentTimeMillis()),
                SetOptions.merge(),
            ).await()
        }
    }

    override suspend fun deleteUserData(coupleId: String?, uid: String) {
        if (!coupleId.isNullOrBlank()) {
            suspendRunCatching { unpair(coupleId, uid) }
        }
        suspendRunCatching {
            db.collection("users").document(uid).delete().await()
        }
    }

    private suspend fun writeUserIndex(
        uid: String,
        coupleId: String?,
        name: String,
        colorIndex: Int,
        avatarId: String?,
    ) {
        val data = buildMap<String, Any> {
            put("displayName", name)
            put("colorIndex", colorIndex.toLong())
            put("avatarId", avatarId ?: FieldValue.delete())
            if (coupleId != null) put("coupleId", coupleId) else put("coupleId", FieldValue.delete())
            put("updatedAt", System.currentTimeMillis())
        }
        suspendRunCatching {
            db.collection("users").document(uid).set(data, SetOptions.merge()).await()
        }
    }

    private suspend fun writeMember(
        coupleId: String,
        uid: String,
        name: String,
        colorIndex: Int,
        avatarId: String?,
        sharingOn: Boolean,
    ) {
        val data = buildMap<String, Any> {
            put("uid", uid)
            put("name", name)
            put("colorIndex", colorIndex.toLong())
            put("sharingOn", sharingOn)
            put("updatedAt", System.currentTimeMillis())
            put("avatarId", avatarId?.takeIf(String::isNotBlank) ?: FieldValue.delete())
        }
        db.collection("couples").document(coupleId).collection("members").document(uid)
            .set(data, SetOptions.merge()).await()
    }

    private suspend fun myProfile(
        coupleId: String,
        uid: String,
        name: String,
        colorIndex: Int,
        avatarId: String?,
    ): MemberProfile {
        val doc = db.collection("couples").document(coupleId)
            .collection("members").document(uid).get().await()
        return doc.toProfile().let {
            if (it.name.isEmpty()) it.copy(name = name, colorIndex = colorIndex, avatarId = avatarId) else it
        }
    }

    private suspend fun memberProfile(coupleId: String, uid: String): MemberProfile? {
        if (uid.isEmpty()) return null
        val doc = db.collection("couples").document(coupleId)
            .collection("members").document(uid).get().await()
        return if (!doc.exists()) null else doc.toProfile()
    }

    private fun DocumentSnapshot.toProfile(): MemberProfile = MemberProfile(
        uid = id,
        name = getString("name") ?: "",
        colorIndex = (getLong("colorIndex") ?: 0L).toInt(),
        sharingOn = getBoolean("sharingOn") ?: true,
        lastLocation = (get("loc") as? Map<*, *>)?.let { loc ->
            LocationSample(
                point = GeoPoint(
                    (loc["lat"] as? Number)?.toDouble() ?: 0.0,
                    (loc["lng"] as? Number)?.toDouble() ?: 0.0,
                ),
                accuracyM = ((loc["acc"] as? Number)?.toDouble() ?: 20.0).toFloat(),
                timestampMs = (loc["ts"] as? Number)?.toLong() ?: 0L,
                batteryPct = (loc["bat"] as? Number)?.toInt(),
                isCharging = loc["chg"] as? Boolean,
            )
        },
        nudgeAtMs = (getLong("nudgeAtMs") ?: 0L).takeIf { it > 0L },
        avatarId = getString("avatarId")?.takeIf(String::isNotBlank),
        lastNudgeType = NudgeType.fromId(getString("nudgeType")),
    )
}
