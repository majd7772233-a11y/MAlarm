package com.magd.malarm.alarm

import com.magd.malarm.data.Alarm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ring-session persistence + policy (audit A1): encode/decode round-trip, tolerance for junk
 * values a killed process might leave behind, stable-uid identity checks, FIFO priority after
 * process death, and the duplicate/simultaneous alarm decision.
 */
class RingSessionTest {

    private fun alarm(id: Int, uid: String, enabled: Boolean = true): Alarm =
        Alarm(id = id, uid = uid, enabled = enabled)

    // ---------- Codec ----------

    @Test
    fun encodeDecodeRoundTrip() {
        val session = RingSession(
            alarmId = 7, isSnooze = false, firedAt = 1_700_000_000_000L, alarmUid = "uid-7"
        )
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
        assertNull(RingSessionCodec.decode("7|false|123|uid|extra"))
    }

    @Test
    fun decodeParsesSnoozeFlagAndLegacyUidStrictly() {
        val snooze = RingSessionCodec.decode("12|true|555|uid-12")
        assertEquals(RingSession(alarmId = 12, isSnooze = true, firedAt = 555, alarmUid = "uid-12"), snooze)
        // Anything other than the literal "true" decodes as a regular session.
        assertFalse(RingSessionCodec.decode("12|TRUE|555|uid-12")!!.isSnooze)
        assertFalse(RingSessionCodec.decode("12|1|555|uid-12")!!.isSnooze)
        // 3-field rows written by earlier builds decode with a blank uid and cannot be promoted.
        val legacy = RingSessionCodec.decode("12|true|555")
        assertEquals("", legacy!!.alarmUid)
        assertFalse(RingSessionPolicy.canRing(legacy, alarm(12, "uid-12")))
    }

    // ---------- Stable identity ----------

    @Test
    fun staleQueuedSessionNeverRingsNewAlarmThatRecycledItsNumericId() {
        val queued = RingSession(alarmId = 8, isSnooze = false, firedAt = 1500L, alarmUid = "uid-B")
        val deletedB = alarm(id = 8, uid = "uid-B", enabled = true)
        val newC = alarm(id = 8, uid = "uid-C", enabled = true)

        assertTrue(RingSessionPolicy.canRing(queued, deletedB))
        // B was deleted and C reused id 8: the old queued session must be refused at promotion.
        assertFalse(RingSessionPolicy.canRing(queued, newC))
        assertFalse(RingSessionPolicy.canRing(queued, null))
        // A session with an unverifiable (blank) uid is refused even if the id matches.
        assertFalse(RingSessionPolicy.canRing(queued.copy(alarmUid = ""), deletedB))
    }

    @Test
    fun disabledQueuedAlarmIsNeverPromoted() {
        val queued = RingSession(alarmId = 8, isSnooze = false, firedAt = 1500L, alarmUid = "uid-B")
        assertFalse(RingSessionPolicy.canRing(queued, alarm(8, "uid-B", enabled = false)))
    }

    // ---------- Policy ----------

    @Test
    fun sameSessionDeliveryIsRecognisedAsDuplicate() {
        val current = RingSession(7, false, 1000L, "uid-7")
        // Same alarm delivered twice (two pending intents racing): duplicate, do not restart.
        assertTrue(RingSessionPolicy.isSameSession(current, current.copy(firedAt = 2000L)))
        // Snooze of the same alarm is a different session: must restart ringing.
        assertFalse(RingSessionPolicy.isSameSession(current, current.copy(isSnooze = true)))
        // A recycled id with a different uid is NOT the same session.
        assertFalse(RingSessionPolicy.isSameSession(current, current.copy(alarmUid = "uid-7b")))
    }

    @Test
    fun simultaneousDifferentAlarmIsQueuedInsteadOfReplacingFirst() {
        val current = RingSession(7, false, 1000L, "uid-7")
        val other = RingSession(8, false, 1500L, "uid-8")
        assertFalse(RingSessionPolicy.isSameSession(current, other))
        assertEquals(
            RingSessionDisposition.ENQUEUE,
            RingSessionPolicy.disposition(current, emptyList(), other)
        )
        val queued = RingSessionQueue.enqueue(current, emptyList(), other)
        assertEquals(listOf(other), queued)
        assertEquals(queued, RingSessionQueue.enqueue(current, queued, other.copy(firedAt = 9999L)))
        assertEquals(
            RingSessionDisposition.DUPLICATE,
            RingSessionPolicy.disposition(current, queued, other)
        )
        val third = RingSession(9, false, 2000L, "uid-9")
        val two = RingSessionQueue.enqueue(current, queued, third)
        val (head, rest) = RingSessionQueue.next(two)
        assertEquals(other, head)
        assertEquals(listOf(third), rest)
    }

