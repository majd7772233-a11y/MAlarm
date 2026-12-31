package com.magd.malarm.data

import java.util.Calendar
import java.util.Locale

enum class ChallengeType {
    HOLD, MATH, TEXT_INPUT, SORT_NUMBERS, ODD_ONE_OUT, DRAW_PATTERN,
    WALKING, SHAKE_COUNT, RIDDLE, STROOP, MEMORY, REVERSE,
    TAP_COUNT, GUESS_NUMBER,
    /** Regular alarm with no challenge: the ringing screen only asks to stop/snooze. */
    NO_CHALLENGE
}

enum class ChallengeDifficulty { EASY, NORMAL, HARD }

enum class AlarmCategory { GENERAL, WORK, STUDY, SPORT, PRAYER, HEALTH, SLEEP }

enum class AppLanguage { AR, EN }

enum class ThemeMode { DARK, LIGHT, SYSTEM }

/** Seven day bits: bit 0 = Sunday, 1 = Monday ... 6 = Saturday. */
object RepeatDays {
    const val NONE = 0
    const val EVERY_DAY = 0b1111111
    const val WEEKDAYS = 0b0011111 // Sun-Thu (Arab work week)
    const val WEEKEND = 0b1100000 // Fri + Sat

    fun bitForCalendarDay(calendarDay: Int): Int = 1 shl (calendarDay - 1)
    fun isSet(mask: Int, displayIndex: Int): Boolean = (mask and (1 shl displayIndex)) != 0
    fun toggle(mask: Int, displayIndex: Int): Int = mask xor (1 shl displayIndex)
}

data class Alarm(
    val id: Int = 0,
    val hour: Int = 7,
    val minute: Int = 0,
    val label: String = "",
    val repeatDays: Int = RepeatDays.NONE,
    // Nullable on purpose: Gson leaves a field null when stored JSON names an enum constant that
    // no longer exists (older build, hand-edited prefs). Read it through [challengeType] etc. so a
    // stale value degrades to the default instead of crashing the ringing screen.
    val challenge: ChallengeType? = ChallengeType.MATH,
    val difficulty: ChallengeDifficulty? = ChallengeDifficulty.NORMAL,
    val ringtoneUri: String? = null,
    val ringtoneName: String = "",
    val snoozeEnabled: Boolean = true,
    val snoozeMinutes: Int = 5,
    val vibrationEnabled: Boolean = true,
    val smartVibration: Boolean = false,
    val gradualWake: Boolean = false,
    val enabled: Boolean = true,
    val skipNext: Boolean = false,
    val category: AlarmCategory? = AlarmCategory.GENERAL,
    val createdAt: Long = System.currentTimeMillis(),
    /** Stable identity that is never reused when a numeric id is recycled. */
    val uid: String = "",
    /** Routine profile this alarm belongs to; blank means the default profile (Phase 3). */
    val profileId: String = "",
    /** yyyy-MM-dd dates on which this alarm must not ring (Phase 3 date exceptions). */
    val skipDates: Set<String> = emptySet(),
    /** yyyy-MM-dd extra dates on which this alarm rings even if its repeat mask excludes them. */
    val extraDates: Set<String> = emptySet(),
    /** Maximum snoozes per occurrence; 0 means unlimited (Phase 3 advanced snooze). */
    val maxSnoozes: Int = 0,
    /** When true each snooze lasts base × snooze number, capped at 60 minutes. */
    val snoozeEscalation: Boolean = false,
    /** Snoozes already taken for the current occurrence; reset when the alarm next fires/solves. */
    val snoozeCount: Int = 0
) {
    val isRepeating: Boolean get() = repeatDays != 0

    /** Challenge to show, falling back to a safe default when the stored value is unreadable. */
    val challengeType: ChallengeType get() = challenge ?: ChallengeType.MATH
    val difficultyLevel: ChallengeDifficulty get() = difficulty ?: ChallengeDifficulty.NORMAL
    val categoryType: AlarmCategory get() = category ?: AlarmCategory.GENERAL
}

data class AppSettings(
    val language: AppLanguage = AppLanguage.AR,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val defaultChallenge: ChallengeType? = ChallengeType.MATH,
    val defaultDifficulty: ChallengeDifficulty? = ChallengeDifficulty.NORMAL,
    val defaultSnoozeMinutes: Int = 5,
    val fontSizeSp: Int = 12,
    /** Phase 2 (finding 11): follow the Android system font scale unless the user opts into the app slider. */
    val followSystemFontScale: Boolean = true,
    /** Active routine profile id; only its alarms are scheduled (Phase 3). */
    val activeProfileId: String = RoutineProfile.DEFAULT_ID,
    val use24Hour: Boolean = false
) {
    /** Defaults that survive a stored value the current build no longer recognises. */
    val defaultChallengeType: ChallengeType get() = defaultChallenge ?: ChallengeType.MATH
    val defaultDifficultyLevel: ChallengeDifficulty get() = defaultDifficulty ?: ChallengeDifficulty.NORMAL
}

