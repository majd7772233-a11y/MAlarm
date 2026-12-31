package com.magd.malarm.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.magd.malarm.data.AlarmCategory
import com.magd.malarm.data.ChallengeDifficulty
import com.magd.malarm.data.ChallengeType
import com.magd.malarm.data.RepeatDays
import com.magd.malarm.data.ThemeMode

/**
 * Complete AR/EN string table. Instantiated once per language; Arabic is the default and RTL.
 * Written fresh for MAlarm.
 */
class Strings(val arabic: Boolean) {
    private fun t(ar: String, en: String) = if (arabic) ar else en

    val appName = "MAlarm"
    val tagline = t("المنبه الذكي — استيقظ بذكاء", "Smart alarm — wake up smarter")
    val save = t("حفظ", "Save")
    val cancel = t("إلغاء", "Cancel")
    val delete = t("حذف", "Delete")
    val close = t("إغلاق", "Close")
    val done = t("تم", "Done")
    val clear = t("مسح", "Clear")
    val back = t("رجوع", "Back")

    // Tabs
    val tabAlarms = t("المنبهات", "Alarms")
    val tabTools = t("الأدوات", "Tools")
    val tabStatistics = t("الإحصائيات", "Stats")
    val tabAchievements = t("الإنجازات", "Awards")
    val tabSettings = t("الإعدادات", "Settings")

    fun level(n: Int) = t("المستوى $n", "Level $n")
    val pointsUnit = t("نقطة", "pts")

    private val levelTitlesAr = listOf(
        "مبتدئ", "متعلّم", "مجتهد", "منتظم", "متميز",
        "محترف", "خبير", "أسطورة", "بطل", "إمبراطور الصباح"
    )
    private val levelTitlesEn = listOf(
        "Beginner", "Learner", "Steady", "Consistent", "Focused",
        "Pro", "Expert", "Legend", "Champion", "Morning Master"
    )
    fun levelTitle(level: Int): String {
        val list = if (arabic) levelTitlesAr else levelTitlesEn
        return list[(level - 1).coerceIn(0, list.size - 1)]
    }

    private val daysAr = listOf("أحد", "اثنين", "ثلاثاء", "أربعاء", "خميس", "جمعة", "سبت")
    private val daysEn = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    private val dayLettersAr = listOf("ح", "ن", "ث", "ر", "خ", "ج", "س")
    private val dayLettersEn = listOf("S", "M", "T", "W", "T", "F", "S")
    fun dayName(index: Int): String = (if (arabic) daysAr else daysEn)[index.coerceIn(0, 6)]
    fun dayLetter(index: Int): String = (if (arabic) dayLettersAr else dayLettersEn)[index.coerceIn(0, 6)]

    fun repeatSummary(mask: Int): String {
        if (mask == 0) return repeatOnce
        if (mask == RepeatDays.EVERY_DAY) return repeatDaily
        if (mask == RepeatDays.WEEKDAYS) return repeatWeekdays
        if (mask == RepeatDays.WEEKEND) return repeatWeekend
        return (0..6).filter { RepeatDays.isSet(mask, it) }.joinToString(t("، ", ", ")) { dayName(it) }
    }

    // Home
    val homeGreeting = t("استيقظ بذكاء", "Wake up smarter")
    val nextAlarm = t("المنبه القادم", "Next alarm")
    val noUpcomingAlarm = t("لا يوجد منبه قادم", "No upcoming alarm")
    fun afterDuration(text: String) = t("بعد $text", "in $text")
    val pointsCardTitle = t("نقاطك", "Your points")
    fun pointsToNext(n: Int) = t("متبقٍ $n نقطة للمستوى التالي", "$n pts to the next level")
    val maxLevel = t("وصلت إلى أعلى مستوى!", "You reached the top level!")
    val alarmsTitle = t("المنبهات", "Alarms")
    fun alarmCount(n: Int) = t(
        when (n) {
            0 -> "لا منبهات"
            1 -> "منبه واحد"
            2 -> "منبهان"
            in 3..10 -> "$n منبهات"
            else -> "$n منبّهًا"
        },
        if (n == 1) "1 alarm" else "$n alarms"
    )
    val emptyAlarmsTitle = t("لا توجد منبهات بعد", "No alarms yet")
    val emptyAlarmsBody = t(
        "اضغط زر + لإضافة أول منبه ذكي، أو اضغط مطولًا لاختيار منبه سريع.",
        "Tap + to add your first smart alarm, or long-press it for a quick alarm."
    )
    val addAlarm = t("إضافة منبه", "Add alarm")
    val quickAlarmsTitle = t("منبهات سريعة", "Quick alarms")
    val quickAlarmsHint = t("سيُضاف منبه واحد بعد المدة المختارة", "Adds a one-time alarm after the chosen delay")
    private fun arMinutesUnit(n: Int) = when (n) {
        1 -> "دقيقة"
        2 -> "دقيقتين"
        in 3..10 -> "$n دقائق"
        else -> "$n دقيقة"
    }
    private fun arHoursUnit(n: Int) = when (n) {
        1 -> "ساعة"
        2 -> "ساعتين"
        in 3..10 -> "$n ساعات"
        else -> "$n ساعة"
    }
    fun quickInMinutes(minutes: Int) = t(
        "بعد ${arMinutesUnit(minutes)}",
        if (minutes == 1) "In 1 minute" else "In $minutes minutes"
    )
    fun quickInHours(hours: Int) = t(
        "بعد ${arHoursUnit(hours)}",
        if (hours == 1) "In 1 hour" else "In $hours hours"
    )
    val quickCreated = t("تم إنشاء المنبه السريع", "Quick alarm created")
    val duplicateAlarm = t("تكرار المنبه", "Duplicate alarm")
    val skipNext = t("تخطي المرة القادمة", "Skip next")
    val deleteAlarm = t("حذف المنبه", "Delete alarm")
    val skipNextOn = t("سيتم تخطي الرنة القادمة", "Next occurrence will be skipped")
    val alarmDeleted = t("تم حذف المنبه", "Alarm deleted")
    val permissionBannerTitle = t("صلاحيات ناقصة لضمان الرنين", "Permissions missing for reliable ringing")
    val permissionBannerAction = t("إصلاح", "Fix")
    fun snoozeMinutesShort(n: Int) = t(arMinutesUnit(n), "$n min")
    val snoozeBadge = t("غفوة", "Snooze")
    val alarmOff = t("متوقف", "Off")

