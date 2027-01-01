package com.closer.app.notify

import android.content.Context
import com.closer.app.di.AppContainer
import com.closer.app.location.DistanceMath
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Edge-triggered nearby alert and partner-nudge delivery. */
object ProximityChecker {

    private const val PREFS_NAME = "closer_state"
    private const val KEY = "was_nearby"
    private const val NUDGE_FRESH_MS = 10 * 60 * 1000L
    private val checkMutex = Mutex()

    suspend fun check(c: AppContainer, state: com.closer.app.data.CoupleState?, snap: com.closer.app.data.WidgetSnapshot) =
        checkMutex.withLock {
            val prefs = c.appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val quiet = c.notifier.isQuietHour(
                c.settings.quietFrom.first(),
                c.settings.quietTo.first(),
            )

            val partner = state?.partner
            val nudgeAt = partner?.nudgeAtMs
            if (state != null && partner != null && nudgeAt != null && nudgeAt > 0L) {
                val key = "nudge_seen_${state.coupleId}_${partner.uid}"
                val lastSeen = prefs.getLong(key, 0L)
                if (nudgeAt > lastSeen) {
                    val fresh = System.currentTimeMillis() - nudgeAt <= NUDGE_FRESH_MS
                    if ((lastSeen > 0L || fresh) && !quiet) {
                        c.notifier.nudge(partner.name, partner.lastNudgeType)
                    }
                    prefs.edit().putLong(key, nudgeAt).apply()
                }
            }

            if (state == null) return@withLock
            val nearKey = "${KEY}_${state.coupleId}"
            if (snap.distanceM == null) {
                prefs.edit().putBoolean(nearKey, false).apply()
                return@withLock
            }
            val was = prefs.getBoolean(nearKey, false)
            val isNear = snap.nearby && !snap.paused

            if (isNear && !was) {
                val alertsOn = c.settings.nearAlerts.first()
                if (alertsOn && partner != null && !quiet) {
                    c.notifier.proximity(partner.name, DistanceMath.formatDistance(snap.distanceM))
                }
            }
            prefs.edit().putBoolean(nearKey, isNear).apply()
        }

    fun clearForCouple(context: Context, coupleId: String?) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit().remove(KEY)
        if (!coupleId.isNullOrBlank()) editor.remove("${KEY}_$coupleId")
        editor.apply()
    }
}
