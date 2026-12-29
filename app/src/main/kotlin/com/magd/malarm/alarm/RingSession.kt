package com.magd.malarm.alarm

/**
 * Pure value describing the ringing session currently held by [AlarmRingService]. It is persisted
 * so that a killed process restarted via START_STICKY can restore the ringing session instead of
 * silently leaving the alarm mute (audit A1).
 */
data class RingSession(val alarmId: Int, val isSnooze: Boolean, val firedAt: Long)

/** Encodes/decodes a [RingSession] (and queues of them) for SharedPreferences. Pure and tested. */
object RingSessionCodec {
    private const val QUEUE_SEPARATOR = ";"

    fun encode(session: RingSession): String =
        "${session.alarmId}|${session.isSnooze}|${session.firedAt}"

    fun decode(raw: String?): RingSession? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split('|')
        if (parts.size != 3) return null
        val alarmId = parts[0].toIntOrNull() ?: return null
        if (alarmId <= 0) return null
        val firedAt = parts[2].toLongOrNull() ?: return null
        if (firedAt <= 0L) return null
        return RingSession(alarmId = alarmId, isSnooze = parts[1] == "true", firedAt = firedAt)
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
    /** No session is ringing: start this one immediately. */
    START,
    /** Duplicate delivery of the ringing session or of an already queued one: ignore. */
    DUPLICATE,
    /** Another alarm is ringing: keep it ringing and queue this one behind it. */
    ENQUEUE
}

/**
 * Decides what happens when a ring request arrives. Duplicate deliveries of the same alarm/snooze
 * mode are ignored; a *different* alarm arriving while another rings is queued instead of
 * replacing (and silencing) the first session.
 */
object RingSessionPolicy {
    fun isSameSession(current: RingSession?, incoming: RingSession): Boolean =
        current != null && current.alarmId == incoming.alarmId && current.isSnooze == incoming.isSnooze

    fun disposition(
        current: RingSession?,
        pending: List<RingSession>,
        incoming: RingSession
    ): RingSessionDisposition = when {
        isSameSession(current, incoming) -> RingSessionDisposition.DUPLICATE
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
            disableOneTime = !isRepeating && !isSnooze
        )
}