    // Editor
    val newAlarmTitle = t("منبه جديد", "New alarm")
    val editAlarmTitle = t("تعديل المنبه", "Edit alarm")
    val timeLabel = t("الوقت", "Time")
    val tapToChangeTime = t("اضغط لتغيير الوقت", "Tap to change time")
    val labelTitle = t("اسم المنبه", "Alarm label")
    val labelHint = t("مثال: الاستيقاظ لصلاة الفجر", "e.g. Morning workout")
    val repeatTitle = t("أيام التكرار", "Repeat days")
    val repeatDaily = t("كل يوم", "Every day")
    val repeatWeekdays = t("أيام العمل", "Weekdays")
    val repeatWeekend = t("عطلة الأسبوع", "Weekend")
    val repeatOnce = t("مرة واحدة", "Once")
    val repeatPresetsTitle = t("اختيار سريع", "Quick presets")
    val challengeTitle = t("تحدي الإيقاظ", "Wake-up challenge")
    val challengeSubtitle = t("لن يتوقف الرنين قبل حل التحدي", "Ringing stops only after you solve it")
    val difficultyTitle = t("مستوى الصعوبة", "Difficulty")
    val ringtoneTitle = t("نغمة الرنين", "Ringtone")
    val ringtoneDefault = t("نغمة المنبه الافتراضية", "Default alarm tone")
    val ringtonePhone = t("نغمة الهاتف الافتراضية", "Default phone ringtone")
    val ringtonePickSystem = t("اختيار نغمة من الجهاز", "Choose device ringtone")
    val ringtonePickFile = t("اختيار ملف صوتي", "Choose audio file")
    val preview = t("تجربة", "Preview")
    val stopPreview = t("إيقاف", "Stop")
    val customRingtone = t("نغمة مخصصة", "Custom ringtone")
    val ringtoneOpenError = t("تعذر فتح الملف الصوتي المحدد", "Could not open the selected audio file")
    val previewError = t("تعذر تشغيل هذه النغمة", "Could not play this ringtone")
    // Recovery notices (audit A2/A6): shown once from a persisted flag, then cleared.
    val dataRecoveredNotice = t("تمت استعادة بياناتك من نسخة احتياطية سليمة", "Your data was restored from a healthy backup")
    val ringMissedNotice = t("تعذر تشغيل رنين المنبه في وقته. راجع إعدادات النظام", "Could not ring the alarm on time. Check system settings")
    fun ringtoneFallbackNotice(label: String) = t(
        "تعذر تشغيل نغمة «$label» المخصصة، فاستُخدمت نغمة المنبه الافتراضية",
        "Custom ringtone \"$label\" could not play; the default alarm tone was used"
    )
    val snoozeTitle = t("الغفوة (Snooze)", "Snooze")
    val snoozeDesc = t("السماح بتأجيل المنبه مؤقتًا", "Allow delaying the alarm temporarily")
    val snoozeDuration = t("مدة الغفوة", "Snooze duration")
    val vibrationTitle = t("الاهتزاز", "Vibration")
    val smartVibration = t("الاهتزاز الذكي", "Smart vibration")
    val smartVibrationDesc = t("نبضات هادئة ومتقطعة بدل الاهتزاز المستمر", "Gentle intermittent pulses instead of continuous buzzing")
    val gradualWake = t("الإيقاظ التدريجي", "Gradual wake")
    val gradualWakeDesc = t("يبدأ الصوت منخفضًا ويتصاعد خلال 30 ثانية", "Sound starts quiet and rises over 30 seconds")
    val categoryTitle = t("التصنيف", "Category")
    val saveAlarm = t("حفظ المنبه", "Save alarm")
    val savedAlarm = t("تم حفظ المنبه", "Alarm saved")
    val deleteAlarmConfirmTitle = t("حذف هذا المنبه؟", "Delete this alarm?")
    val deleteAlarmConfirmBody = t("لا يمكن التراجع عن الحذف.", "This action cannot be undone.")

