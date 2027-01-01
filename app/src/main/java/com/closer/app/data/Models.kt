package com.closer.app.data

/** Cute quick-reaction nudges sent over the private couple channel. */
enum class NudgeType(
    val id: String,
    val label: String,
    val shortVerb: String,
    val notifAction: String,
    val hapticPatternMs: LongArray,
) {
    MISS_YOU(
        id = "miss_you",
        label = "Miss you",
        shortVerb = "misses you",
        notifAction = "is missing you right now",
        hapticPatternMs = longArrayOf(0, 55, 80, 55),
    ),
    HUG(
        id = "hug",
        label = "Hug",
        shortVerb = "sent a hug",
        notifAction = "wrapped you in a warm hug",
        hapticPatternMs = longArrayOf(0, 140, 60, 140),
    ),
    KISS(
        id = "kiss",
        label = "Kiss",
        shortVerb = "sent a kiss",
        notifAction = "blew you a sweet kiss",
        hapticPatternMs = longArrayOf(0, 35, 55, 70),
    ),
    ON_MY_WAY(
        id = "on_my_way",
        label = "On my way",
        shortVerb = "is on the way",
        notifAction = "is heading your way!",
        hapticPatternMs = longArrayOf(0, 45, 45, 45, 45, 90),
    ),
    HEARTBEAT(
        id = "heartbeat",
        label = "Heartbeat",
        shortVerb = "sent a heartbeat",
        notifAction = "sent their heartbeat to yours",
        hapticPatternMs = longArrayOf(0, 65, 95, 110, 260, 65, 95, 110),
    );

    fun notifTitle(partnerName: String): String {
        val who = partnerName.ifBlank { "Your person" }
        return "$who $notifAction"
    }

    val notifBody: String
        get() = when (this) {
            MISS_YOU -> "Tap to see how close you are."
            HUG -> "Sending a cozy squeeze across the miles."
            KISS -> "Tap to send one right back."
            ON_MY_WAY -> "Watch the distance shrink live."
            HEARTBEAT -> "Ba-dum, ba-dum — thinking of you."
        }

    companion object {
        fun fromId(raw: String?): NudgeType? =
            raw?.let { key -> entries.firstOrNull { it.id.equals(key, ignoreCase = true) } }
    }
}

/** App & widget visual theme preference. */
enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    BLUSH_LIGHT("Blush"),
    AFTERGLOW_DARK("Afterglow");

    companion object {
        fun fromName(raw: String?): AppThemeMode =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

/** A rounded GPS point. */
data class GeoPoint(val lat: Double, val lng: Double)

data class LocationSample(
    val point: GeoPoint,
    val accuracyM: Float,
    val timestampMs: Long,
    val batteryPct: Int? = null,
    val isCharging: Boolean? = null,
) {
    val battery: Int? get() = batteryPct
}

data class MemberProfile(
    val uid: String,
    val name: String,
    val colorIndex: Int,
    val sharingOn: Boolean = true,
    val lastLocation: LocationSample? = null,
    val batteryPct: Int? = null,
    /** Millisecond timestamp of the last nudge this member sent, if any. */
    val nudgeAtMs: Long? = null,
    /** Optional cute badge id drawn inside the lens instead of the initial. */
    val avatarId: String? = null,
    /** Whether the member's phone was charging at the last update. */
    val isCharging: Boolean? = null,
    /** Kind of the most recent nudge sent by this member. */
    val lastNudgeType: NudgeType? = null,
) {
    val battery: Int? get() = batteryPct ?: lastLocation?.batteryPct
    val charging: Boolean? get() = isCharging ?: lastLocation?.isCharging
    val initial: String
        get() = name.firstInitial()
}

/** First visible character of a display name, safe for supplementary-plane Unicode and surrogate pairs. */
fun String.firstInitial(): String {
    val trimmed = trim()
    if (trimmed.isEmpty()) return "?"
    val codePoint = trimmed.codePointAt(0)
    return String(Character.toChars(codePoint)).uppercase()
}

data class CoupleState(
    val coupleId: String,
    val code: String,
    val radiusM: Int,
    val me: MemberProfile,
    val partner: MemberProfile?,
) {
    val paired: Boolean get() = partner != null
}

enum class ShareMode { ECO, LIVE }

enum class ConnectionStatus(val label: String) {
    Live("Live"),
    Connected("Connected"),
    Nearby("Nearby"),
    Paused("Paused"),
    LastSeen("Last seen");

    /** Widget/UI display alias kept for callers that distinguish display text. */
    val displayLabel: String get() = label

    companion object {
        fun resolve(snapshot: WidgetSnapshot, nowMs: Long = System.currentTimeMillis()): ConnectionStatus = when {
            snapshot.paused -> Paused
            snapshot.partnerUpdatedAtMs == null || (nowMs - snapshot.partnerUpdatedAtMs > 15 * 60 * 1000L) -> LastSeen
            snapshot.nearby -> Nearby
            snapshot.isLive -> Live
            else -> Connected
        }
    }
}

/** Everything the spectacles widget needs to draw itself, kept fresh in prefs for cold starts. */
data class WidgetSnapshot(
    val paired: Boolean = false,
    val myInitial: String = "?",
    val myColorIndex: Int = 0,
    val partnerInitial: String = "?",
    val partnerColorIndex: Int = 5,
    val distanceM: Double? = null,
    val myAccuracyM: Float? = null,
    val myUpdatedAtMs: Long? = null,
    val partnerUpdatedAtMs: Long? = null,
    val nearby: Boolean = false,
    val radiusM: Int = 200,
    val refreshing: Boolean = false,
    val paused: Boolean = false,
    val isLive: Boolean = false,
    val partnerName: String = "",
    val partnerNudgeAtMs: Long? = null,
    val myAvatarId: String? = null,
    val partnerAvatarId: String? = null,
    val partnerBatteryPct: Int? = null,
    val partnerIsCharging: Boolean? = null,
    val partnerNudgeType: NudgeType? = null,
) {
    fun resolveStatus(nowMs: Long = System.currentTimeMillis()): String =
        ConnectionStatus.resolve(this, nowMs).label

    fun connectionStatus(nowMs: Long = System.currentTimeMillis()): ConnectionStatus =
        ConnectionStatus.resolve(this, nowMs)

    val statusText: String
        get() = resolveStatus()
}
