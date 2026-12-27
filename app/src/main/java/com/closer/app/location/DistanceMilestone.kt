package com.closer.app.location

/**
 * Distance tiers used for gentle in-app micro-celebrations.
 * Rank increases as the two of you get closer.
 */
enum class DistanceMilestone(val rank: Int, val label: String) {
    FAR(0, ""),
    SAME_CITY(1, "Same city"),
    WITHIN_REACH(2, "Within reach"),
    SAME_ROOM(3, "Same room");

    companion object {
        const val SAME_ROOM_M = 15.0
        const val SAME_CITY_M = 50_000.0

        fun forDistance(distanceM: Double?, radiusM: Int): DistanceMilestone {
            if (distanceM == null || !distanceM.isFinite() || distanceM < 0.0) return FAR
            return when {
                distanceM <= SAME_ROOM_M -> SAME_ROOM
                distanceM <= radiusM.toDouble() -> WITHIN_REACH
                distanceM <= SAME_CITY_M -> SAME_CITY
                else -> FAR
            }
        }
    }
}