    // Stats
    val statisticsTitle = t("الإحصائيات", "Statistics")
    val statisticsSubtitle = t("تقدمك في الاستيقاظ", "Your wake-up progress")
    val totalAlarmsStat = t("مرات الرنين", "Alarms rung")
    val successesStat = t("مرات النجاح", "Solved")
    val stepsStat = t("مجموع الخطوات", "Total steps")
    val snoozesStat = t("مرات الغفوة", "Snoozes")
    val successRate = t("نسبة النجاح", "Success rate")
    fun successRateDetail(successes: Int, fired: Int) = t("نجحت في $successes من $fired رنة", "Solved $successes of $fired rings")
    val streakTitle = t("أفضل سلسلة", "Best streak")
    val currentStreak = t("السلسلة الحالية", "Current streak")
    fun dayCount(n: Int) = t(
        when (n) {
            1 -> "يوم واحد"
            2 -> "يومان"
            in 3..10 -> "$n أيام"
            else -> "$n يومًا"
        },
        if (n == 1) "1 day" else "$n days"
    )
    val noSnoozeStreak = t("أفضل سلسلة بدون غفوة", "Best no-snooze streak")
    val weeklyPerformance = t("أداء آخر 7 أيام", "Last 7 days")
    val todayLabel = t("اليوم", "Today")
    val weeklyEmpty = t("سجّل أول نجاح لتبدأ الرسم البياني", "Solve your first alarm to start the chart")
    val pointsLevelTitle = t("النقاط والمستوى", "Points & level")
    fun levelOf(level: Int) = t("المستوى $level من 10", "Level $level of 10")
    val noStatsTitle = t("لا توجد إحصائيات بعد", "No statistics yet")
    val noStatsBody = t("أضف منبهًا وحل تحديه الأول لتظهر أرقامك هنا.", "Add an alarm and solve your first challenge to see your numbers here.")
    val fastSolvesLabel = t("حلول سريعة (أقل من 10 ثوانٍ)", "Fast solves (under 10s)")
    val challengeTypesTried = t("أنواع تحديات مجرّبة", "Challenge types tried")
    val avgSolveTime = t("متوسط زمن الحل", "Avg. solve time")
    fun secondsValue(seconds: Int) = t(
        when (seconds) {
            1 -> "ثانية"
            2 -> "ثانيتين"
            in 3..10 -> "$seconds ثوانٍ"
            else -> "$seconds ثانية"
        },
        "${seconds}s"
    )

    // Achievements
    val achievementsTitle = t("الإنجازات", "Achievements")
    fun unlockedCount(unlocked: Int, total: Int) = t("فتحت $unlocked من $total إنجازًا", "Unlocked $unlocked of $total achievements")
    val overallProgress = t("نسبة الإنجاز", "Overall progress")
    val lockedLabel = t("مغلق", "Locked")
    val unlockedLabel = t("مفتوح", "Unlocked")
    fun progressFraction(current: Int, target: Int) = t("$current من $target", "$current / $target")
    fun targetOf(target: Int) = t("من $target", "/ $target")
    val bonusPointsNote = t("+20 نقطة مكافأة", "+20 bonus points")

    fun achievementTitle(id: String): String = when (id) {
        "WEEK_WARRIOR" -> t("محارب الأسبوع", "Week Warrior")
        "STEP_MASTER" -> t("سيد الخطوات", "Step Master")
        "ALARM_PRO" -> t("محترف المنبه", "Alarm Pro")
        "LIGHTNING" -> t("البرق", "Lightning")
        "EARLY_BIRD" -> t("الطائر المبكر", "Early Bird")
        "COMBO_KING" -> t("ملك الكومبو", "Combo King")
        "NIGHT_OWL" -> t("بومة الليل", "Night Owl")
        "FIRST_STEP" -> t("الخطوة الأولى", "First Step")
        "FAST_10" -> t("سريع البديهة", "Quick Thinker")
        "STEP_LEGEND" -> t("أسطورة المشي", "Step Legend")
        "STREAK_MASTER" -> t("سلسلة ذهبية", "Golden Streak")
        "POINTS_500" -> t("جامع النقاط", "Point Collector")
        "EXPLORER" -> t("مستكشف التحديات", "Challenge Explorer")
        "NO_SNOOZE_30" -> t("انضباط حديدي", "Iron Discipline")
        else -> id
    }

    fun achievementDesc(id: String): String = when (id) {
        "WEEK_WARRIOR" -> t("استيقظ 7 أيام متتالية بدون غفوة", "Wake up 7 days in a row without snoozing")
        "STEP_MASTER" -> t("امشِ 100 خطوة أثناء تحديات المنبه", "Walk 100 steps during alarm challenges")
        "ALARM_PRO" -> t("أكمل 50 تحدي منبه بنجاح", "Solve 50 alarm challenges")
        "LIGHTNING" -> t("احفظ تحديًا في أقل من 10 ثوانٍ", "Solve a challenge in under 10 seconds")
        "EARLY_BIRD" -> t("استيقظ قبل الساعة 6 صباحًا", "Wake up before 6 AM")
        "COMBO_KING" -> t("حافظ على سلسلة نجاح 5 أيام", "Keep a 5-day wake-up streak")
        "NIGHT_OWL" -> t("اضبط منبهًا بين منتصف الليل والرابعة صباحًا", "Set an alarm between midnight and 4 AM")
        "FIRST_STEP" -> t("أكمل أول تحدي منبه بنجاح", "Solve your first alarm challenge")
        "FAST_10" -> t("احفظ 10 تحديات في أقل من 10 ثوانٍ", "Solve 10 challenges in under 10 seconds")
        "STEP_LEGEND" -> t("امشِ 500 خطوة أثناء تحديات المنبه", "Walk 500 steps during alarm challenges")
        "STREAK_MASTER" -> t("حافظ على سلسلة نجاح 10 أيام", "Keep a 10-day wake-up streak")
        "POINTS_500" -> t("اجمع 500 نقطة", "Earn 500 points")
        "EXPLORER" -> t("جرّب 5 أنواع مختلفة من التحديات", "Try 5 different challenge types")
        "NO_SNOOZE_30" -> t("أكمل 30 يومًا بدون غفوة", "Complete 30 days without snoozing")
        else -> ""
    }

