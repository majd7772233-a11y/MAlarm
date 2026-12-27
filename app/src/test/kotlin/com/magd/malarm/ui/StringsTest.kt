package com.magd.malarm.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Arabic plural/dual agreement for count-dependent labels, plus the English equivalents. */
class StringsTest {
    private val ar = Strings(arabic = true)
    private val en = Strings(arabic = false)

    @Test
    fun quickAlarmLabelsAgreeWithCount() {
        assertEquals("بعد 10 دقائق", ar.quickInMinutes(10))
        assertEquals("بعد 30 دقيقة", ar.quickInMinutes(30))
        assertEquals("بعد ساعة", ar.quickInHours(1))
        assertEquals("بعد ساعتين", ar.quickInHours(2))
        assertEquals("بعد 3 ساعات", ar.quickInHours(3))

        assertEquals("In 10 minutes", en.quickInMinutes(10))
        assertEquals("In 30 minutes", en.quickInMinutes(30))
        assertEquals("In 1 hour", en.quickInHours(1))
        assertEquals("In 2 hours", en.quickInHours(2))
    }

    @Test
    fun snoozeShortUsesArabicPluralRules() {
        assertEquals("5 دقائق", ar.snoozeMinutesShort(5))
        assertEquals("10 دقائق", ar.snoozeMinutesShort(10))
        assertEquals("15 دقيقة", ar.snoozeMinutesShort(15))
        assertEquals("15 min", en.snoozeMinutesShort(15))
    }

    @Test
    fun alarmCountUsesDualAndPlural() {
        assertEquals("لا منبهات", ar.alarmCount(0))
        assertEquals("منبه واحد", ar.alarmCount(1))
        assertEquals("منبهان", ar.alarmCount(2))
        assertEquals("5 منبهات", ar.alarmCount(5))
        assertEquals("12 منبّهًا", ar.alarmCount(12))

        assertEquals("0 alarms", en.alarmCount(0))
        assertEquals("1 alarm", en.alarmCount(1))
        assertEquals("2 alarms", en.alarmCount(2))
    }

    @Test
    fun dayCountUsesDualAndPlural() {
        assertEquals("يوم واحد", ar.dayCount(1))
        assertEquals("يومان", ar.dayCount(2))
        assertEquals("5 أيام", ar.dayCount(5))
        assertEquals("14 يومًا", ar.dayCount(14))
        assertEquals("1 day", en.dayCount(1))
        assertEquals("2 days", en.dayCount(2))
    }

    @Test
    fun secondsValueUsesPlural() {
        assertEquals("ثانية", ar.secondsValue(1))
        assertEquals("ثانيتين", ar.secondsValue(2))
        assertEquals("7 ثوانٍ", ar.secondsValue(7))
        assertEquals("12 ثانية", ar.secondsValue(12))
        assertEquals("7s", en.secondsValue(7))
    }
}
