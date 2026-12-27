package com.magd.malarm.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ring-session persistence + policy (audit A1): encode/decode round-trip, tolerance for junk
 * values a killed process might leave behind, and the duplicate/simultaneous alarm decision.
 */
class RingSessionTest {

    // ---------- Codec ----------

    @Test
    fun encodeDecodeRoundTrip() {
        val session = RingSession(alarmId = 7, isSnooze = false, firedAt = 1_700_000_000_000L)
        assertEquals(session, RingSessionCodec.decode(RingSessionCodec.encode(session)))
    }

    @Test
    fun decodeToleratesJunk() {
        assertNull(RingSessionCodec.decode(null))
        assertNull(RingSessionCodec.decode(""))
        assertNull(RingSessionCodec.decode("   "))
        assertNull(RingSessionCodec.decode("garbage"))
        assertNull(RingSessionCodec.decode("a|false|123"))
        assertNull(RingSessionCodec.decode("0|false|123"))
        assertNull(RingSessionCodec.decode("-3|false|123"))
        assertNull(RingSessionCodec.decode("7|false|notanumber"))
        assertNull(RingSessionCodec.decode("7|false|0"))
        assertNull(RingSessionCodec.decode("7|false"))
        assertNull(RingSessionCodec.decode("7|false|123|extra"))
    }

    @Test
    fun decodeParsesSnoozeFlagStrictly() {
        val snooze = RingSessionCodec.decode("12|true|555")
        assertEquals(RingSession(alarmId = 12, isSnooze = true, firedAt = 555), snooze)
        // Anything other than the literal "true" decodes as a regular session.
        assertFalse(RingSessionCodec.decode("12|TRUE|555")!!.isSnooze)
        assertFalse(RingSessionCodec.decode("12|1|555")!!.isSnooze)
    }

    // ---------- Policy ----------

    @Test
    fun sameSessionDeliveryIsRecognisedAsDuplicate() {
        val current = RingSession(alarmId = 7, isSnooze = false, firedAt = 1000L)
        // Same alarm delivered twice (two pending intents racing): duplicate, do not restart.
        assertTrue(RingSessionPolicy.isSameSession(current, current.copy(firedAt = 2000L)))
        // Snooze of the same alarm is a different session: must restart ringing.
        assertFalse(RingSessionPolicy.isSameSession(current, current.copy(isSnooze = true)))
    }

    @Test
    fun simultaneousDifferentAlarmReplacesCurrentSession() {
        val current = RingSession(alarmId = 7, isSnooze = false, firedAt = 1000L)
        // A second alarm firing while the first rings is NOT a duplicate: it wins and the
        // service restarts with the new alarm's notification and sound.
        val other = RingSession(alarmId = 8, isSnooze = false, firedAt = 1500L)
        assertFalse(RingSessionPolicy.isSameSession(current, other))
        assertTrue(RingSessionPolicy.isSameSession(other, current.copy(alarmId = 8)))
    }

    @Test
    fun nullCurrentSessionMeansNoDuplicate() {
        assertFalse(RingSessionPolicy.isSameSession(null, RingSession(1, false, 1L)))
    }

    @Test
    fun restoredSessionAfterProcessDeathIsSameSession() {
        // Process killed while ringing → START_STICKY restart decodes the persisted session and
        // must treat it as the same ongoing session, not a fresh one.
        val persisted = RingSession(7, false, 1000L)
        val decoded = RingSessionCodec.decode(RingSessionCodec.encode(persisted))
        assertTrue(RingSessionPolicy.isSameSession(persisted, decoded!!))
    }
}