    fun achievementUnit(target: Int, id: String): String = when (id) {
        "WEEK_WARRIOR", "COMBO_KING", "STREAK_MASTER", "NO_SNOOZE_30" -> t("يوم", "days")
        "STEP_MASTER", "STEP_LEGEND" -> t("خطوة", "steps")
        "ALARM_PRO" -> t("مرة", "solves")
        "FAST_10" -> t("مرة", "solves")
        "POINTS_500" -> t("نقطة", "pts")
        "EXPLORER" -> t("أنواع", "types")
        "LIGHTNING", "EARLY_BIRD", "NIGHT_OWL", "FIRST_STEP" -> if (target == 1) "" else t("مرة", "times")
        else -> ""
    }

    // Settings
    val settingsTitle = t("الإعدادات", "Settings")
    val appearanceSection = t("المظهر واللغة", "Appearance & language")
    val languageTitle = t("اللغة", "Language")
    val arabicLabel = "العربية"
    val englishLabel = "English"
    val themeTitle = t("السمة", "Theme")
    val themeDark = t("داكن", "Dark")
    val themeLight = t("فاتح", "Light")
    val themeSystem = t("النظام", "System")
    val fontSizeTitle = t("حجم خط التطبيق", "App font size")
    val fontSizeDesc = t("مستقل عن حجم خط النظام لتجنب تشويه الواجهة", "Independent from system font size to keep layouts clean")
    val followSystemFontTitle = t("اتباع حجم خط النظام", "Follow system font size")
    val followSystemFontDesc = t("الافتراضي: يستخدم تكبير خط أندرويد الذي اخترته. أوقفه لتخصيص حجم الخط داخل التطبيق فقط", "Default: uses your Android font scale. Turn off to use only the in-app slider below")
    val permDndTitle = t("وصول سياسة عدم الإزعاج", "Do Not Disturb policy access")
    val permDndDesc = t("يسمح بتجاوز وضع عدم الإزعاج وفق سياسة النظام؛ لا يعمل بدونه", "Lets alarms bypass DND per system policy; without it, DND rules apply")
    val fontSizePreview = t("بهذا الحجم تقرأ نصوص التطبيق", "App text is rendered at this size")
    fun fontSizeValue(n: Int) = "$n"
    val timeFormatTitle = t("صيغة الوقت", "Time format")
    val timeFormat12 = t("12 ساعة", "12-hour")
    val timeFormat24 = t("24 ساعة", "24-hour")
    val alarmDefaultsSection = t("إعدادات المنبه الافتراضية", "Alarm defaults")
    val defaultChallengeTitle = t("التحدي الافتراضي", "Default challenge")
    val defaultDifficultyTitle = t("الصعوبة الافتراضية", "Default difficulty")
    val defaultSnoozeTitle = t("مدة الغفوة الافتراضية", "Default snooze")
    val permissionsSection = t("الصلاحيات والموثوقية", "Permissions & reliability")
    val permNotifications = t("إشعارات الرنين", "Ringing notifications")
    val permNotificationsDesc = t("لعرض شاشة المنبه فوق شاشة القفل", "To show the alarm screen over the lock screen")
    val permExact = t("المنبهات الدقيقة", "Exact alarms")
    val permExactDesc = t("ليبدأ الرنين في الدقيقة المحددة تمامًا", "So ringing starts at the exact minute")
    val permFullScreen = t("شاشة كاملة للتنبيه", "Full-screen alerts")
    val permFullScreenDesc = t("لفتح تحدي الإيقاظ مباشرة على شاشة القفل", "To open the challenge directly on the lock screen")
    val permBattery = t("تجاهل تحسين البطارية", "Ignore battery optimization")
    val permBatteryDesc = t("لمنع تأخير الرنين في وضع الخمول", "To prevent delayed ringing while idle")
    val permGranted = t("مفعّل", "Granted")
    val permNeeded = t("يحتاج تفعيلًا", "Needs action")
    val permOpen = t("فتح", "Open")
    val permAllow = t("سماح", "Allow")
    val clearStatsTitle = t("مسح الإحصائيات", "Clear statistics")
    val clearStatsDesc = t("حذف كل النقاط والإنجازات والإحصائيات نهائيًا", "Permanently erase all points, achievements and stats")
    val clearStatsButton = t("مسح الإحصائيات", "Clear statistics")
    val clearStatsConfirmTitle = t("مسح كل الإحصائيات؟", "Clear all statistics?")
    val clearStatsConfirmBody = t("سيتم حذف النقاط والإنجازات وسجل الاستيقاظ، ولا يمكن التراجع.", "Points, achievements and wake-up history will be erased permanently.")
    val clearedStats = t("تم مسح الإحصائيات", "Statistics cleared")
    val dataSectionTitle = t("البيانات", "Your data")
    val exportDataTitle = t("تصدير البيانات", "Export data")
    val exportDataDesc = t("حفظ المنبهات والإعدادات والتقدّم في ملف نسخ احتياطي", "Save alarms, settings and progress to a backup file")
    val exportDataButton = t("تصدير نسخة احتياطية", "Export backup")
    val exportSuccess = t("تم تصدير النسخة الاحتياطية", "Backup exported")
    val exportFailed = t("تعذّر التصدير", "Export failed")
    val importDataTitle = t("استيراد البيانات", "Import data")
    val importDataDesc = t("استعادة نسخة احتياطية سابقة، مع استبدال البيانات الحالية", "Restore an earlier backup, replacing current data")
    val importDataButton = t("استيراد نسخة احتياطية", "Import backup")
    val importConfirmTitle = t("استيراد النسخة الاحتياطية؟", "Import this backup?")
    val importConfirmBody = t("سيتم استبدال المنبهات والإعدادات والتقدّم الحالية بمحتوى الملف. لا يمكن التراجع.", "Current alarms, settings and progress will be replaced by the file contents. This cannot be undone.")
    val importSuccess = t("تم استيراد البيانات بنجاح", "Data imported successfully")
    val importFailed = t("ملف غير صالح أو إصدار غير مدعوم", "Invalid file or unsupported version")
    val aboutTitle = t("عن التطبيق", "About")
    val aboutBody = t(
        "MAlarm منبه ذكي لا يتوقف قبل أن تحل تحديه. الإصدار 1.0.0 — بياناتك محفوظة على جهازك فقط.",
        "MAlarm is a smart alarm that only stops after you solve its challenge. Version 1.0.0 — your data stays on this device only."
    )
    val devSection = t("المطور", "Developer")
    val developerName = t("مجد أنور", "Majd Anwar")
    val developerRole = t("تطوير وتصميم التطبيق", "Developer & designer")
    val contactPhoneTitle = t("اتصال هاتفي", "Phone")
    val phoneHint = t("اضغط للاتصال بالمطور", "Tap to call the developer")
    val contactEmailTitle = t("البريد الإلكتروني", "Email")
    val emailHint = t("اضغط لنسخ البريد الإلكتروني", "Tap to copy the email")
    val copiedEmail = t("تم نسخ البريد الإلكتروني", "Email copied to clipboard")
    val dialError = t("لا يوجد تطبيق اتصال على الجهاز", "No dialer app available on this device")
    val shareApp = t("مشاركة التطبيق", "Share app")
    val shareText = t(
        "جرّب MAlarm — المنبه الذكي الذي يتحداك لتستيقظ في وقتك!\n",
        "Try MAlarm — the smart alarm that challenges you awake on time!\n"
    )
    val shareChooser = t("مشاركة عبر", "Share via")
    val privacyTitle = t("الخصوصية", "Privacy")
    val privacyDesc = t("كل بياناتك محفوظة على جهازك فقط، ولا نجمع أي بيانات أو نرسلها لأي جهة.", "All your data stays on your device. Nothing is collected or sent anywhere.")