data class DailyStat(
    val date: String,
    val fired: Int = 0,
    val successes: Int = 0,
    val snoozes: Int = 0,
    val steps: Int = 0,
    val totalSolveMs: Long = 0L,
    val fastSolves: Int = 0,
    val noSnoozeSuccesses: Int = 0,
    val earlyBird: Int = 0,
    val snoozedOnDay: Boolean = false
)

data class ProgressData(
    val stats: Map<String, DailyStat> = emptyMap(),
    val unlocked: Map<String, Long> = emptyMap(),
    val points: Int = 0,
    val completedChallengeTypes: Set<String> = emptySet(),
    val lateNightSets: Int = 0,
    val bestStreak: Int = 0,
    val bestNoSnoozeStreak: Int = 0,
    val fastestSolveMs: Long = 0L
)

/** A named routine profile (Phase 3): switching profiles re-arms only its alarms. */
data class RoutineProfile(
    val id: String = DEFAULT_ID,
    val name: String = "عام",
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val DEFAULT_ID = "default"
    }
}

/** Pure routine-profile membership rule shared by scheduler, widget and home screen. */
object ProfilePolicy {
    fun effectiveId(alarmProfileId: String): String =
        alarmProfileId.ifBlank { RoutineProfile.DEFAULT_ID }

    fun isActive(alarmProfileId: String, activeProfileId: String): Boolean =
        effectiveId(alarmProfileId) == activeProfileId.ifBlank { RoutineProfile.DEFAULT_ID }
}

data class AppState(
    val alarms: List<Alarm> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val progress: ProgressData = ProgressData(),
    val profiles: List<RoutineProfile> = listOf(RoutineProfile())
)

data class SuccessResult(
    val pointsEarned: Int,
    val unlockedIds: List<String>,
    val totalPoints: Int
)

/** Pure effective font-scale rule (review phase 2, finding 11). */
object FontScalePolicy {
    /**
     * Following the system uses Android's font scale as-is; the custom mode uses the app slider
     * relative to the 12sp baseline. Both are clamped to a sane range so layouts stay usable.
     */
    fun effectiveScale(followSystem: Boolean, systemFontScale: Float, appFontSizeSp: Int): Float =
        if (followSystem) {
            systemFontScale.coerceIn(0.85f, 1.6f)
        } else {
            (appFontSizeSp.coerceIn(10, 24) / 12f).coerceIn(0.85f, 2f)
        }
}

object TimeUtils {
    // ThreadLocal.withInitial is API 26+, so override initialValue() to support Android 6+.
    private val dateFormat: ThreadLocal<java.text.SimpleDateFormat> =
        object : ThreadLocal<java.text.SimpleDateFormat>() {
            override fun initialValue(): java.text.SimpleDateFormat =
                java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
        }

    fun dateKey(millis: Long): String = dateFormat.get().format(java.util.Date(millis))
    fun nowHour(millis: Long = System.currentTimeMillis()): Int =
        Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.HOUR_OF_DAY)

    fun shiftDateKey(key: String, days: Int): String {
        val parts = key.split("-")
        val cal = Calendar.getInstance().apply {
            clear()
            set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt())
            add(Calendar.DAY_OF_YEAR, days)
        }
        return dateKey(cal.timeInMillis)
    }

    fun formatCountdown(remainingMs: Long, arabic: Boolean): String {
        if (remainingMs <= 0L) return if (arabic) "< دقيقة" else "<1 min"
        val totalMinutes = (remainingMs + 59_999L) / 60_000L
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours > 0 && minutes > 0 -> if (arabic) "$hours س $minutes د" else "${hours}h ${minutes}m"
            hours > 0 -> if (arabic) "$hours س" else "${hours}h"
            else -> if (arabic) "$minutes د" else "${minutes}m"
        }
    }

    fun formatClock(alarm: Alarm, use24Hour: Boolean, arabic: Boolean): String {
        val h = if (use24Hour) String.format(Locale.US, "%02d", alarm.hour)
        else {
            val h12 = when {
                alarm.hour % 12 == 0 -> 12
                else -> alarm.hour % 12
            }
            String.format(Locale.US, "%02d", h12)
        }
        val m = String.format(Locale.US, "%02d", alarm.minute)
        if (use24Hour) return "$h:$m"
        val suffix = if (alarm.hour < 12) (if (arabic) "ص" else "AM") else (if (arabic) "م" else "PM")
        return "$h:$m $suffix"
    }

    fun repeatSummary(mask: Int, dayNames: (Int) -> String, daily: String, weekdays: String, weekend: String, once: String, separator: String = "، "): String = when (mask) {
        0 -> once
        RepeatDays.EVERY_DAY -> daily
        RepeatDays.WEEKDAYS -> weekdays
        RepeatDays.WEEKEND -> weekend
        else -> (0..6).filter { RepeatDays.isSet(mask, it) }.joinToString(separator) { dayNames(it) }
    }
}
