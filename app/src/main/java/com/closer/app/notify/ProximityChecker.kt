package com.closer.app.notify

import android.content.Context
import com.closer.app.di.AppContainer
import com.closer.app.location.DistanceMath
import kotlinx.coroutines.flow.first

/** Edge-triggered nearby alert and partner-nudge delivery. */
object ProximityChecker {

    private const val KEY = "was_nearby"
    private const val NUDGE_FRESH_MS = 10 * 60 * 1000L

    suspend fun check(c: AppContainer, state: com.closer.app.data.CoupleState?, snap: com.closer.app.data.WidgetSnapshot) {
        val prefs = c.appContext.getSharedPreferences("closer_state", Context.MODE_PRIVATE)
        val quiet = c.notifier.isQuietHour(
            c.settings.quietFrom.first(),
            c.settings.quietTo.first(),
        )

        // Playful nudge: notify once per new partner timestamp. The very first
        // snapshot only sets a baseline unless the nudge is fresh (e.g. arrived
        // while the app was closed).
        val partner = state?.partner
        val nudgeAt = partner?.nudgeAtMs
        if (state != null && partner != null && nudgeAt != null && nudgeAt > 0L) {
            val key = "nudge_seen_${state.coupleId}_${partner.uid}"
            val lastSeen = prefs.getLong(key, 0L)
            if (nudgeAt > lastSeen) {
                val fresh = System.currentTimeMillis() - nudgeAt <= NUDGE_FRESH_MS
                if ((lastSeen > 0L || fresh) && !quiet) {
                    c.notifier.nudge(partner.name)
                }
                prefs.edit().putLong(key, nudgeAt).apply()
            }
        }

        if (state == null || snap.distanceM == null) {
            prefs.edit().putBoolean(KEY, false).apply()
            return
        }
        val was = prefs.getBoolean(KEY, false)
        val isNear = snap.nearby && !snap.paused

        if (isNear && !was) {
            val alertsOn = c.settings.nearAlerts.first()
            if (alertsOn && partner != null && !quiet) {
                c.notifier.proximity(partner.name, DistanceMath.formatDistance(snap.distanceM))
            }
        }
        prefs.edit().putBoolean(KEY, isNear).apply()
    }
}