    @Test
    fun nullCurrentSessionStartsImmediatelyWhenQueueIsEmpty() {
        val incoming = RingSession(1, false, 1L, "uid-1")
        assertFalse(RingSessionPolicy.isSameSession(null, incoming))
        assertEquals(
            RingSessionDisposition.START,
            RingSessionPolicy.disposition(null, emptyList(), incoming)
        )
    }

    @Test
    fun persistedOldestSessionAlwaysOutranksNewRequestAfterServiceRestore() {
        val older = RingSession(8, false, 1500L, "uid-8")
        val newer = RingSession(9, false, 2000L, "uid-9")
        // Service memory lost, queue survived: a new request must not jump the FIFO line.
        assertEquals(
            RingSessionDisposition.PROMOTE,
            RingSessionPolicy.disposition(null, listOf(older), newer)
        )
        // Even a duplicate delivery of a queued session while current == null promotes the head.
        assertEquals(
            RingSessionDisposition.PROMOTE,
            RingSessionPolicy.disposition(null, listOf(older, newer), newer.copy(firedAt = 9999L))
        )
        val (head, rest) = RingSessionQueue.next(listOf(older, newer))
        assertEquals(older, head)
        assertEquals(listOf(newer), rest)
    }

    @Test
    fun restoredSessionAfterProcessDeathIsSameSession() {
        val persisted = RingSession(7, false, 1000L, "uid-7")
        val decoded = RingSessionCodec.decode(RingSessionCodec.encode(persisted))
        assertTrue(RingSessionPolicy.isSameSession(persisted, decoded!!))
    }

    @Test
    fun promoteKeepsNewRequestAndItRingsAfterOlderSessions() {
        // Service memory lost with one persisted queued session; a NEW alarm arrives now.
        val older = RingSession(8, false, 1500L, "uid-8")
        val fresh = RingSession(9, false, 3000L, "uid-9")

        // Review (a): the PROMOTE flow must append the fresh request to the queue FIRST...
        assertEquals(
            RingSessionDisposition.PROMOTE,
            RingSessionPolicy.disposition(null, listOf(older), fresh)
        )
        val withFresh = RingSessionQueue.enqueue(null, listOf(older), fresh)
        assertEquals(listOf(older, fresh), withFresh)

        // ...then drain FIFO: the older session rings first...
        val (first, rest1) = RingSessionQueue.next(withFresh)
        assertEquals(older, first)
        // ...and after it is solved/snoozed the fresh request is still there and rings next.
        val (second, rest2) = RingSessionQueue.next(rest1)
        assertEquals(fresh, second)
        assertEquals(emptyList<RingSession>(), rest2)

        // The service gates on canRing BEFORE appending during PROMOTE: a disabled fresh
        // request never enters the queue (it could never ring later), while a valid one does.
        assertFalse(RingSessionPolicy.canRing(fresh, alarm(9, "uid-9", enabled = false)))
        assertTrue(RingSessionPolicy.canRing(fresh, alarm(9, "uid-9")))
    }

    // ---------- Queue persistence ----------

    @Test
    fun queueCodecRoundTripAndToleratesJunk() {
        val queue = listOf(
            RingSession(8, false, 1500L, "uid-8"),
            RingSession(9, true, 2500L, "uid-9")
        )
        assertEquals(queue, RingSessionCodec.decodeQueue(RingSessionCodec.encodeQueue(queue)))
        assertEquals(emptyList<RingSession>(), RingSessionCodec.decodeQueue(null))
        assertEquals(emptyList<RingSession>(), RingSessionCodec.decodeQueue(""))
        // Malformed entries are skipped instead of dropping the whole queue.
        assertEquals(
            listOf(RingSession(8, false, 1500L, "uid-8")),
            RingSessionCodec.decodeQueue("garbage;8|false|1500|uid-8;0|false|1")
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
        // Review 1.0.3 finding 5: a refused snooze start consumed both occurrences, so a
        // one-time alarm must be disabled instead of staying enabled with nothing scheduled.
        assertTrue(snooze.disableOneTime)
    }
}
