package com.magd.malarm.data

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 2 data-integrity tests: schema migration/normalisation (finding 3) and the manual
 * export/import envelope. Legacy documents are simulated with raw JSON missing newer fields,
 * which is exactly what Gson handed to older installs.
 */
class StoreSchemaTest {
    private val gson = Gson()

    @Test
    fun legacyAlarmMissingNewerFieldsRegainsDefaults() {
        // v0-era JSON: no smartVibration/gradualWake/category/createdAt/snoozeMinutes.
        val legacy = """[{"id":3,"hour":7,"minute":15,"label":"Old","repeatDays":0,"enabled":true}]"""
        val alarms = gson.fromJson(legacy, Array<Alarm>::class.java).toList()
        val migrated = StoreSchema.migrate(0, alarms, AppSettings(), ProgressData())
        val a = migrated.alarms.single()
        assertEquals(3, a.id)
        assertEquals(7, a.hour)
        assertEquals(5, a.snoozeMinutes)
        assertEquals(ChallengeType.MATH, a.challengeType)
        assertEquals(ChallengeDifficulty.NORMAL, a.difficultyLevel)
        assertEquals(AlarmCategory.GENERAL, a.categoryType)
        assertEquals("", a.ringtoneName)
    }

    @Test
    fun normaliseClampsRangesAndRepairsDuplicateIds() {
        val raw = listOf(
            Alarm(id = 1, hour = 99, minute = -5, snoozeMinutes = 0),
            Alarm(id = 1, hour = 6, minute = 30),
            Alarm(id = 0, hour = 8)
        )
        val fixed = StoreSchema.normaliseAlarms(raw)
        assertEquals(23, fixed[0].hour)
        assertEquals(0, fixed[0].minute)
        assertEquals(5, fixed[0].snoozeMinutes)
        assertEquals(3, fixed.map { it.id }.toSet().size)
        assertTrue(fixed.all { it.id > 0 })
    }

    @Test
    fun normaliseProgressAndSettingsClampNegatives() {
        val p = StoreSchema.normaliseProgress(ProgressData(points = -10, lateNightSets = -2, fastestSolveMs = -5L))
        assertEquals(0, p.points)
        assertEquals(0, p.lateNightSets)
        assertEquals(0L, p.fastestSolveMs)
        val s = StoreSchema.normaliseSettings(AppSettings(defaultSnoozeMinutes = 999, fontSizeSp = 99))
        assertEquals(5, s.defaultSnoozeMinutes)
        assertEquals(12, s.fontSizeSp)
    }

    @Test
    fun normaliseAndMigrationAssignStableUniqueUids() {
        val legacy = listOf(Alarm(id = 1, hour = 6), Alarm(id = 2, hour = 7))
        val migrated = StoreSchema.migrate(1, legacy, AppSettings(), ProgressData())
        val uids = migrated.alarms.map { it.uid }
        assertEquals(2, uids.toSet().size)
        assertTrue(uids.all { it.isNotBlank() })

        // Re-normalising an already migrated document preserves the same identities.
        val again = StoreSchema.normaliseAlarms(migrated.alarms)
        assertEquals(uids, again.map { it.uid })

        // A newer alarm with a recycled numeric id gets a different uid.
        val recycled = StoreSchema.normaliseAlarms(migrated.alarms + Alarm(id = 1, hour = 8))
        assertEquals(3, recycled.map { it.uid }.toSet().size)
        assertEquals(uids[0], recycled[0].uid)
    }

    @Test
    fun migrateFromCurrentSchemaIsUntouched() {
        val state = StoreSchema.migrate(
            StoreSchema.CURRENT_SCHEMA,
            listOf(Alarm(id = 4, hour = 5)),
            AppSettings(),
            ProgressData(points = 30)
        )
        assertEquals(30, state.progress.points)
        assertEquals(4, state.alarms.single().id)
    }

    @Test
    fun exportImportRoundTripPreservesState() {
        val original = AppState(
            alarms = listOf(Alarm(id = 9, hour = 6, minute = 45, label = "Gym")),
            settings = AppSettings(fontSizeSp = 14),
            progress = ProgressData(points = 120)
        )
        val json = BackupCodec.exportJson(original, gson, exportedAt = 123L)
        val result = BackupCodec.importJson(json, gson)
        assertTrue(result is BackupCodec.ImportResult.Success)
        val restored = (result as BackupCodec.ImportResult.Success).state
        assertEquals("Gym", restored.alarms.single().label)
        assertEquals(14, restored.settings.fontSizeSp)
        assertEquals(120, restored.progress.points)
    }

    @Test
    fun importRejectsForeignAndCorruptDocuments() {
        val foreign = gson.toJson(mapOf("app" to "OtherApp", "alarms" to emptyList<Alarm>()))
        assertEquals(
            BackupCodec.Reason.NOT_A_BACKUP,
            (BackupCodec.importJson(foreign, gson) as BackupCodec.ImportResult.Failure).reason
        )
        assertEquals(
            BackupCodec.Reason.CORRUPT,
            (BackupCodec.importJson("{not json", gson) as BackupCodec.ImportResult.Failure).reason
        )
        val future = BackupCodec.exportJson(AppState(), gson, 0L)
            .replace("\"schemaVersion\":${StoreSchema.CURRENT_SCHEMA}", "\"schemaVersion\":99")
        assertEquals(
            BackupCodec.Reason.UNSUPPORTED_SCHEMA,
            (BackupCodec.importJson(future, gson) as BackupCodec.ImportResult.Failure).reason
        )
    }

    @Test
    fun importMigratesOlderSchemaExport() {
        val envelope = BackupEnvelope(
            schemaVersion = 0,
            alarms = listOf(Alarm(id = 2, hour = 25, label = "Late")),
            settings = null,
            progress = null
        )
        val result = BackupCodec.importJson(gson.toJson(envelope), gson)
        assertTrue(result is BackupCodec.ImportResult.Success)
        val state = (result as BackupCodec.ImportResult.Success).state
        assertEquals(23, state.alarms.single().hour)
        assertEquals(5, state.settings.defaultSnoozeMinutes)
    }
}
