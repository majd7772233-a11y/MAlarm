package com.magd.malarm.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Phase 2 Night Owl semantics (finding 13): the counter now reflects alarms actually solved
 * between 00:00–04:59 (incremented in `recordSuccess`), and the catalogue holds 14 entries
 * (finding 14) matching the docs.
 */
class NightOwlTest {

    private fun nightOwlProgress(lateNightSets: Int): Int {
        val def = Achievements.all.single { it.id == "NIGHT_OWL" }
        val progress = ProgressData(lateNightSets = lateNightSets)
        return ProgressCalculator.achievementProgress(def, progress, ProgressCalculator.evaluate(progress))
    }

    @Test
    fun nightOwlProgressTracksCompletedLateNightAlarmsOnly() {
        assertEquals(0, nightOwlProgress(0))
        assertEquals(1, nightOwlProgress(1))
        assertEquals(1, nightOwlProgress(3))
    }

    @Test
    fun achievementsCatalogueHas14Entries() {
        assertEquals(14, Achievements.all.size)
    }
}