    // About app & developer
    val aboutDevTitle = t("عن التطبيق والمطور", "About app & developer")
    val aboutDevDesc = t("تعرّف على المزايا والمطور ووسائل التواصل", "Explore features, the developer and contact")
    val aboutTagline = t("استيقظ بذكاء، وابدأ يومك بقوة", "Wake up smarter and own your day")
    val aboutVersionLabel = t("الإصدار", "Version")
    val aboutFeaturesTitle = t("لماذا MAlarm؟", "Why MAlarm?")
    val aboutFeatureChallengesTitle = t("تحديات ذكية", "Smart challenges")
    val aboutFeatureChallengesDesc = t("12 تحديًا لا يتوقف المنبه قبل حلها", "12 challenge types that only stop when solved")
    val aboutFeatureInsightsTitle = t("إحصائيات وإنجازات", "Stats & achievements")
    val aboutFeatureInsightsDesc = t("تابع نقاطك وسلسلة نجاحك وأوسمتك", "Track points, streaks and unlockable awards")
    val aboutFeaturePersonalTitle = t("تجربة على ذوقك", "Made yours")
    val aboutFeaturePersonalDesc = t("عربية وإنجليزية، سمات وخطوط وأصوات", "Arabic & English, themes, fonts and sounds")
    val aboutFeatureToolsTitle = t("أدوات يومية", "Daily tools")
    val aboutFeatureToolsDesc = t("ساعة إيقاف ومؤقت وحاسبة نوم ذكية", "Stopwatch, timer and a smart sleep planner")
    val aboutFeaturePrivacyTitle = t("خصوصية كاملة", "Private by design")
    val aboutFeaturePrivacyDesc = t("كل شيء على جهازك دون حسابات", "Everything stays on your device, no account")
    val aboutFeatureOfflineTitle = t("يعمل دون إنترنت", "Works offline")
    val aboutFeatureOfflineDesc = t("منبهاتك جاهزة دائمًا وفي كل مكان", "Your alarms are always ready, anywhere")
    val aboutStatChallengesLabel = t("تحديًا", "challenges")
    val aboutStatAwardsLabel = t("وسامًا", "awards")
    val aboutStatThemesLabel = t("سمات", "themes")
    val aboutDeveloperCardTitle = t("المطور", "Developer")
    val aboutThanks = t("شكرًا لاستخدامك MAlarm", "Thanks for using MAlarm")
    val aboutTechTitle = t("صُنع باستخدام", "Built with")
    val aboutTechKotlin = "Kotlin"
    val aboutTechCompose = "Jetpack Compose"
    val aboutTechMaterial = "Material 3"

