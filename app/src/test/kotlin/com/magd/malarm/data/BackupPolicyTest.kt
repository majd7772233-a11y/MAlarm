package com.magd.malarm.data

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Last-good backup resolution (audit A2): corruption or a sudden "no alarms" value must restore
 * from the backup instead of silently replacing user data with an empty default.
 */
class BackupPolicyTest {
    private val gson = Gson()

    private fun parseAlarms(json: String): List<Alarm>? =
        gson.fromJson(json, Array<Alarm>::class.java)?.toList()

    private fun alarmJson(vararg ids: Int): String =
        gson.toJson(ids.map { Alarm(id = it, hour = 7) })

    @Test
    fun healthyPrimaryWinsAndIsNotMarkedRecovered() {
        val res = BackupPolicy.resolve(
            primaryJson = alarmJson(1, 2),
            backupJson = alarmJson(9),
            treatEmptyAsLoss = true,
            parse = { parseAlarms(it) },
            isEmpty = { it.isEmpty() },
            repair = { it }
        )
        assertEquals(listOf(1, 2), res.value!!.map { it.id })
        assertFalse(res.recoveredFromBackup)
    }

    @Test
    fun corruptPrimaryRestoresFromBackup() {
        val res = BackupPolicy.resolve(
            primaryJson = "{\"broken json!!!",
            backupJson = alarmJson(3),
            treatEmptyAsLoss = true,
            parse = { parseAlarms(it) },
            isEmpty = { it.isEmpty() },
            repair = { it }
        )
        assertEquals(listOf(3), res.value!!.map { it.id })
        assertTrue(res.recoveredFromBackup)
    }

    @Test
    fun emptyAlarmsRestoredFromBackup() {
        // "[]" is a legitimate JSON alarm list — but a user with a healthy backup does not lose
        // every alarm by accident. Treat the empty list as loss and restore.
        val res = BackupPolicy.resolve(
            primaryJson = "[]",
            backupJson = alarmJson(5, 6),
            treatEmptyAsLoss = true,
            parse = { parseAlarms(it) },
            isEmpty = { it.isEmpty() },
            repair = { it }
        )
        assertEquals(listOf(5, 6), res.value!!.map { it.id })
        assertTrue(res.recoveredFromBackup)
    }

    @Test
    fun emptyAlarmsWithoutBackupStaysEmpty() {
        // First launch / a user who really deleted every alarm: no backup to save us, and no
        // false "recovered" flag either.
        val res = BackupPolicy.resolve(
            primaryJson = "[]",
            backupJson = null,
            treatEmptyAsLoss = true,
            parse = { parseAlarms(it) },
            isEmpty = { it.isEmpty() },
            repair = { it }
        )
        assertEquals(emptyList<Alarm>(), res.value)
        assertFalse(res.recoveredFromBackup)
    }

    @Test
    fun emptyProgressIsLegitimateAndNotRecovered() {
        // clearStatistics() writes an empty ProgressData on purpose; that must never be
        // "recovered" from the backup, or stats could never truly be cleared.
        val res = BackupPolicy.resolve(
            primaryJson = gson.toJson(ProgressData()),
            backupJson = gson.toJson(ProgressData(points = 500)),
            treatEmptyAsLoss = false,
            parse = { gson.fromJson(it, ProgressData::class.java) },
            isEmpty = { false },
            repair = { it }
        )
        assertEquals(0, res.value!!.points)
        assertFalse(res.recoveredFromBackup)
    }

    @Test
    fun missingPrimaryWithNoBackupYieldsNull() {
        val res = BackupPolicy.resolve(
            primaryJson = null,
            backupJson = null,
            treatEmptyAsLoss = true,
            parse = { parseAlarms(it) },
            isEmpty = { it.isEmpty() },
            repair = { it }
        )
        assertNull(res.value)
        assertFalse(res.recoveredFromBackup)
    }

    @Test
    fun corruptPrimaryAndCorruptBackupYieldsParsedPrimaryOrNull() {
        val res = BackupPolicy.resolve(
            primaryJson = "{\"still broken",
            backupJson = "{{{ nope",
            treatEmptyAsLoss = true,
            parse = { parseAlarms(it) },
            isEmpty = { it.isEmpty() },
            repair = { it }
        )
        assertNull(res.value)
        assertFalse(res.recoveredFromBackup)
    }

    @Test
    fun repairNormalisesPartialProgress() {
        val partial = "{\"points\":42,\"stats\":null,\"unlocked\":null,\"completedChallengeTypes\":null}"
        val res = BackupPolicy.resolve(
            primaryJson = partial,
            backupJson = null,
            treatEmptyAsLoss = false,
            parse = { gson.fromJson(it, ProgressData::class.java) },
            isEmpty = { false },
            repair = { raw ->
                ProgressData(
                    stats = raw.stats ?: emptyMap(),
                    unlocked = raw.unlocked ?: emptyMap(),
                    points = raw.points,
                    completedChallengeTypes = raw.completedChallengeTypes ?: emptySet(),
                    lateNightSets = raw.lateNightSets,
                    bestStreak = raw.bestStreak,
                    bestNoSnoozeStreak = raw.bestNoSnoozeStreak,
                    fastestSolveMs = raw.fastestSolveMs
                )
            }
        )
        assertEquals(42, res.value!!.points)
        assertTrue(res.value!!.stats.isEmpty())
        assertTrue(res.value!!.unlocked.isEmpty())
    }
}
