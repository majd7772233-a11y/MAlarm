package com.magd.malarm

import com.google.gson.Gson
import com.magd.malarm.data.Alarm
import com.magd.malarm.data.AppState
import com.magd.malarm.data.BackupCodec
import com.magd.malarm.data.BackupPolicy
import com.magd.malarm.data.RepeatDays
import com.magd.malarm.tools.TimerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for the A1/A4 fixes:
 * - A1: importing an intentionally empty alarm list must not resurrect old alarms after relaunch
 *   (importStateJson mirrors "[]" into the last-good backup, like deleteAlarm does).
 * - A4: a persisted system-timer end can restore the countdown, and overdue ends finish.
 */
class FixesRegressionTest {
    private val gson = Gson()

    @Test
    fun importOfEmptyAlarmListStaysEmptyAfterRelaunch() {
        // 1) Import a valid backup whose alarm list is deliberately empty.
        val json = BackupCodec.exportJson(AppState(alarms = emptyList()), gson, exportedAt = 1L)
        val result = BackupCodec.importJson(json, gson)
        assertTrue(result is BackupCodec.ImportResult.Success)
        val imported = (result as BackupCodec.ImportResult.Success).state
        assertEquals(0, imported.alarms.size)

        // 2) importStateJson mirrors "[]" into alarms_v1_lastgood, so on the next launch
        //    BackupPolicy sees primary "[]" + backup "[]" and must NOT resurrect anything.
        val resolved = BackupPolicy.resolve(
            primaryJson = "[]",
            backupJson = "[]",
            treatEmptyAsLoss = true,
            parse = { gson.fromJson(it, Array<Alarm>::class.java)?.toList() },
            isEmpty = { it.isEmpty() },
            repair = { it }
        )
        assertEquals(0, resolved.value?.size)
        assertFalse(resolved.recoveredFromBackup)
    }

    @Test
    fun emptyPrimaryWithStaleBackupWouldResurrectWithoutMirror() {
        // Documents why the A1 mirror matters: empty primary + healthy stale backup recovers.
        val staleBackup = gson.toJson(listOf(Alarm(id = 1, hour = 7)))
        val resolved = BackupPolicy.resolve(
            primaryJson = "[]",
            backupJson = staleBackup,
            treatEmptyAsLoss = true,
            parse = { gson.fromJson(it, Array<Alarm>::class.java)?.toList() },
            isEmpty = { it.isEmpty() },
            repair = { it }
        )
        assertEquals(1, resolved.value?.size)
        assertTrue(resolved.recoveredFromBackup)
    }

    @Test
    fun arabWeekMasksMatchSiteTemplates() {
        // Display indices: 0=Sun .. 6=Sat. Workdays Sun-Thu, weekend Fri-Sat.
        for (i in 0..6) {
            assertEquals("weekday bit $i", i in 0..4, RepeatDays.isSet(RepeatDays.WEEKDAYS, i))
            assertEquals("weekend bit $i", i in 5..6, RepeatDays.isSet(RepeatDays.WEEKEND, i))
        }
    }

    @Test
    fun timerRestoreResumesCountdownFromWallClockEnd() {
        var nowMs = 1_000L
        val timer = TimerState(now = { nowMs })
        timer.restoreFromSystem(endAtWallMs = 70_000L, totalDurationMs = 60_000L, nowWallMs = 10_000L)
        assertTrue(timer.running)
        assertFalse(timer.finished)
        assertEquals(60_000L, timer.remainingMs())
        nowMs = 31_000L
        assertEquals(30_000L, timer.remainingMs())
        timer.tick()
        assertTrue(timer.running)
        nowMs = 61_000L
        timer.tick()
        assertTrue(timer.finished)
    }

    @Test
    fun timerRestoreOverdueMarksFinished() {
        val timer = TimerState(now = { 0L })
        timer.restoreFromSystem(endAtWallMs = 5_000L, totalDurationMs = 60_000L, nowWallMs = 9_000L)
        assertFalse(timer.running)
        assertTrue(timer.finished)
        assertEquals(0L, timer.remainingMs())
    }
}