    // Tools
    val toolsTitle = t("الأدوات", "Tools")
    val toolsSubtitle = t("أدوات سريعة ليوم أكثر إنتاجية", "Quick tools for a more productive day")
    val toolStopwatch = t("ساعة الإيقاف", "Stopwatch")
    val toolTimer = t("المؤقت", "Timer")
    val toolSleep = t("حاسبة النوم", "Sleep planner")
    val stopwatchStart = t("ابدأ", "Start")
    val stopwatchPause = t("إيقاف مؤقت", "Pause")
    val stopwatchResume = t("متابعة", "Resume")
    val stopwatchReset = t("تصفير", "Reset")
    val stopwatchLap = t("لفة", "Lap")
    val stopwatchLapsTitle = t("اللفات", "Laps")
    fun stopwatchLapLabel(n: Int) = t("اللفة $n", "Lap $n")
    val stopwatchLapSplit = t("الجزئي", "Split")
    val stopwatchLapTotal = t("الإجمالي", "Total")
    val stopwatchNoLaps = t("اضغط «لفة» لتسجيل الزمن الجزئي", "Tap Lap to record a split time")
    val timerPresetsTitle = t("مدد سريعة", "Quick presets")
    fun timerPresetLabel(minutes: Int) = t(
        arMinutesUnit(minutes),
        if (minutes == 1) "1 minute" else "$minutes minutes"
    )
    val timerCustomTitle = t("مدة مخصصة", "Custom duration")
    val timerUnitMinutes = t("دقائق", "Minutes")
    val timerUnitSeconds = t("ثوانٍ", "Seconds")
    val timerStart = t("تشغيل", "Start")
    val timerPause = t("إيقاف مؤقت", "Pause")
    val timerResume = t("متابعة", "Resume")
    val timerReset = t("إعادة", "Reset")
    val timerReady = t("جاهز للبدء", "Ready to start")
    val timerRunning = t("قيد التشغيل", "Running")
    val timerPaused = t("متوقف مؤقتًا", "Paused")
    val timerFinishedTitle = t("انتهى الوقت!", "Time's up!")
    val timerFinishedBody = t("انتهى المؤقت الخاص بك.", "Your timer has finished.")
    val timerDismiss = t("حسنًا", "OK")
    val sleepModeWakeAt = t("أريد الاستيقاظ في", "Wake me at")
    val sleepModeSleepNow = t("أريد النوم الآن", "Sleep now")
    val sleepWakeTimeTitle = t("وقت الاستيقاظ", "Wake-up time")
    val sleepTapToChange = t("اضغط لتغيير الوقت", "Tap to change time")
    val sleepSetWakeAlarm = t("اضبط منبه الاستيقاظ", "Set wake-up alarm")
    val sleepNowLabel = t("الوقت الآن", "Current time")
    val sleepHourLabel = t("ساعة", "Hour")
    val sleepMinuteLabel = t("دقيقة", "Minute")
    val sleepBedSuggestionsTitle = t("أوقات النوم المقترحة", "Suggested bedtimes")
    val sleepWakeSuggestionsTitle = t("أوقات الاستيقاظ المقترحة", "Suggested wake-up times")
    val sleepHint = t(
        "تشمل الحسابات 15 دقيقة للاستغراق في النوم، ودورة النوم 90 دقيقة.",
        "Calculations include 15 minutes to fall asleep; each sleep cycle is 90 minutes."
    )
    val sleepSetAlarm = t("اضبط منبهًا", "Set alarm")
    fun sleepCycleLabel(cycles: Int): String {
        val hours = when (cycles) {
            6 -> t("9 ساعات", "9 hours")
            5 -> t("7.5 ساعة", "7.5 hours")
            4 -> t("6 ساعات", "6 hours")
            else -> t("4.5 ساعة", "4.5 hours")
        }
        return t("$cycles دورات · $hours", "$cycles cycles · $hours")
    }

