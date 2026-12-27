package com.closer.app

import com.closer.app.location.DistanceMilestone
import org.junit.Assert.assertEquals
import org.junit.Test

class DistanceMilestoneTest {

    @Test
    fun `null or invalid distance maps to FAR`() {
        assertEquals(DistanceMilestone.FAR, DistanceMilestone.forDistance(null, 200))
        assertEquals(DistanceMilestone.FAR, DistanceMilestone.forDistance(Double.NaN, 200))
        assertEquals(DistanceMilestone.FAR, DistanceMilestone.forDistance(-5.0, 200))
    }

    @Test
    fun `very close maps to SAME_ROOM including boundary`() {
        assertEquals(DistanceMilestone.SAME_ROOM, DistanceMilestone.forDistance(0.0, 200))
        assertEquals(DistanceMilestone.SAME_ROOM, DistanceMilestone.forDistance(15.0, 200))
    }

    @Test
    fun `within radius maps to WITHIN_REACH up to boundary`() {
        assertEquals(DistanceMilestone.WITHIN_REACH, DistanceMilestone.forDistance(15.1, 200))
        assertEquals(DistanceMilestone.WITHIN_REACH, DistanceMilestone.forDistance(200.0, 200))
    }

    @Test
    fun `same city covers beyond radius up to 50 km`() {
        assertEquals(DistanceMilestone.SAME_CITY, DistanceMilestone.forDistance(200.1, 200))
        assertEquals(DistanceMilestone.SAME_CITY, DistanceMilestone.forDistance(50_000.0, 200))
        assertEquals(DistanceMilestone.FAR, DistanceMilestone.forDistance(50_000.1, 200))
    }

    @Test
    fun `larger radius still wins over same city threshold`() {
        assertEquals(DistanceMilestone.WITHIN_REACH, DistanceMilestone.forDistance(60_000.0, 100_000))
    }
}
