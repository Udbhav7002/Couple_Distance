package com.closer.app.backend.relay

import com.closer.app.data.CoupleState
import com.closer.app.data.MemberProfile
import com.closer.app.data.NudgeType
import org.json.JSONObject

/**
 * Thread-safe, monotonically ordered couple state fold for one ntfy topic.
 * Prevents stale or redelivered messages from overwriting newer values,
 * validates sender membership on `radius` updates, and handles unpair from
 * either partner.
 */
internal class NtfyState(val code: String) {
    private val lock = Any()
    var radius = 200
        private set
    var creator: MemberProfile? = null
        private set
    var joiner: MemberProfile? = null
        private set
    private var creatorUnpaired = false
    private var creatorUnpairedAtMs = 0L
    private var joinerUnpairedAtMs = 0L

    private var radiusUpdatedAtMs = 0L
    private var radiusServerTimeSec = 0L
    private var creatorLocTs = 0L
    private var joinerLocTs = 0L
    private var creatorSharingTs = 0L
    private var joinerSharingTs = 0L
    private var creatorProfileTs = 0L
    private var joinerProfileTs = 0L

    private fun optAvatar(j: JSONObject): String? =
        if (j.isNull("avatarId")) null else j.optString("avatarId").takeIf(String::isNotBlank)

    fun apply(j: JSONObject, serverTimeSec: Long = 0L) = synchronized(lock) {
        val u = j.optString("uid")
        val eventTs = j.optLong("updatedAtMs", 0L)
        when (j.optString("action")) {
            "create" -> {
                if (radiusUpdatedAtMs == 0L && radiusServerTimeSec == 0L) {
                    radius = j.optInt("radiusM", radius)
                }
                val known = creator
                val avatarId = optAvatar(j)
                creator = when {
                    known == null -> MemberProfile(
                        uid = u,
                        name = j.optString("name"),
                        colorIndex = j.optInt("colorIndex"),
                        avatarId = avatarId,
                    )
                    known.uid == u && creatorProfileTs == 0L -> known.copy(
                        name = j.optString("name", known.name),
                        colorIndex = j.optInt("colorIndex", known.colorIndex),
                        avatarId = if (j.has("avatarId")) avatarId else known.avatarId,
                    )
                    else -> known
                }
            }
            "join" -> {
                if (u.isEmpty() || u == creator?.uid) return@synchronized
                if (joinerUnpairedAtMs > 0L && eventTs > 0L && eventTs < joinerUnpairedAtMs) return@synchronized
                val known = joiner
                val avatarId = optAvatar(j)
                joiner = when {
                    known == null -> MemberProfile(
                        uid = u,
                        name = j.optString("name"),
                        colorIndex = j.optInt("colorIndex"),
                        avatarId = avatarId,
                    )
                    known.uid == u && joinerProfileTs == 0L -> known.copy(
                        name = j.optString("name", known.name),
                        colorIndex = j.optInt("colorIndex", known.colorIndex),
                        avatarId = if (j.has("avatarId")) avatarId else known.avatarId,
                    )
                    else -> known
                }
            }
            "loc" -> {
                val sample = runCatching { RelayJson.locationSampleFromJson(j) }.getOrNull() ?: return@synchronized
                when (u) {
                    creator?.uid -> if (sample.timestampMs >= creatorLocTs) {
                        creatorLocTs = sample.timestampMs
                        creator = creator?.copy(
                            lastLocation = sample,
                            batteryPct = sample.batteryPct ?: creator?.batteryPct,
                            isCharging = sample.isCharging ?: creator?.isCharging,
                        )
                    }
                    joiner?.uid -> if (sample.timestampMs >= joinerLocTs) {
                        joinerLocTs = sample.timestampMs
                        joiner = joiner?.copy(
                            lastLocation = sample,
                            batteryPct = sample.batteryPct ?: joiner?.batteryPct,
                            isCharging = sample.isCharging ?: joiner?.isCharging,
                        )
                    }
                }
            }
            "sharing" -> {
                val on = j.optBoolean("sharingOn", true)
                when (u) {
                    creator?.uid -> if (shouldApply(eventTs, creatorSharingTs)) {
                        if (eventTs > 0L) creatorSharingTs = eventTs
                        creator = creator?.copy(sharingOn = on)
                    }
                    joiner?.uid -> if (shouldApply(eventTs, joinerSharingTs)) {
                        if (eventTs > 0L) joinerSharingTs = eventTs
                        joiner = joiner?.copy(sharingOn = on)
                    }
                }
            }
            "radius" -> {
                if (creator != null || joiner != null) {
                    if (u.isEmpty() || (u != creator?.uid && u != joiner?.uid)) return@synchronized
                }
                // Prefer ntfy server-assigned timestamps so cross-device clock skew never blocks updates.
                val apply = if (serverTimeSec > 0L) {
                    serverTimeSec >= radiusServerTimeSec
                } else {
                    shouldApply(eventTs, radiusUpdatedAtMs)
                }
                if (apply) {
                    if (serverTimeSec > 0L) radiusServerTimeSec = serverTimeSec
                    if (eventTs > 0L) radiusUpdatedAtMs = eventTs
                    radius = j.optInt("radiusM", radius)
                }
            }
            "profile" -> {
                val name = j.optString("name")
                val color = j.optInt("colorIndex")
                val hasAvatar = j.has("avatarId")
                val avatarId = optAvatar(j)
                when (u) {
                    creator?.uid -> if (shouldApply(eventTs, creatorProfileTs)) {
                        if (eventTs > 0L) creatorProfileTs = eventTs
                        creator = creator?.copy(
                            name = name,
                            colorIndex = color,
                            avatarId = if (hasAvatar) avatarId else creator?.avatarId,
                        )
                    }
                    joiner?.uid -> if (shouldApply(eventTs, joinerProfileTs)) {
                        if (eventTs > 0L) joinerProfileTs = eventTs
                        joiner = joiner?.copy(
                            name = name,
                            colorIndex = color,
                            avatarId = if (hasAvatar) avatarId else joiner?.avatarId,
                        )
                    }
                }
            }
            "nudge" -> {
                val at = j.optLong("nudgeAtMs", j.optLong("ts", 0L))
                val type = NudgeType.fromId(if (j.isNull("nudgeType")) null else j.optString("nudgeType").takeIf(String::isNotBlank))
                if (at > 0L) {
                    when (u) {
                        creator?.uid -> if (at >= (creator?.nudgeAtMs ?: 0L)) {
                            creator = creator?.copy(
                                nudgeAtMs = at,
                                lastNudgeType = type ?: creator?.lastNudgeType,
                            )
                        }
                        joiner?.uid -> if (at >= (joiner?.nudgeAtMs ?: 0L)) {
                            joiner = joiner?.copy(
                                nudgeAtMs = at,
                                lastNudgeType = type ?: joiner?.lastNudgeType,
                            )
                        }
                    }
                }
            }
            "unpair" -> {
                when (u) {
                    creator?.uid -> {
                        if (eventTs == 0L || eventTs >= creatorUnpairedAtMs) {
                            creatorUnpaired = true
                            if (eventTs > 0L) creatorUnpairedAtMs = eventTs
                        }
                    }
                    joiner?.uid -> {
                        if (eventTs == 0L || eventTs >= joinerUnpairedAtMs) {
                            joiner = null
                            joinerLocTs = 0L
                            joinerSharingTs = 0L
                            joinerProfileTs = 0L
                            if (eventTs > 0L) joinerUnpairedAtMs = eventTs
                        }
                    }
                }
            }
        }
    }