    // Ringing
    val ringHeader = t("أكمل التحدي لإيقاف المنبه", "Complete the challenge to stop the alarm")
    val ringSnooze = t("غفوة", "Snooze")
    fun ringSnoozeMinutes(n: Int) = t("غفوة $n د", "Snooze $n min")
    val ringSnoozeHint = t("أو خذ غفوة قصيرة", "Or take a short snooze")
    val ringSnoozeDisabled = t("الغفوة غير مفعّلة لهذا المنبه", "Snooze is disabled for this alarm")
    val snoozeLimitReached = t("وصلت إلى الحد الأقصى للغفوات في هذا المنبه", "Maximum snoozes reached for this alarm")
    val maxSnoozesTitle = t("الحد الأقصى للغفوات", "Maximum snoozes")
    fun maxSnoozesLabel(n: Int) = if (n == 0) t("بدون حد", "Unlimited") else t("$n", "$n")
    val snoozeEscalation = t("غفوة تصاعدية", "Escalating snooze")
    val snoozeEscalationDesc = t("تزداد مدة كل غفوة تالية (حتى 60 دقيقة)", "Each snooze lasts longer than the previous (up to 60 min)")
    val profilesTitle = t("ملفات الروتين", "Routine profiles")
    val profilesDesc = t("المنبهات تعمل فقط في الملف النشط المختار", "Alarms only ring in the active profile")
    val defaultProfile = t("عام", "General")
    val addProfile = t("إضافة ملف", "Add profile")
    val profileNameHint = t("اسم الملف، مثال: رمضان أو سفر", "Profile name, e.g. Ramadan or Travel")
    val deleteProfile = t("حذف الملف", "Delete profile")
    val alarmProfileTitle = t("ملف الروتين", "Routine profile")
    val exceptionsTitle = t("استثناءات التواريخ", "Date exceptions")
    val addSkipDate = t("إضافة يوم تخطي", "Add skip day")
    val addExtraDate = t("إضافة يوم رنين إضافي", "Add extra ring day")
    val noExceptionDates = t("لا توجد تواريخ مستثناة", "No exception dates")
    fun profileInactive(name: String) = t("غير نشط: $name", "Inactive: $name")
    val ringHold = t("اضغط باستمرار", "Press and hold")
    val ringHoldHint = t("استمر بالضغط حتى تكتمل الدائرة", "Keep holding until the circle completes")
    val ringMathTitle = t("حل العملية الحسابية", "Solve the math problem")
    val ringAnswerHint = t("الإجابة", "Answer")
    val ringSubmit = t("تحقق", "Check")
    val ringWrong = t("إجابة غير صحيحة، حاول مجددًا", "Not quite — try again")
    val ringTextTitle = t("اكتب العبارة التالية", "Type the phrase below")
    val ringTextHint = t("اكتب هنا", "Type here")
    val ringSortTitle = t("اضغط الأرقام من الأصغر إلى الأكبر", "Tap the numbers from smallest to largest")
    val ringOddTitle = t("اعثر على الرمز المختلف", "Find the odd symbol out")
    val ringPatternTitle = t("احفظ النمط ثم أعده", "Memorize the pattern, then repeat it")
    val ringPatternWatch = t("احفظ النمط...", "Memorize the pattern...")
    val ringMemoryTitle = t("احفظ الرقم ثم اكتبه", "Memorize the code, then type it")
    val ringMemoryShow = t("احفظ الرقم...", "Memorize the code...")
    val ringMemoryHint = t("اكتب الرقم", "Enter the code")
    val ringWalkingTitle = t("امشِ لإيقاف المنبه", "Walk to stop the alarm")
    fun ringWalkingProgress(current: Int, target: Int) = t("$current من $target خطوة", "$current of $target steps")
    val ringWalkingHint = t("احمل هاتفك وامشِ بخطوات واضحة", "Hold your phone and take clear steps")
    val ringNoSensor = t("لا يوجد حساس حركة متاح على هذا الجهاز", "Motion sensor unavailable on this device")
    val ringDebugSkip = t("تخطي (وضع الاختبار)", "Skip (debug only)")
    val ringShakeTitle = t("حرّك الهاتف لإيقاف المنبه", "Shake your phone to stop the alarm")
    fun ringShakeProgress(current: Int, target: Int) = t("$current من $target هزة", "$current of $target shakes")
    val ringShakeHint = t("هزّ الهاتف بقوة", "Shake the phone firmly")
    val ringRiddleTitle = t("حل اللغز", "Solve the riddle")
    val ringStroopTitle = t("تحدّي الألوان الثلاثي", "Triple colour clash")
    fun ringStroopPrompt(prompt: com.magd.malarm.challenge.StroopPrompt) = when (prompt) {
        com.magd.malarm.challenge.StroopPrompt.INK -> t("اختر لون الكلمة", "Pick the ink colour")
        com.magd.malarm.challenge.StroopPrompt.BACKGROUND -> t("اختر لون الخلفية", "Pick the background colour")
        com.magd.malarm.challenge.StroopPrompt.WORD -> t("اختر محتوى الكلمة", "Pick the word's meaning")
    }
    fun ringStroopProgress(round: Int, total: Int) = t("الجولة $round من $total", "Round $round of $total")
    val ringStopAlarm = t("إيقاف المنبه", "Stop alarm")
    val ringPlainHeader = t("حان وقت المنبه", "It's time to wake up")
    val previewAlarm = t("معاينة المنبه", "Preview alarm")
    val previewAlarmHint = t("جرّب الصوت والاهتزاز كما ضُبطا، دون تفعيل المنبه أو جدولته", "Try the sound and vibration as configured, without enabling or scheduling the alarm")
    fun alarmSetAfter(text: String) = t("تم ضبط المنبه بعد $text", "Alarm set in $text")
    val ringReverseTitle = t("اكتب الكلمة معكوسة", "Type the word backwards")
    val ringTapTitle = t("اضغط الزر مرات محددة", "Tap the button exactly this many times")
    fun ringTapCount(n: Int, target: Int) = t("$n / $target", "$n / $target")
    val ringTapButton = t("اضغط هنا", "Tap here")
    val ringGuessTitle = t("خمّن الرقم بين 1 و", "Guess the number between 1 and")
    val ringGuessHigher = t("أكبر من ذلك… جرّب رقماً أكبر", "Higher… try a bigger number")
    val ringGuessLower = t("أصغر من ذلك… جرّب رقماً أصغر", "Lower… try a smaller number")
    val templatesTitle = t("قوالب جاهزة", "Ready templates")
    val templatesCreated = t("تم إنشاء المنبه من القالب", "Alarm created from template")
    val templatesHint = t("اختر قالباً لإنشاء منبه جاهز بضغطة واحدة", "Pick a template to create a ready-made alarm in one tap")
    val historyTitle = t("سجل المنبهات", "Alarm history")
    val historyEmpty = t("لا توجد أحداث بعد — ستظهر هنا مرات الرنين والحل والغفوة", "No events yet — rings, solves and snoozes will appear here")
    fun historyFired(label: String) = t("رنّ: $label", "Rang: $label")
    fun historySolved(label: String) = t("حُلّ: $label", "Solved: $label")
    fun historySnoozed(label: String) = t("غفوة: $label", "Snoozed: $label")
    val insightsTitle = t("رؤى مفصلة", "Detailed insights")
    val insightsBestDay = t("أفضل يوم", "Best day")
    val insightsAvgSolve = t("متوسط زمن الحل", "Avg. solve time")
    val insightsActiveDays = t("أيام نشطة", "Active days")
    val insightsSnoozesTotal = t("إجمالي الغفوات", "Total snoozes")
    fun ringReverseWord(word: String) = t("الكلمة: $word", "Word: $word")
    val ringReverseHint = t("اكتبها من الآخر", "Type it in reverse")
    val ringSuccessTitle = t("أحسنت! استيقظت", "Great job! You're up")
    val ringSuccessSubtitle = t("تم إيقاف المنبه", "Alarm stopped")
    fun ringPointsEarned(n: Int) = t("+$n نقطة", "+$n points")
    val ringNewAchievements = t("إنجازات جديدة!", "New achievements!")
    val ringClose = t("متابعة اليوم", "Start the day")
    val ringMissing = t("انتهت هذه الجلسة", "This alarm session has ended")
    val ringSnoozedSession = t("رنة غفوة", "Snooze ring")

