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
    fun simultaneousDifferentAlarmIsQueuedInsteadOfReplacingFirst() {
        val current = RingSession(alarmId = 7, isSnooze = false, firedAt = 1000L)
        val other = RingSession(alarmId = 8, isSnooze = false, firedAt = 1500L)
        assertFalse(RingSessionPolicy.isSameSession(current, other))
        // The first ringing session is kept; the second is enqueued behind it (FIFO).
        assertEquals(
            RingSessionDisposition.ENQUEUE,
            RingSessionPolicy.disposition(current, emptyList(), other)
        )
        val queued = RingSessionQueue.enqueue(current, emptyList(), other)
        assertEquals(listOf(other), queued)
        // Duplicate delivery of the same session or of a queued one is ignored.
        assertEquals(queued, RingSessionQueue.enqueue(current, queued, other.copy(firedAt = 9999L)))
        assertEquals(
            RingSessionDisposition.DUPLICATE,
            RingSessionPolicy.disposition(current, queued, other)
        )
        // Promotion returns the head and leaves the rest in order.
        val third = RingSession(alarmId = 9, isSnooze = false, firedAt = 2000L)
        val two = RingSessionQueue.enqueue(current, queued, third)
        val (head, rest) = RingSessionQueue.next(two)
        assertEquals(other, head)
        assertEquals(listOf(third), rest)
    }

    @Test
    fun nullCurrentSessionStartsImmediately() {
        val incoming = RingSession(1, false, 1L)
        assertFalse(RingSessionPolicy.isSameSession(null, incoming))
        assertEquals(
            RingSessionDisposition.START,
            RingSessionPolicy.disposition(null, emptyList(), incoming)
        )
    }

    @Test
    fun restoredSessionAfterProcessDeathIsSameSession() {
        // Process killed while ringing → START_STICKY restart decodes the persisted session and
        // must treat it as the same ongoing session, not a fresh one.
        val persisted = RingSession(7, false, 1000L)
        val decoded = RingSessionCodec.decode(RingSessionCodec.encode(persisted))
        assertTrue(RingSessionPolicy.isSameSession(persisted, decoded!!))
    }

    // ---------- Queue persistence ----------

    @Test
    fun queueCodecRoundTripAndToleratesJunk() {
        val queue = listOf(
            RingSession(8, false, 1500L),
            RingSession(9, true, 2500L)
        )
        assertEquals(queue, RingSessionCodec.decodeQueue(RingSessionCodec.encodeQueue(queue)))
        assertEquals(emptyList<RingSession>(), RingSessionCodec.decodeQueue(null))
        assertEquals(emptyList<RingSession>(), RingSessionCodec.decodeQueue(""))
        // Malformed entries are skipped instead of dropping the whole queue.
        assertEquals(
            listOf(RingSession(8, false, 1500L)),
            RingSessionCodec.decodeQueue("garbage;8|false|1500;0|false|1")
        )
    }

    // ---------- Failure plan (system refused startForegroundService) ----------

    @Test
    fun ringStartFailureAlwaysNotifiesAndAppliesPlan() {
        val repeating = RingStartFailurePolicy.plan(isRepeating = true, isSnooze = false)
        assertTrue(repeating.notifyUser)
        assertTrue(repeating.rescheduleRepeat)
        assertFalse(repeating.disableOneTime)

        val oneTime = RingStartFailurePolicy.plan(isRepeating = false, isSnooze = false)
        assertTrue(oneTime.notifyUser)
        assertFalse(oneTime.rescheduleRepeat)
        assertTrue(oneTime.disableOneTime)

        val snooze = RingStartFailurePolicy.plan(isRepeating = false, isSnooze = true)
        assertTrue(snooze.notifyUser)
        assertFalse(snooze.rescheduleRepeat)
        assertFalse(snooze.disableOneTime)
    }
}
