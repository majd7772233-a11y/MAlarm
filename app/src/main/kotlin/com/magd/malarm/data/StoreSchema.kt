package com.magd.malarm.data

/**
 * Stored-state schema versioning and migrations (audit Phase 2, finding 3).
 *
 * The store persists three JSON documents (alarms / settings / progress) under `*_v1` keys.
 * [CURRENT_SCHEMA] tracks the *model* version of those documents independently of the key
 * names: legacy installs written before versioning existed have no version stamp and are
 * treated as schema 0. Each schema bump adds one step to [migrate]; steps are pure
 * normalisations over already-parsed values so they run identically on load and on import.
 *
 * Why normalisation matters: Gson constructs data classes without invoking the Kotlin
 * constructor, so a field missing from older JSON keeps the JVM default (0 / false / null)
 * instead of the declared Kotlin default. [normaliseAlarms] and friends restore the intended
 * defaults and clamp out-of-range values, so an older (or hand-edited) document can never
 * produce an alarm with hour 99 or a duplicated id.
 */
object StoreSchema {

    /** Current on-disk model version. v2 adds the stable alarm uid; v3 adds routine profiles. */
    const val CURRENT_SCHEMA = 3

    /** Schema 0 = pre-versioning legacy documents (no stamp). */
    const val LEGACY_SCHEMA = 0

    /**
     * Migrates already-parsed legacy values from [fromVersion] up to [CURRENT_SCHEMA].
     * Unknown/newer versions are returned untouched (tolerant reader: a newer build's data
     * is never downgraded or wiped by this build).
     */
    fun migrate(
        fromVersion: Int,
        alarms: List<Alarm>,
        settings: AppSettings,
        progress: ProgressData,
        profiles: List<RoutineProfile> = emptyList()
    ): AppState {
        var a = alarms
        var s = settings
        var p = progress
        var version = fromVersion
        while (version < CURRENT_SCHEMA) {
            when (version) {
                LEGACY_SCHEMA -> {
                    // v0 -> v1: documents written before per-field defaults were guaranteed.
                    // Normalise every section so missing Gson fields regain their defaults.
                    a = normaliseAlarms(a)
                    s = normaliseSettings(s)
                    p = normaliseProgress(p)
                }
                1 -> {
                    // v1 -> v2: assign stable never-reused alarm uids.
                    a = normaliseAlarms(a)
                }
                2 -> {
                    // v2 -> v3: routine profiles (existing alarms fall back to the default profile).
                    a = normaliseAlarms(a)
                    s = normaliseSettings(s)
                }
                else -> {
                    // Future step placeholder: normalise defensively rather than fail.
                    a = normaliseAlarms(a)
                    s = normaliseSettings(s)
                    p = normaliseProgress(p)
                }
            }
            version++
        }
        val safeProfiles = normaliseProfiles(profiles)
        val safeActive = s.activeProfileId.takeIf { id -> safeProfiles.any { it.id == id } }
            ?: RoutineProfile.DEFAULT_ID
        val profileIds = safeProfiles.map { it.id }.toSet()
        val sanitizedAlarms = a.map { alarm ->
            val pid = (alarm.profileId as String?)
            if (pid.isNullOrBlank() || pid in profileIds) alarm else alarm.copy(profileId = "")
        }
        return AppState(
            alarms = sanitizedAlarms,
            settings = s.copy(activeProfileId = safeActive),
            progress = p,
            profiles = safeProfiles
        )
    }

    /** Guarantees the default profile exists first and that ids/names are usable and unique. */
    fun normaliseProfiles(raw: List<RoutineProfile>): List<RoutineProfile> {
        val used = mutableSetOf<String>()
        val cleaned = raw.mapNotNull { p ->
            val rawId: String? = p.id
            val rawName: String? = p.name
            val id = rawId?.takeIf { it.isNotBlank() && it !in used }
                ?: java.util.UUID.randomUUID().toString()
            used += id
            RoutineProfile(
                id = id,
                name = rawName?.trim()?.takeIf { it.isNotEmpty() }?.take(30)
                    ?: if (id == RoutineProfile.DEFAULT_ID) "عام" else "ملف روتين",
                createdAt = if (p.createdAt > 0L) p.createdAt else 0L
            )
        }.take(50).toMutableList()
        if (cleaned.none { it.id == RoutineProfile.DEFAULT_ID }) {
            cleaned.add(0, RoutineProfile(id = RoutineProfile.DEFAULT_ID, name = "عام", createdAt = 0L))
        }
        return cleaned
    }

