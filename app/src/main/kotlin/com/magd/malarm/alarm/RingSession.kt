package com.magd.malarm.alarm

/**
 * Pure value describing the ringing session currently held by [AlarmRingService]. It is persisted
 * so that a killed process restarted via START_STICKY can restore the ringing session instead of
 * silently leaving the alarm mute (audit A1).
 */
data class RingSession(val alarmId: Int, val isSnooze: Boolean, val firedAt: Long)

/** Encodes/decodes a [RingSession] for SharedPreferences storage. Pure and unit-tested. */
object RingSessionCodec {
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
}

/**
 * Decides whether an incoming ringing request is a duplicate delivery of the session already
 * ringing (two receivers racing for the same alarm) or a genuinely new session — e.g. a second
 * simultaneous alarm that must replace the current one.
 */
object RingSessionPolicy {
    fun isSameSession(current: RingSession?, incoming: RingSession): Boolean =
        current != null && current.alarmId == incoming.alarmId && current.isSnooze == incoming.isSnooze
}