    private fun shouldApply(incomingTs: Long, currentTs: Long): Boolean =
        if (incomingTs > 0L) incomingTs >= currentTs else currentTs == 0L

    fun build(coupleId: String, myUid: String): CoupleState? = synchronized(lock) {
        val creatorNow = creator ?: return@synchronized null
        val me = if (myUid == creatorNow.uid) creatorNow else (joiner ?: return@synchronized null)
        val partner = when {
            myUid == creatorNow.uid -> joiner
            creatorUnpaired -> null
            else -> creatorNow
        }
        CoupleState(
            coupleId = coupleId,
            code = code,
            radiusM = radius,
            me = me,
            partner = partner,
        )
    }

    fun toJson(): JSONObject = synchronized(lock) {
        JSONObject().apply {
            put("radius", radius)
            put("creatorUnpaired", creatorUnpaired)
            put("creatorUnpairedAtMs", creatorUnpairedAtMs)
            put("joinerUnpairedAtMs", joinerUnpairedAtMs)
            put("radiusUpdatedAtMs", radiusUpdatedAtMs)
            put("radiusServerTimeSec", radiusServerTimeSec)
            put("creatorLocTs", creatorLocTs)
            put("joinerLocTs", joinerLocTs)
            put("creatorSharingTs", creatorSharingTs)
            put("joinerSharingTs", joinerSharingTs)
            put("creatorProfileTs", creatorProfileTs)
            put("joinerProfileTs", joinerProfileTs)
            creator?.let { put("creator", RelayJson.memberToJson(it)) }
            joiner?.let { put("joiner", RelayJson.memberToJson(it)) }
        }
    }

    companion object {
        fun fromJson(code: String, j: JSONObject): NtfyState = NtfyState(code).apply {
            radius = j.optInt("radius", radius)
            creatorUnpaired = j.optBoolean("creatorUnpaired", false)
            creatorUnpairedAtMs = j.optLong("creatorUnpairedAtMs", 0L)
            joinerUnpairedAtMs = j.optLong("joinerUnpairedAtMs", 0L)
            radiusUpdatedAtMs = j.optLong("radiusUpdatedAtMs", 0L)
            radiusServerTimeSec = j.optLong("radiusServerTimeSec", 0L)
            creatorLocTs = j.optLong("creatorLocTs", 0L)
            joinerLocTs = j.optLong("joinerLocTs", 0L)
            creatorSharingTs = j.optLong("creatorSharingTs", 0L)
            joinerSharingTs = j.optLong("joinerSharingTs", 0L)
            creatorProfileTs = j.optLong("creatorProfileTs", 0L)
            joinerProfileTs = j.optLong("joinerProfileTs", 0L)
            if (j.has("creator") && !j.isNull("creator")) {
                creator = RelayJson.memberFromJson(j.getJSONObject("creator"))
            }
            if (j.has("joiner") && !j.isNull("joiner")) {
                joiner = RelayJson.memberFromJson(j.getJSONObject("joiner"))
            }
        }
    }
}
