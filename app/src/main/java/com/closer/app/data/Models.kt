package com.closer.app.data

/** A rounded GPS point. */
data class GeoPoint(val lat: Double, val lng: Double)

data class LocationSample(
    val point: GeoPoint,
    val accuracyM: Float,
    val timestampMs: Long,
    val batteryPct: Int? = null,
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
) {
    val battery: Int? get() = batteryPct ?: lastLocation?.batteryPct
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
            snapshot.isLive -> Live
            snapshot.nearby -> Nearby
            snapshot.partnerUpdatedAtMs == null || (nowMs - snapshot.partnerUpdatedAtMs > 15 * 60 * 1000L) -> LastSeen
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
) {
    fun resolveStatus(nowMs: Long = System.currentTimeMillis()): String =
        ConnectionStatus.resolve(this, nowMs).label

    fun connectionStatus(nowMs: Long = System.currentTimeMillis()): ConnectionStatus =
        ConnectionStatus.resolve(this, nowMs)

    val statusText: String
        get() = resolveStatus()
}
