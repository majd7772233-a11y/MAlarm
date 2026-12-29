package com.magd.malarm.alarm

import com.magd.malarm.data.Alarm
import com.magd.malarm.data.RepeatDays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AlarmSchedulerTest {

    /** 2026-03-01 is a Sunday. Month is 0-based (Calendar.MARCH = 2). */
    private fun at(day: Int, hour: Int, minute: Int, second: Int = 0): Long =
        Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.MARCH, day, hour, minute, second)
        }.timeInMillis

    private fun alarm(hour: Int, minute: Int, repeat: Int = RepeatDays.NONE, enabled: Boolean = true) =
        Alarm(id = 1, hour = hour, minute = minute, repeatDays = repeat, enabled = enabled)

    @Test
    fun disabledAlarmHasNoTrigger() {
        assertNull(AlarmScheduler.computeNextTrigger(alarm(7, 0, enabled = false), at(1, 6, 0)))
    }

    @Test
    fun oneTimeAlarmFiresTodayWhenAhead() {
        val trigger = AlarmScheduler.computeNextTrigger(alarm(7, 0), at(1, 6, 0))
        assertEquals(at(1, 7, 0), trigger)
    }

    @Test
    fun oneTimeAlarmMovesToTomorrowWhenTimePassed() {
        assertEquals(at(2, 7, 0), AlarmScheduler.computeNextTrigger(alarm(7, 0), at(1, 8, 0)))
    }

    @Test
    fun oneTimeAlarmDoesNotFireAtTheSameInstant() {
        // must be strictly after now, so 07:00:00 at 07:00:00 rolls to tomorrow
        assertEquals(at(2, 7, 0), AlarmScheduler.computeNextTrigger(alarm(7, 0), at(1, 7, 0)))
        // one second before still fires today
        assertEquals(at(1, 7, 0), AlarmScheduler.computeNextTrigger(alarm(7, 0), at(1, 6, 59)))
    }

    @Test
    fun dailyAlarmFiresNextDayAfterTimePassed() {
        val daily = alarm(7, 0, RepeatDays.EVERY_DAY)
        assertEquals(at(1, 7, 0), AlarmScheduler.computeNextTrigger(daily, at(1, 6, 30)))
        assertEquals(at(2, 7, 0), AlarmScheduler.computeNextTrigger(daily, at(1, 7, 30)))
    }

    @Test
    fun weekdayAlarmSkipsWeekend() {
        // Arab work week: Sun-Thu. 2026-03-05 Thu, 03-06 Fri, 03-07 Sat, 03-08 Sun.
        val weekdays = alarm(7, 0, RepeatDays.WEEKDAYS)
        // Friday 08:00 -> Sunday 07:00 (skips Fri+Sat)
        assertEquals(at(8, 7, 0), AlarmScheduler.computeNextTrigger(weekdays, at(6, 8, 0)))
        // Saturday 06:00 -> Sunday 07:00
        assertEquals(at(8, 7, 0), AlarmScheduler.computeNextTrigger(weekdays, at(7, 6, 0)))
        // Thursday 06:00 -> same Thursday 07:00
        assertEquals(at(5, 7, 0), AlarmScheduler.computeNextTrigger(weekdays, at(5, 6, 0)))
        // Friday 06:00 -> Sunday (Friday is weekend in the Arab week)
        assertEquals(at(8, 7, 0), AlarmScheduler.computeNextTrigger(weekdays, at(6, 6, 0)))
    }

    @Test
    fun weekendAlarmSkipsWeekdays() {
        // Arab weekend Fri+Sat. 2026-03-06 Fri, 03-07 Sat, 03-08 Sun, next Fri 03-13.
        val weekend = alarm(8, 30, RepeatDays.WEEKEND)
        // Friday 09:00 -> Saturday 08:30
        assertEquals(at(7, 8, 30), AlarmScheduler.computeNextTrigger(weekend, at(6, 9, 0)))
        // Saturday 09:00 -> next Friday 08:30
        assertEquals(at(13, 8, 30), AlarmScheduler.computeNextTrigger(weekend, at(7, 9, 0)))
        // Sunday 09:00 -> next Friday 08:30
        assertEquals(at(13, 8, 30), AlarmScheduler.computeNextTrigger(weekend, at(8, 9, 0)))
    }

    @Test
    fun customDaysSelectOnlyChosenDays() {
        // Monday (bit 1) and Thursday (bit 4) only
        val mask = (1 shl 1) or (1 shl 4)
        val custom = alarm(6, 15, mask)
        // Monday 08:00 -> Thursday (2026-03-05) 06:15
        assertEquals(at(5, 6, 15), AlarmScheduler.computeNextTrigger(custom, at(2, 8, 0)))
        // Thursday 06:00 -> same Thursday 06:15
        assertEquals(at(5, 6, 15), AlarmScheduler.computeNextTrigger(custom, at(5, 6, 0)))
        // Thursday 06:20 -> next Monday 2026-03-09
        assertEquals(at(9, 6, 15), AlarmScheduler.computeNextTrigger(custom, at(5, 6, 20)))
    }

    @Test
    fun midnightRolloverIsHandled() {
        val late = alarm(23, 55)
        // at 23:56 -> tomorrow 23:55
        assertEquals(at(2, 23, 55), AlarmScheduler.computeNextTrigger(late, at(1, 23, 56)))
        val early = alarm(0, 5, RepeatDays.EVERY_DAY)
        // at 23:59 -> next day 00:05
        val expected = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.MARCH, 2, 0, 5, 0)
        }.timeInMillis
        assertEquals(expected, AlarmScheduler.computeNextTrigger(early, at(1, 23, 59)))
    }

    @Test
    fun everyTriggerIsInTheFutureAndNeverNullForDaily() {
        val daily = alarm(9, 45, RepeatDays.EVERY_DAY)
        for (day in 1..7) {
            for (hour in 0..23 step 3) {
                val now = at(day, hour, 20)
                val trigger = AlarmScheduler.computeNextTrigger(daily, now)
                assertNotNull(trigger)
                assertTrue("trigger must be after now", trigger!! > now)
                assertTrue("trigger must be within 24h01m", trigger - now <= 24L * 60 * 60 * 1000 + 60_000)
            }
        }
    }

    @Test
    fun repeatDaysBitsMatchCalendar() {
        // Sunday -> bit 0, Monday -> bit 1 ... Saturday -> bit 6
        assertEquals(1 shl 0, RepeatDays.bitForCalendarDay(Calendar.SUNDAY))
        assertEquals(1 shl 1, RepeatDays.bitForCalendarDay(Calendar.MONDAY))
        assertEquals(1 shl 6, RepeatDays.bitForCalendarDay(Calendar.SATURDAY))
        // WEEKDAYS = Sun..Thu, WEEKEND = Fri+Sat (Arab week, matches the site templates)
        for (calDay in Calendar.SUNDAY..Calendar.SATURDAY) {
            val bit = RepeatDays.bitForCalendarDay(calDay)
            val weekday = calDay in Calendar.SUNDAY..Calendar.THURSDAY
            assertEquals(weekday, (RepeatDays.WEEKDAYS and bit) != 0)
            val weekend = calDay == Calendar.FRIDAY || calDay == Calendar.SATURDAY
            assertEquals(weekend, (RepeatDays.WEEKEND and bit) != 0)
            assertEquals(true, (RepeatDays.EVERY_DAY and bit) != 0)
        }
        assertEquals(0b0011111, RepeatDays.WEEKDAYS)
        assertEquals(0b1100000, RepeatDays.WEEKEND)
        assertEquals(0b1111111, RepeatDays.EVERY_DAY)
    }
}