    private fun validDateKeys(raw: Set<String>?): Set<String> {
        if (raw == null) return emptySet()
        val pattern = Regex("""^\d{4}-\d{2}-\d{2}$""")
        return raw.filter { key ->
            pattern.matches(key) && key.substring(5, 7).toInt() in 1..12 && key.substring(8, 10).toInt() in 1..31
        }.take(366).toSet()
    }

    /**
     * Restores Kotlin defaults for fields Gson may have left at JVM defaults, clamps ranges
     * and guarantees unique positive ids. Unknown enum constants already arrive as null and
     * are handled by the nullable accessors on [Alarm]; they are normalised here too so a
     * migrated document re-serialises with valid constants.
     */
    fun normaliseAlarms(raw: List<Alarm>): List<Alarm> {
        val usedIds = mutableSetOf<Int>()
        val usedUids = mutableSetOf<String>()
        var nextFree = (raw.maxOfOrNull { it.id } ?: 0) + 1
        return raw.map { a ->
            var id = a.id
            if (id <= 0 || id in usedIds) {
                id = nextFree++
            }
            usedIds += id
            // Legacy rows have no uid: give each one a fresh, never-reused identity so ring
            // sessions can bind to an identity independent of the recyclable numeric id.
            val rawUid: String? = a.uid
            val uid = rawUid?.takeIf { it.isNotBlank() && it !in usedUids }
                ?: java.util.UUID.randomUUID().toString().also { usedUids += it }
            usedUids += uid
            Alarm(
                id = id,
                uid = uid,
                hour = a.hour.coerceIn(0, 23),
                minute = a.minute.coerceIn(0, 59),
                label = a.label ?: "",
                repeatDays = a.repeatDays and 0x7F,
                challenge = a.challenge ?: ChallengeType.MATH,
                difficulty = a.difficulty ?: ChallengeDifficulty.NORMAL,
                ringtoneUri = a.ringtoneUri?.takeIf { it.isNotBlank() },
                ringtoneName = a.ringtoneName ?: "",
                snoozeEnabled = a.snoozeEnabled,
                snoozeMinutes = if (a.snoozeMinutes in 1..60) a.snoozeMinutes else 5,
                vibrationEnabled = a.vibrationEnabled,
                smartVibration = a.smartVibration,
                gradualWake = a.gradualWake,
                enabled = a.enabled,
                skipNext = a.skipNext,
                category = a.category ?: AlarmCategory.GENERAL,
                createdAt = if (a.createdAt > 0L) a.createdAt else 0L,
                profileId = (a.profileId as String?)?.trim().orEmpty(),
                skipDates = validDateKeys(a.skipDates as Set<String>?),
                extraDates = validDateKeys(a.extraDates as Set<String>?) - validDateKeys(a.skipDates as Set<String>?),
                maxSnoozes = a.maxSnoozes.coerceIn(0, 20),
                snoozeEscalation = a.snoozeEscalation,
                snoozeCount = a.snoozeCount.coerceIn(0, 20)
            )
        }
    }

    fun normaliseSettings(raw: AppSettings): AppSettings {
        // Review 1.0.3 finding 10: Gson can leave non-nullable enum fields null for hand-edited
        // or corrupt documents; read them through nullable locals so the UI `when` never sees null.
        val safeLanguage: AppLanguage? = raw.language
        val safeTheme: ThemeMode? = raw.themeMode
        return raw.copy(
            language = safeLanguage ?: AppLanguage.AR,
            themeMode = safeTheme ?: ThemeMode.DARK,
            defaultChallenge = raw.defaultChallenge ?: ChallengeType.MATH,
            defaultDifficulty = raw.defaultDifficulty ?: ChallengeDifficulty.NORMAL,
            defaultSnoozeMinutes = if (raw.defaultSnoozeMinutes in 1..60) raw.defaultSnoozeMinutes else 5,
            fontSizeSp = if (raw.fontSizeSp in 8..24) raw.fontSizeSp else 12,
            activeProfileId = (raw.activeProfileId as String?)?.takeIf { it.isNotBlank() }
                ?: RoutineProfile.DEFAULT_ID
        )
    }

