package com.closer.app.data

import android.content.Context
import org.json.JSONObject

/**
 * Widget snapshots live in plain SharedPreferences: the widget provider must
 * render synchronously on cold start / reboot, without spinning up DataStore.
 */
class SnapshotStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("closer_widget", Context.MODE_PRIVATE)

    fun save(s: WidgetSnapshot) {
        prefs.edit().putString("snapshot", toJson(s).toString()).apply()
    }

    fun load(): WidgetSnapshot = prefs.getString("snapshot", null)
        ?.let { runCatching { fromJson(JSONObject(it)) }.getOrNull() }
        ?: WidgetSnapshot()

    fun saveThemeMode(mode: AppThemeMode) {
        prefs.edit().putString("theme_mode", mode.name).apply()
    }

    fun loadThemeMode(): AppThemeMode =
        AppThemeMode.fromName(prefs.getString("theme_mode", null))

    private fun toJson(s: WidgetSnapshot) = JSONObject().apply {
        put("paired", s.paired)
        put("myInitial", s.myInitial)
        put("myColor", s.myColorIndex)
        put("partnerInitial", s.partnerInitial)
        put("partnerColor", s.partnerColorIndex)
        s.distanceM?.takeIf { it.isFinite() }?.let { put("distanceM", it) }
        s.myAccuracyM?.takeIf { it.isFinite() }?.let { put("myAccuracyM", it.toDouble()) }
        s.myUpdatedAtMs?.let { put("myAt", it) }
        s.partnerUpdatedAtMs?.let { put("partnerAt", it) }
        put("nearby", s.nearby)
        put("radiusM", s.radiusM)
        put("refreshing", s.refreshing)
        put("paused", s.paused)
        put("isLive", s.isLive)
        put("partnerName", s.partnerName)
        s.partnerNudgeAtMs?.let { put("partnerNudgeAtMs", it) }
        s.myAvatarId?.let { put("myAvatarId", it) }
        s.partnerAvatarId?.let { put("partnerAvatarId", it) }
        s.partnerBatteryPct?.let { put("partnerBatteryPct", it) }
        s.partnerIsCharging?.let { put("partnerIsCharging", it) }
        s.partnerNudgeType?.let { put("partnerNudgeType", it.id) }
    }

    private fun fromJson(j: JSONObject) = WidgetSnapshot(
        paired = j.optBoolean("paired", false),
        myInitial = j.optString("myInitial", "?"),
        myColorIndex = j.optInt("myColor", 0),
        partnerInitial = j.optString("partnerInitial", "?"),
        partnerColorIndex = j.optInt("partnerColor", 5),
        distanceM = if (j.has("distanceM")) j.getDouble("distanceM") else null,
        myAccuracyM = if (j.has("myAccuracyM")) j.getDouble("myAccuracyM").toFloat() else null,
        myUpdatedAtMs = if (j.has("myAt")) j.getLong("myAt") else null,
        partnerUpdatedAtMs = if (j.has("partnerAt")) j.getLong("partnerAt") else null,
        nearby = j.optBoolean("nearby", false),
        radiusM = j.optInt("radiusM", 200),
        refreshing = j.optBoolean("refreshing", false),
        paused = j.optBoolean("paused", false),
        isLive = j.optBoolean("isLive", false),
        partnerName = j.optString("partnerName", ""),
        partnerNudgeAtMs = if (j.has("partnerNudgeAtMs")) j.getLong("partnerNudgeAtMs") else null,
        myAvatarId = j.optString("myAvatarId").takeIf(String::isNotBlank),
        partnerAvatarId = j.optString("partnerAvatarId").takeIf(String::isNotBlank),
        partnerBatteryPct = if (j.has("partnerBatteryPct")) j.optInt("partnerBatteryPct") else null,
        partnerIsCharging = if (j.has("partnerIsCharging")) j.optBoolean("partnerIsCharging") else null,
        partnerNudgeType = NudgeType.fromId(j.optString("partnerNudgeType").takeIf(String::isNotBlank)),
    )
}
