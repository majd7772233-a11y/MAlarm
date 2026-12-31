package com.magd.malarm

import com.google.gson.Gson
import com.magd.malarm.alarm.AlarmScheduler
import com.magd.malarm.data.Alarm
import com.magd.malarm.data.AppSettings
import com.magd.malarm.data.AppState
import com.magd.malarm.data.BackupCodec
import com.magd.malarm.data.ProfilePolicy
import com.magd.malarm.data.ProgressData
import com.magd.malarm.data.RepeatDays
import com.magd.malarm.data.RoutineProfile
import com.magd.malarm.data.StoreSchema
import com.magd.malarm.data.TimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * Phase 3 core: routine profiles, date exceptions in trigger math, advanced snooze rules,
 * and v3 schema/profile normalisation.
 */
class Phase3Test {

    private fun at(year: Int, monthZeroBased: Int, day: Int, hour: Int, minute: Int = 0): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, monthZeroBased, day, hour, minute, 0)
        }.timeInMillis

    // Thu 2026-12-31 10:00 local.
    private val now = at(2026, 11, 31, 10)

    @Test
    fun skipDatePushesDailyAlarmToNextDay() {
        val tomorrow = TimeUtils.dateKey(at(2027, 0, 1, 0))
        val alarm = Alarm(hour = 7, minute = 0, repeatDays = RepeatDays.EVERY_DAY, skipDates = setOf(tomorrow))
        assertEquals(at(2027, 0, 2, 7), AlarmScheduler.computeNextTrigger(alarm, now))
        // Without the exception the same alarm rings tomorrow.
        assertEquals(at(2027, 0, 1, 7), AlarmScheduler.computeNextTrigger(alarm.copy(skipDates = emptySet()), now))
    }

    @Test
    fun extraDateRingsEarlierThanRegularMask() {
        val mondayBit = RepeatDays.bitForCalendarDay(Calendar.MONDAY)
        val extra = TimeUtils.dateKey(at(2027, 0, 2, 0)) // Saturday
        val alarm = Alarm(hour = 7, minute = 0, repeatDays = mondayBit, extraDates = setOf(extra))
        assertEquals(at(2027, 0, 2, 7), AlarmScheduler.computeNextTrigger(alarm, now))
        // Extra date that is also skipped never wins.
        val conflicted = alarm.copy(skipDates = setOf(extra))
        assertEquals(at(2027, 0, 4, 7), AlarmScheduler.computeNextTrigger(conflicted, now))
    }

    @Test
    fun oneTimeAlarmSkipsItsDateAndMovesOn() {
        val tomorrow = TimeUtils.dateKey(at(2027, 0, 1, 0))
        val alarm = Alarm(hour = 7, minute = 0, repeatDays = RepeatDays.NONE, skipDates = setOf(tomorrow))
        assertEquals(at(2027, 0, 2, 7), AlarmScheduler.computeNextTrigger(alarm, now))
    }

    @Test
    fun escalatingSnoozeGrowsAndCaps() {
        assertEquals(5, AlarmScheduler.effectiveSnoozeMinutes(5, 1, escalate = true))
        assertEquals(10, AlarmScheduler.effectiveSnoozeMinutes(5, 2, escalate = true))
        assertEquals(15, AlarmScheduler.effectiveSnoozeMinutes(5, 3, escalate = true))
        assertEquals(60, AlarmScheduler.effectiveSnoozeMinutes(15, 5, escalate = true))
        assertEquals(5, AlarmScheduler.effectiveSnoozeMinutes(5, 4, escalate = false))
        assertEquals(120, AlarmScheduler.effectiveSnoozeMinutes(200, 1, escalate = false))
    }

    @Test
    fun profileMembershipUsesDefaultForBlankIds() {
        assertTrue(ProfilePolicy.isActive("", RoutineProfile.DEFAULT_ID))
        assertFalse(ProfilePolicy.isActive("", "work"))
        assertTrue(ProfilePolicy.isActive("work", "work"))
        assertFalse(ProfilePolicy.isActive("work", "home"))
        assertEquals(RoutineProfile.DEFAULT_ID, ProfilePolicy.effectiveId(""))
    }

    @Test
    fun profilesNormaliseAndMigrateFromV2() {
        val seeded = StoreSchema.normaliseProfiles(emptyList())
        assertEquals(RoutineProfile.DEFAULT_ID, seeded.single().id)

        val dupes = StoreSchema.normaliseProfiles(
            listOf(
                RoutineProfile(id = "work", name = "عمل"),
                RoutineProfile(id = "work", name = "نسخة"),
                RoutineProfile(id = "", name = "  ")
            )
        )
        assertEquals(RoutineProfile.DEFAULT_ID, dupes.first().id)
        // work + regenerated duplicate + regenerated blank + seeded default.
        assertEquals(4, dupes.map { it.id }.toSet().size)
        assertTrue(dupes.all { it.name.isNotBlank() })

        val migrated = StoreSchema.migrate(
            fromVersion = 2,
            alarms = listOf(Alarm(id = 1, hour = 6)),
            settings = AppSettings(activeProfileId = "ghost"),
            progress = ProgressData(),
            profiles = emptyList()
        )
        assertEquals(RoutineProfile.DEFAULT_ID, migrated.settings.activeProfileId)
        assertEquals(RoutineProfile.DEFAULT_ID, migrated.profiles.single().id)
    }

    @Test
    fun corruptExceptionDatesAreDroppedOnNormalise() {
        val alarm = Alarm(
            hour = 7,
            skipDates = setOf("2027-13-40", "bad", "2027-01-01"),
            extraDates = setOf("2027-01-01", "2027-02-02"),
            maxSnoozes = 99,
            snoozeCount = -4
        )
        val fixed = StoreSchema.normaliseAlarms(listOf(alarm)).single()
        assertEquals(setOf("2027-01-01"), fixed.skipDates)
        // A date present in both lists stays skipped only.
        assertEquals(setOf("2027-02-02"), fixed.extraDates)
        assertEquals(20, fixed.maxSnoozes)
        assertEquals(0, fixed.snoozeCount)
    }

    @Test
    fun backupRoundTripPreservesProfilesAndExceptions() {
        val gson = Gson()
        val state = AppState(
            alarms = listOf(
                Alarm(
                    id = 3, hour = 5, minute = 30, profileId = "travel",
                    skipDates = setOf("2027-01-01"), maxSnoozes = 2, snoozeEscalation = true
                )
            ),
            settings = AppSettings(activeProfileId = "travel"),
            profiles = listOf(
                RoutineProfile(id = RoutineProfile.DEFAULT_ID, name = "عام"),
                RoutineProfile(id = "travel", name = "سفر")
            )
        )
        val json = BackupCodec.exportJson(state, gson, exportedAt = 7L)
        val result = BackupCodec.importJson(json, gson)
        assertTrue(result is BackupCodec.ImportResult.Success)
        val restored = (result as BackupCodec.ImportResult.Success).state
        assertEquals("travel", restored.settings.activeProfileId)
        assertEquals(setOf("travel", RoutineProfile.DEFAULT_ID), restored.profiles.map { it.id }.toSet())
        val alarm = restored.alarms.single()
        assertEquals("travel", alarm.profileId)
        assertEquals(setOf("2027-01-01"), alarm.skipDates)
        assertEquals(2, alarm.maxSnoozes)
        assertTrue(alarm.snoozeEscalation)
    }
}
