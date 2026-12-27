package com.magd.malarm.data

/** One recorded ringing outcome, shown in the alarm history (Phase 3). */
enum class AlarmEventType { FIRED, SOLVED, SNOOZED }

data class AlarmEvent(
    val type: AlarmEventType = AlarmEventType.FIRED,
    val alarmId: Int = 0,
    val label: String = "",
    val at: Long = 0L,
    val solveMs: Long = 0L
)

/** Pure history list maintenance: newest first, capped so storage stays bounded. */
object AlarmHistory {
    const val MAX_EVENTS = 200

    fun prepend(events: List<AlarmEvent>, event: AlarmEvent): List<AlarmEvent> =
        (listOf(event) + events).sortedByDescending { it.at }.take(MAX_EVENTS)
}

/** A one-tap starter alarm (Phase 3 schedule templates). */
data class AlarmTemplate(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val hour: Int,
    val minute: Int,
    val repeatDays: Int,
    val challenge: ChallengeType? = null,
    val descriptionAr: String = "",
    val descriptionEn: String = ""
) {
    fun name(arabic: Boolean): String = if (arabic) nameAr else nameEn
    fun description(arabic: Boolean): String = if (arabic) descriptionAr else descriptionEn

    fun toAlarm(settings: AppSettings): Alarm = Alarm(
        hour = hour.coerceIn(0, 23),
        minute = minute.coerceIn(0, 59),
        repeatDays = repeatDays and 0x7F,
        challenge = challenge ?: settings.defaultChallengeType,
        difficulty = settings.defaultDifficultyLevel,
        snoozeMinutes = settings.defaultSnoozeMinutes,
        enabled = true,
        label = name(arabic = settings.language == AppLanguage.AR)
    )
}

object AlarmTemplates {
    val all: List<AlarmTemplate> = listOf(
        AlarmTemplate(
            id = "work_weekdays",
            nameAr = "دوام أيام العمل",
            nameEn = "Workdays",
            hour = 7, minute = 0,
            repeatDays = RepeatDays.WEEKDAYS,
            descriptionAr = "الأحد–الخميس 07:00 ص",
            descriptionEn = "Sun–Thu 7:00 AM"
        ),
        AlarmTemplate(
            id = "early_daily",
            nameAr = "نهوض مبكر يومي",
            nameEn = "Early daily",
            hour = 5, minute = 30,
            repeatDays = RepeatDays.EVERY_DAY,
            challenge = ChallengeType.TEXT_INPUT,
            descriptionAr = "كل يوم 05:30 ص",
            descriptionEn = "Daily 5:30 AM"
        ),
        AlarmTemplate(
            id = "sleep_in_weekend",
            nameAr = "نوم أطول في العطلة",
            nameEn = "Sleep in on weekends",
            hour = 9, minute = 30,
            repeatDays = RepeatDays.WEEKEND,
            descriptionAr = "الجمعة والسبت 09:30 ص",
            descriptionEn = "Fri & Sat 9:30 AM"
        ),
        AlarmTemplate(
            id = "study_daily",
            nameAr = "جلسة دراسة مسائية",
            nameEn = "Evening study",
            hour = 18, minute = 0,
            repeatDays = RepeatDays.EVERY_DAY,
            challenge = ChallengeType.MEMORY,
            descriptionAr = "كل يوم 06:00 م",
            descriptionEn = "Daily 6:00 PM"
        ),
        AlarmTemplate(
            id = "fajr",
            nameAr = "منبه الفجر",
            nameEn = "Fajr alarm",
            hour = 5, minute = 0,
            repeatDays = RepeatDays.EVERY_DAY,
            challenge = ChallengeType.WALKING,
            descriptionAr = "كل يوم 05:00 ص",
            descriptionEn = "Daily 5:00 AM"
        )
    )
}
