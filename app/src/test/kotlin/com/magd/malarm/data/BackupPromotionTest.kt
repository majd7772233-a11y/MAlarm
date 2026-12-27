package com.magd.malarm.data

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Backup promotion gate (audit A2): only values that parse may be rotated into the last-good
 * backup, so a corrupt primary can never poison the healthy copy during persist().
 *
 * The promotion logic lives in AlarmRepository (Android-bound); this test exercises the same
 * decision function [parsesAsJson] through the shared Gson codec contract, and pins the
 * end-to-end rule that an unparseable string fails the gate.
 */
class BackupPromotionTest {
    private val gson = Gson()

    /** Mirrors AlarmRepository.parsesAs: decode or fail — never throw. */
    private fun <T> parsesAsJson(json: String, type: Class<T>): Boolean = runCatching {
        gson.fromJson(json, type) != null
    }.getOrDefault(false)

    @Test
    fun healthyAlarmListPassesPromotionGate() {
        val json = gson.toJson(listOf(Alarm(id = 1, hour = 6), Alarm(id = 2, hour = 8)))
        assertTrue(parsesAsJson(json, Array<Alarm>::class.java))
    }

    @Test
    fun corruptPrimaryFailsPromotionGate() {
        // This is the exact value that must NOT overwrite alarms_v1_lastgood on the next persist.
        assertFalse(parsesAsJson("""{"id":1,"hour":7""", Array<Alarm>::class.java))
        assertFalse(parsesAsJson("garbage", Array<Alarm>::class.java))
        assertFalse(parsesAsJson("", Array<Alarm>::class.java))
    }

    @Test
    fun corruptSettingsAndProgressFailPromotionGate() {
        assertFalse(parsesAsJson("{not json", AppSettings::class.java))
        assertFalse(parsesAsJson("[1,2,3]", ProgressData::class.java))
    }

    @Test
    fun validSettingsAndProgressPassPromotionGate() {
        assertTrue(parsesAsJson(gson.toJson(AppSettings()), AppSettings::class.java))
        assertTrue(parsesAsJson(gson.toJson(ProgressData(points = 10)), ProgressData::class.java))
    }

    @Test
    fun explicitClearKeepsEmptyBackupSoResurrectionCannotHappen() {
        // deleteAlarm() mirrors the empty list into the backup when the last alarm is removed.
        // Simulate the load rule against that mirrored state: empty primary + empty backup must
        // resolve to empty (no resurrection), while empty primary + healthy backup still recovers.
        val emptyPrimary = "[]"
        val mirroredEmptyBackup = gson.toJson(emptyList<Alarm>())
        val recovered = BackupPolicy.resolve(
            primaryJson = emptyPrimary,
            backupJson = mirroredEmptyBackup,
            treatEmptyAsLoss = true,
            parse = { json -> gson.fromJson(json, Array<Alarm>::class.java)?.toList() },
            isEmpty = { it.isEmpty() },
            repair = { it }
        )
        assertEquals(emptyList<Alarm>(), recovered.value)
        assertFalse(recovered.recoveredFromBackup)

        val withHealthyBackup = BackupPolicy.resolve(
            primaryJson = emptyPrimary,
            backupJson = gson.toJson(listOf(Alarm(id = 1))),
            treatEmptyAsLoss = true,
            parse = { json -> gson.fromJson(json, Array<Alarm>::class.java)?.toList() },
            isEmpty = { it.isEmpty() },
            repair = { it }
        )
        assertEquals(listOf(1), withHealthyBackup.value!!.map { it.id })
        assertTrue(withHealthyBackup.recoveredFromBackup)
    }
}