    fun normaliseProgress(raw: ProgressData): ProgressData = ProgressData(
        stats = raw.stats ?: emptyMap(),
        unlocked = raw.unlocked ?: emptyMap(),
        points = raw.points.coerceAtLeast(0),
        completedChallengeTypes = raw.completedChallengeTypes ?: emptySet(),
        lateNightSets = raw.lateNightSets.coerceAtLeast(0),
        bestStreak = raw.bestStreak.coerceAtLeast(0),
        bestNoSnoozeStreak = raw.bestNoSnoozeStreak.coerceAtLeast(0),
        fastestSolveMs = raw.fastestSolveMs.coerceAtLeast(0L)
    )
}

/**
 * Manual export/import envelope (audit Phase 2). Cloud/device backup of the local store is
 * excluded on purpose (audit A8: ringtone URI grants are device-bound), so moving data relies
 * on this explicit, user-initiated JSON file instead.
 */
data class BackupEnvelope(
    val app: String = "MAlarm",
    val schemaVersion: Int = StoreSchema.CURRENT_SCHEMA,
    val exportedAt: Long = 0L,
    val alarms: List<Alarm> = emptyList(),
    val settings: AppSettings? = null,
    val progress: ProgressData? = null,
    val history: List<AlarmEvent> = emptyList(),
    val profiles: List<RoutineProfile> = emptyList()
)

/** Pure encode/decode for [BackupEnvelope]; validation failures are reported, never thrown. */
object BackupCodec {

    sealed interface ImportResult {
        data class Success(val state: AppState, val history: List<AlarmEvent> = emptyList()) : ImportResult
        data class Failure(val reason: Reason) : ImportResult
    }

    enum class Reason { NOT_A_BACKUP, UNSUPPORTED_SCHEMA, CORRUPT }

    fun exportJson(state: AppState, gson: com.google.gson.Gson, exportedAt: Long, history: List<AlarmEvent> = emptyList()): String =
        gson.toJson(
            BackupEnvelope(
                schemaVersion = StoreSchema.CURRENT_SCHEMA,
                exportedAt = exportedAt,
                alarms = state.alarms,
                settings = state.settings,
                progress = state.progress,
                history = history,
                profiles = state.profiles
            )
        )

    fun importJson(json: String, gson: com.google.gson.Gson): ImportResult {
        val envelope = runCatching { gson.fromJson(json.trim(), BackupEnvelope::class.java) }.getOrNull()
            ?: return ImportResult.Failure(Reason.CORRUPT)
        if (envelope.app != "MAlarm") return ImportResult.Failure(Reason.NOT_A_BACKUP)
        if (envelope.schemaVersion > StoreSchema.CURRENT_SCHEMA) {
            return ImportResult.Failure(Reason.UNSUPPORTED_SCHEMA)
        }
        val alarms = envelope.alarms ?: return ImportResult.Failure(Reason.CORRUPT)
        // Route through the migration chain so older exports gain their missing defaults.
        val migrated = StoreSchema.migrate(
            fromVersion = envelope.schemaVersion.coerceAtLeast(StoreSchema.LEGACY_SCHEMA),
            alarms = alarms,
            settings = envelope.settings ?: AppSettings(),
            progress = envelope.progress ?: ProgressData(),
            profiles = envelope.profiles ?: emptyList()
        )
        // An export written by 1.0.x has schemaVersion 1 (or a 2-stamp with no uid field);
        // normalise after migration so every imported alarm owns a stable, unique uid.
        // Settings/history are normalised too so corrupt entries can never crash the UI or
        // poison stored state (finding 10); invalid history rows are dropped, not fatal.
        val safeHistory = (envelope.history ?: emptyList())
            .filter { it.at > 0L && it.alarmId > 0 }
            .sortedByDescending { it.at }.take(AlarmHistory.MAX_EVENTS)
        return ImportResult.Success(
            state = migrated.copy(
                alarms = StoreSchema.normaliseAlarms(migrated.alarms),
                settings = StoreSchema.normaliseSettings(migrated.settings)
            ),
            history = safeHistory
        )
    }
}