    // Challenge names + hints
    fun challengeName(type: ChallengeType): String = when (type) {
        ChallengeType.NO_CHALLENGE -> t("بدون تحدي", "No challenge")
        ChallengeType.HOLD -> t("اضغط باستمرار", "Hold")
        ChallengeType.MATH -> t("عملية حسابية", "Math")
        ChallengeType.TEXT_INPUT -> t("كتابة عبارة", "Type phrase")
        ChallengeType.SORT_NUMBERS -> t("ترتيب الأرقام", "Sort numbers")
        ChallengeType.ODD_ONE_OUT -> t("الرمز المختلف", "Odd one out")
        ChallengeType.DRAW_PATTERN -> t("رسم النمط", "Draw pattern")
        ChallengeType.WALKING -> t("المشي", "Walking")
        ChallengeType.SHAKE_COUNT -> t("هز الهاتف", "Shake")
        ChallengeType.RIDDLE -> t("لغز", "Riddle")
        ChallengeType.STROOP -> t("تطابق الألوان", "Color clash")
        ChallengeType.MEMORY -> t("ذاكرة الأرقام", "Memory code")
        ChallengeType.REVERSE -> t("الكلمة المعكوسة", "Reverse word")
        ChallengeType.TAP_COUNT -> t("اضغط مرات محددة", "Tap count")
        ChallengeType.GUESS_NUMBER -> t("خمن الرقم", "Guess the number")
    }

    fun challengeHint(type: ChallengeType): String = when (type) {
        ChallengeType.NO_CHALLENGE -> t("منبه عادي: اضغط إيقاف المنبه عند الرنين", "Regular alarm: just tap Stop when it rings")
        ChallengeType.HOLD -> t("اضغط مطولًا على الدائرة حتى تكتمل", "Press and hold the circle until it fills")
        ChallengeType.MATH -> t("حل عملية حسابية سريعة", "Solve a quick arithmetic problem")
        ChallengeType.TEXT_INPUT -> t("اكتب عبارة الاستيقاظ كما هي", "Type the wake-up phrase exactly")
        ChallengeType.SORT_NUMBERS -> t("رتّب الأرقام تصاعديًا", "Order the numbers ascending")
        ChallengeType.ODD_ONE_OUT -> t("اعثر على الرمز المختلف بين المتشابهات", "Spot the symbol that differs")
        ChallengeType.DRAW_PATTERN -> t("احفظ النمط المضاء ثم أعده", "Memorize the lit pattern then repeat it")
        ChallengeType.WALKING -> t("امشِ خطوات حقيقية لإيقاف الرنين", "Walk real steps to stop the ringing")
        ChallengeType.SHAKE_COUNT -> t("هزّ الهاتف عدة مرات", "Shake the phone several times")
        ChallengeType.RIDDLE -> t("اختر الإجابة الصحيحة للغز", "Choose the right answer to a riddle")
        ChallengeType.STROOP -> t("اختر لون الخلفية أو لون الكلمة أو محتواها حسب المطلوب", "Pick the background colour, ink colour or word meaning as asked")
        ChallengeType.MEMORY -> t("احفظ رمزًا ثم اكتبه بعد اختفائه", "Memorize a code and type it after it hides")
        ChallengeType.REVERSE -> t("اكتب الكلمة من آخر حرف", "Type the word from last letter to first")
        ChallengeType.TAP_COUNT -> t("اضغط الزر العدد المطلوب من المرات", "Tap the button the required number of times")
        ChallengeType.GUESS_NUMBER -> t("خمّن الرقم السري من التلميحات", "Guess the secret number from the hints")
    }

    fun difficultyName(d: ChallengeDifficulty): String = when (d) {
        ChallengeDifficulty.EASY -> t("سهل", "Easy")
        ChallengeDifficulty.NORMAL -> t("متوسط", "Normal")
        ChallengeDifficulty.HARD -> t("صعب", "Hard")
    }

    fun categoryName(c: AlarmCategory): String = when (c) {
        AlarmCategory.GENERAL -> t("عام", "General")
        AlarmCategory.WORK -> t("عمل", "Work")
        AlarmCategory.STUDY -> t("دراسة", "Study")
        AlarmCategory.SPORT -> t("رياضة", "Sport")
        AlarmCategory.PRAYER -> t("صلاة", "Prayer")
        AlarmCategory.HEALTH -> t("صحة", "Health")
        AlarmCategory.SLEEP -> t("نوم", "Sleep")
    }

    fun themeName(mode: ThemeMode): String = when (mode) {
        ThemeMode.DARK -> themeDark
        ThemeMode.LIGHT -> themeLight
        ThemeMode.SYSTEM -> themeSystem
    }
}

val LocalStrings = staticCompositionLocalOf { Strings(true) }
