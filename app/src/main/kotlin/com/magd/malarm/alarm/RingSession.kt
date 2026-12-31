package com.magd.malarm.alarm

import com.magd.malarm.data.Alarm

/**
 * Pure value describing the ringing session currently held by [AlarmRingService]. It is persisted
 * so that a killed process restarted via START_STICKY can restore the ringing session instead of
 * silently leaving the alarm mute (audit A1).
 *
 * [alarmUid] binds the session to the alarm's stable, never-reused identity. A numeric [alarmId]
 * can be recycled after deletion (saveAlarm picks max(id) + 1), so checking the id alone could
 * make a stale queued session ring an unrelated newer alarm. Sessions written by older builds
 * have a blank [alarmUid] and are refused at promotion because their identity cannot be verified.
 */
data class RingSession(
    val alarmId: Int,
    val isSnooze: Boolean,
    val firedAt: Long,
    val alarmUid: String = ""
) {
    /** True only when this session is bound to [alarm]'s stable identity. */
    fun matches(alarm: Alarm): Boolean =
        alarmUid.isNotBlank() && alarm.uid.isNotBlank() &&
            alarmUid == alarm.uid && alarmId == alarm.id

    /** Identity comparison for duplicate detection; legacy uid-less sessions fall back to id. */
    fun sameAlarm(other: RingSession): Boolean =
        if (alarmUid.isNotBlank() && other.alarmUid.isNotBlank()) alarmUid == other.alarmUid
        else alarmId == other.alarmId
}

/** Encodes/decodes a [RingSession] (and queues of them) for SharedPreferences. Pure and tested. */
object RingSessionCodec {
    private const val QUEUE_SEPARATOR = ";"
    private const val FIELD_SEPARATOR = "|"

    fun encode(session: RingSession): String =
        listOf(
            session.alarmId.toString(),
            session.isSnooze.toString(),
            session.firedAt.toString(),
            session.alarmUid.replace(FIELD_SEPARATOR, "")
        ).joinToString(FIELD_SEPARATOR)

    fun decode(raw: String?): RingSession? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split(FIELD_SEPARATOR)
        // 3-field rows are legacy sessions written before stable uids existed; their blank uid
        // makes them fail the strict promotion check rather than risk ringing a recycled id.
        if (parts.size !in 3..4) return null
        val alarmId = parts[0].toIntOrNull() ?: return null
        if (alarmId <= 0) return null
        val firedAt = parts[2].toLongOrNull() ?: return null
        if (firedAt <= 0L) return null
        return RingSession(
            alarmId = alarmId,
            isSnooze = parts[1] == "true",
            firedAt = firedAt,
            alarmUid = parts.getOrNull(3).orEmpty()
        )
    }

    fun encodeQueue(sessions: List<RingSession>): String =
        sessions.joinToString(QUEUE_SEPARATOR) { encode(it) }

    fun decodeQueue(raw: String?): List<RingSession> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(QUEUE_SEPARATOR).mapNotNull { decode(it) }
    }
}

/** Outcome of an incoming ring request relative to the current session and queue. */
enum class RingSessionDisposition {
    /** No session is ringing and no older queued session exists: start this one immediately. */
    START,
    /** Duplicate delivery of the ringing session or of an already queued one: ignore. */
    DUPLICATE,
    /** Another alarm is ringing: keep it ringing and queue this one behind it. */
    ENQUEUE,
    /**
     * No in-memory active session but older sessions are still persisted in [pending]: promote
     * the oldest queued session instead of starting the incoming request ahead of it. This also
     * covers a duplicate delivery of a queued session while the service memory was lost.
     */
    PROMOTE
}

/**
 * Decides what happens when a ring request arrives. Duplicate deliveries of the same alarm/snooze
 * mode are ignored; a *different* alarm arriving while another rings is queued instead of
 * replacing (and silencing) the first session. A persisted queue always outranks a fresh request
 * when there is no active session (FIFO across process death).
 */
object RingSessionPolicy {
    fun isSameSession(current: RingSession?, incoming: RingSession): Boolean =
        current != null && current.sameAlarm(incoming) && current.isSnooze == incoming.isSnooze

    /** Identity + enabled gate used before starting or promoting a queued session. */
    fun canRing(session: RingSession, alarm: Alarm?): Boolean =
        alarm != null && alarm.enabled && session.matches(alarm)

    fun disposition(
        current: RingSession?,
        pending: List<RingSession>,
        incoming: RingSession
    ): RingSessionDisposition = when {
        isSameSession(current, incoming) -> RingSessionDisposition.DUPLICATE
        current == null && pending.isNotEmpty() -> RingSessionDisposition.PROMOTE
        pending.any { isSameSession(it, incoming) } -> RingSessionDisposition.DUPLICATE
        current == null -> RingSessionDisposition.START
        else -> RingSessionDisposition.ENQUEUE
    }
}

/** FIFO queue operations for simultaneous alarms. Pure and unit-tested. */
object RingSessionQueue {
    /** Appends [incoming] behind [pending], ignoring duplicates; current session never requeued. */
    fun enqueue(current: RingSession?, pending: List<RingSession>, incoming: RingSession): List<RingSession> {
        if (RingSessionPolicy.isSameSession(current, incoming)) return pending
        if (pending.any { RingSessionPolicy.isSameSession(it, incoming) }) return pending
        return pending + incoming
    }

    /** Returns the head session (if any) and the remaining queue. */
    fun next(pending: List<RingSession>): Pair<RingSession?, List<RingSession>> =
        pending.firstOrNull() to (if (pending.isEmpty()) emptyList() else pending.drop(1))
}

/**
 * Pure decision used by [AlarmReceiver] when [AlarmRingService.start] returns false (system
 * refused the service start before it could post its own failure notice). A notice is always
 * shown; repeating alarms are rescheduled and one-time non-snooze alarms are disabled so no
 * enabled alarm is left with no pending intent.
 */
data class RingStartFailurePlan(
    val notifyUser: Boolean,
    val rescheduleRepeat: Boolean,
    val disableOneTime: Boolean
)

object RingStartFailurePolicy {
    fun plan(isRepeating: Boolean, isSnooze: Boolean): RingStartFailurePlan =
        RingStartFailurePlan(
            notifyUser = true,
            rescheduleRepeat = isRepeating,
            // Review 1.0.3 finding 5: a refused snooze start on a one-time alarm consumed BOTH
            // the original occurrence and the snooze intent, so the alarm must be disabled —
            // never leave it enabled with no future trigger behind it.
            disableOneTime = !isRepeating
        )
}
