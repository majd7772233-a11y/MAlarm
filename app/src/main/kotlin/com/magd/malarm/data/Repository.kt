package com.magd.malarm.data

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max
import kotlin.math.min

/**
 * Single source of truth. All state is local JSON + SharedPreferences so broadcast receivers and
 * services can read it synchronously, even in a cold process.
 *
 * Reliability contract (audit A2): every key keeps a last-good backup copy. On load, a value
 * that fails JSON validation or contains no alarms while a backup does is replaced by its backup;
 * corruption never silently overwrites user data with an empty default. [consumeRecoveredFromBackup]
 * reports (once) that a recovery happened so the UI can tell the user.
 */
class AlarmRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val gson = Gson()

    // Declared before _state: loadState() (invoked by the _state initializer below) writes this
    // flag, so its own initializer must run first or it would clobber the recovery result.
    @Volatile private var _recoveredFromBackup: Boolean = false

    private val _state = MutableStateFlow(loadState())
    val state: StateFlow<AppState> = _state.asStateFlow()

    private val _history = MutableStateFlow(loadHistory())
    /** Ringing outcomes, newest first (Phase 3 alarm history). */
    val history: StateFlow<List<AlarmEvent>> = _history.asStateFlow()

    private fun loadHistory(): List<AlarmEvent> = runCatching {
        prefs.getString(KEY_HISTORY, null)
            ?.let { gson.fromJson(it, Array<AlarmEvent>::class.java)?.toList() }
            ?: emptyList()
    }.getOrDefault(emptyList()).sortedByDescending { it.at }.take(AlarmHistory.MAX_EVENTS)

    private fun appendHistory(event: AlarmEvent) {
        val next = AlarmHistory.prepend(_history.value, event)
        _history.value = next
        prefs.edit().putString(KEY_HISTORY, gson.toJson(next)).apply()
    }

    private val _unlockEvents = MutableSharedFlow<List<String>>(extraBufferCapacity = 4)
    val unlockEvents: SharedFlow<List<String>> = _unlockEvents.asSharedFlow()

    private fun loadState(): AppState {
        val alarmsRes = BackupPolicy.resolve(
            primaryJson = prefs.getString(KEY_ALARMS, null),
            backupJson = prefs.getString(KEY_ALARMS_BACKUP, null),
            treatEmptyAsLoss = true,
            parse = { json -> gson.fromJson(json, Array<Alarm>::class.java)?.toList() },
            isEmpty = { it.isEmpty() },
            repair = { StoreSchema.normaliseAlarms(it) }
        )
        val settingsRes = BackupPolicy.resolve(
            primaryJson = prefs.getString(KEY_SETTINGS, null),
            backupJson = prefs.getString(KEY_SETTINGS_BACKUP, null),
            treatEmptyAsLoss = false,
            parse = { gson.fromJson(it, AppSettings::class.java) },
            isEmpty = { false },
            repair = { StoreSchema.normaliseSettings(it) }
        )
        val progressRes = BackupPolicy.resolve(
            primaryJson = prefs.getString(KEY_PROGRESS, null),
            backupJson = prefs.getString(KEY_PROGRESS_BACKUP, null),
            treatEmptyAsLoss = false,
            parse = { gson.fromJson(it, ProgressData::class.java) },
            isEmpty = { false },
            repair = { StoreSchema.normaliseProgress(it) }
        )

        val profilesRes = BackupPolicy.resolve(
            primaryJson = prefs.getString(KEY_PROFILES, null),
            backupJson = prefs.getString(KEY_PROFILES_BACKUP, null),
            treatEmptyAsLoss = false,
            parse = { json -> gson.fromJson(json, Array<RoutineProfile>::class.java)?.toList() },
            isEmpty = { false },
            repair = { StoreSchema.normaliseProfiles(it) }
        )

        val recovered = alarmsRes.recoveredFromBackup || settingsRes.recoveredFromBackup ||
            progressRes.recoveredFromBackup || profilesRes.recoveredFromBackup
        val loaded = AppState(
            alarms = alarmsRes.value ?: emptyList(),
            settings = settingsRes.value ?: AppSettings(),
            progress = progressRes.value ?: ProgressData(),
            profiles = StoreSchema.normaliseProfiles(profilesRes.value ?: emptyList())
        )
        // Schema migration (Phase 2): legacy installs have no version stamp (schema 0).
        // Run the migration chain once, then persist so the migrated form is what stays on disk.
        val storedVersion = prefs.getInt(KEY_SCHEMA_VERSION, StoreSchema.LEGACY_SCHEMA)
        val needsMigration = storedVersion < StoreSchema.CURRENT_SCHEMA
        val state = if (needsMigration) {
            StoreSchema.migrate(storedVersion, loaded.alarms, loaded.settings, loaded.progress, loaded.profiles)
        } else loaded
        if (recovered || needsMigration) {
            // A value was rescued from a backup, or the model was migrated: immediately persist
            // the snapshot so a crash before the next persist cannot resurrect the old form.
            persist(state)
            Log.w(TAG, "state recovered from last-good backups / migrated (stored schema $storedVersion)")
        }
        _recoveredFromBackup = recovered
        return state
    }

    /** True (once) when the last load() found corruption and restored from a last-good backup. */
    fun consumeRecoveredFromBackup(): Boolean {
        val value = _recoveredFromBackup
        _recoveredFromBackup = false
        return value
    }

    private fun persist(state: AppState) {
        // Backup-first: move the current last-good value aside before writing the new one, so a
        // crash mid-write leaves either old or new data, never a truncated hybrid. A previous
        // value that does not parse must never be promoted over the healthy backup (audit A2):
        // otherwise one corrupt load would poison the backup copy too.
        val prevAlarms = prefs.getString(KEY_ALARMS, null)
        val prevSettings = prefs.getString(KEY_SETTINGS, null)
        val prevProgress = prefs.getString(KEY_PROGRESS, null)
        val prevProfiles = prefs.getString(KEY_PROFILES, null)
        val editor = prefs.edit()
            .putString(KEY_ALARMS, gson.toJson(state.alarms))
            .putString(KEY_SETTINGS, gson.toJson(state.settings))
            .putString(KEY_PROGRESS, gson.toJson(state.progress))
            .putString(KEY_PROFILES, gson.toJson(state.profiles))
            .putInt(KEY_SCHEMA_VERSION, StoreSchema.CURRENT_SCHEMA)
        if (prevProfiles != null && parsesAs(prevProfiles, Array<RoutineProfile>::class.java)) {
            editor.putString(KEY_PROFILES_BACKUP, prevProfiles)
        }
        if (prevAlarms != null && parsesAs(prevAlarms, Array<Alarm>::class.java)) {
            editor.putString(KEY_ALARMS_BACKUP, prevAlarms)
        }
        if (prevSettings != null && parsesAs(prevSettings, AppSettings::class.java)) {
            editor.putString(KEY_SETTINGS_BACKUP, prevSettings)
        }
        if (progressValidForBackup(state.progress) && prevProgress != null &&
            parsesAs(prevProgress, ProgressData::class.java)
        ) {
            editor.putString(KEY_PROGRESS_BACKUP, prevProgress)
        }
        editor.apply()
    }

    /** True when [json] decodes to [type] without throwing — the gate for backup promotion. */
    private fun <T> parsesAs(json: String, type: Class<T>): Boolean = runCatching {
        gson.fromJson(json, type) != null
    }.getOrDefault(false)

    /** Never promote a value over a backup when it holds nothing — the backup may be richer. */
    private fun progressValidForBackup(progress: ProgressData): Boolean =
        progress.stats.isNotEmpty() || progress.points > 0 || progress.unlocked.isNotEmpty()

    private fun update(transform: (AppState) -> AppState) {
        val next = transform(_state.value)
        _state.value = next
        persist(next)
    }

    fun getAlarm(id: Int): Alarm? = _state.value.alarms.firstOrNull { it.id == id }

    /** Fresh identity that is never reused even when a deleted alarm's numeric id is recycled. */
    private fun newAlarmUid(): String = java.util.UUID.randomUUID().toString()

    /** Adds (id == 0) or updates an alarm and evaluates achievements that depend on setting habits. */
    fun saveAlarm(alarm: Alarm): Alarm {
        val current = _state.value
        val isNew = alarm.id == 0
        val saved = if (isNew) {
            val nextId = (current.alarms.maxOfOrNull { it.id } ?: 0) + 1
            alarm.copy(id = nextId, createdAt = System.currentTimeMillis(), uid = newAlarmUid())
        } else if (alarm.uid.isBlank()) {
            alarm.copy(uid = current.alarms.firstOrNull { it.id == alarm.id }?.uid ?: newAlarmUid())
        } else alarm

        // Night Owl (Phase 2): counted in recordSuccess() when an alarm is actually solved
        // between 00:00–04:59 — merely creating a late-night alarm no longer earns it.
        val progress = awardNewAchievements(current.progress, System.currentTimeMillis()).first

        val alarms = if (isNew) current.alarms + saved
        else current.alarms.map { if (it.id == saved.id) saved else it }
        update { it.copy(alarms = alarms, progress = progress) }
        return saved
    }

    fun updateAlarm(alarm: Alarm) {
        update { st ->
            st.copy(alarms = st.alarms.map { existing ->
                if (existing.id == alarm.id) {
                    alarm.copy(uid = alarm.uid.ifBlank { existing.uid.ifBlank { newAlarmUid() } })
                } else existing
            })
        }
    }

    fun setAlarmEnabled(id: Int, enabled: Boolean): Alarm? {
        val alarm = getAlarm(id) ?: return null
        val updated = alarm.copy(enabled = enabled, skipNext = false)
        updateAlarm(updated)
        return updated
    }

    fun deleteAlarm(id: Int) {
        update { st -> st.copy(alarms = st.alarms.filterNot { it.id == id }) }
        if (_state.value.alarms.isEmpty()) {
            // The user deliberately removed the last alarm: mirror the empty list into the backup
            // so the load-time "empty = data loss" rule cannot resurrect deleted alarms on the
            // next launch (the backup must never outrank an intentional clear).
            prefs.edit().putString(KEY_ALARMS_BACKUP, gson.toJson(emptyList<Alarm>())).apply()
        }
    }

    fun updateSettings(settings: AppSettings) {
        update { it.copy(settings = settings) }
    }

    fun recordAlarmFired(alarmId: Int, now: Long = System.currentTimeMillis()) {
        val state = _state.value
        if (state.alarms.none { it.id == alarmId }) return
        appendHistory(
            AlarmEvent(
                type = AlarmEventType.FIRED,
                alarmId = alarmId,
                label = state.alarms.first { it.id == alarmId }.label,
                at = now
            )
        )
        val key = TimeUtils.dateKey(now)
        val stat = state.progress.stats[key] ?: DailyStat(key)
        val updatedStat = stat.copy(fired = stat.fired + 1)
        val progress = state.progress.copy(stats = state.progress.stats + (key to updatedStat))
        update { it.copy(progress = progress) }
    }

    fun recordSnooze(alarm: Alarm, now: Long = System.currentTimeMillis()) {
        appendHistory(AlarmEvent(type = AlarmEventType.SNOOZED, alarmId = alarm.id, label = alarm.label, at = now))
        val key = TimeUtils.dateKey(now)
        val stat = _state.value.progress.stats[key] ?: DailyStat(key)
        val updatedStat = stat.copy(snoozes = stat.snoozes + 1, snoozedOnDay = true)
        val progress = _state.value.progress.copy(stats = _state.value.progress.stats + (key to updatedStat))
        // Phase 3 advanced snooze: count this snooze against the alarm's per-occurrence limit.
        update { st ->
            st.copy(
                progress = progress,
                alarms = st.alarms.map {
                    if (it.id == alarm.id) it.copy(snoozeCount = (it.snoozeCount + 1).coerceAtMost(20)) else it
                }
            )
        }
    }

    /** Creates a routine profile and returns it (Phase 3). */
    fun addProfile(name: String): RoutineProfile {
        val profile = RoutineProfile(
            id = java.util.UUID.randomUUID().toString(),
            name = name.trim().take(30).ifBlank { "ملف روتين" },
            createdAt = System.currentTimeMillis()
        )
        update { it.copy(profiles = StoreSchema.normaliseProfiles(it.profiles + profile)) }
        return profile
    }

    /** Deletes a non-default profile; its alarms fall back to the default profile. */
    fun deleteProfile(profileId: String) {
        if (profileId == RoutineProfile.DEFAULT_ID) return
        update { st ->
            val settings = if (st.settings.activeProfileId == profileId) {
                st.settings.copy(activeProfileId = RoutineProfile.DEFAULT_ID)
            } else st.settings
            st.copy(
                settings = settings,
                profiles = StoreSchema.normaliseProfiles(st.profiles.filterNot { it.id == profileId }),
                alarms = st.alarms.map {
                    if (it.profileId == profileId) it.copy(profileId = "") else it
                }
            )
        }
    }

    /** Records a solved challenge and returns points earned plus any newly unlocked achievements. */
    fun recordSuccess(
        alarm: Alarm,
        solveMs: Long,
        steps: Int = 0,
        isSnoozeSession: Boolean = false,
        now: Long = System.currentTimeMillis()
    ): SuccessResult {
        val state = _state.value
        val key = TimeUtils.dateKey(now)
        val hour = TimeUtils.nowHour(now)
        val stat = state.progress.stats[key] ?: DailyStat(key)
        val fast = solveMs in 1..ProgressCalculator.FAST_SOLVE_MS
        val safeSteps = steps.coerceAtLeast(0)

        val updatedStat = stat.copy(
            successes = stat.successes + 1,
            snoozes = stat.snoozes,
            steps = stat.steps + safeSteps,
            totalSolveMs = stat.totalSolveMs + solveMs.coerceAtLeast(0L),
            fastSolves = stat.fastSolves + if (fast) 1 else 0,
            noSnoozeSuccesses = stat.noSnoozeSuccesses + if (!isSnoozeSession) 1 else 0,
            earlyBird = stat.earlyBird + if (hour < 6) 1 else 0
        )
        var stats = state.progress.stats + (key to updatedStat)

        var pointsEarned = 10
        if (fast) pointsEarned += 5
        if (!isSnoozeSession) pointsEarned += 1
        if (safeSteps > 0) pointsEarned += min(5, safeSteps / 10)

        var progress = state.progress.copy(
            stats = stats,
            points = state.progress.points + pointsEarned,
            // A plain (challenge-free) alarm is not a challenge type tried.
            completedChallengeTypes = if (alarm.challengeType == ChallengeType.NO_CHALLENGE) {
                state.progress.completedChallengeTypes
            } else state.progress.completedChallengeTypes + alarm.challengeType.name,
            // Night Owl: a real wake-up completed in the 00:00–04:59 window (Phase 2 fix).
            lateNightSets = state.progress.lateNightSets + if (hour in 0..4) 1 else 0,
            fastestSolveMs = if (state.progress.fastestSolveMs == 0L) solveMs.coerceAtLeast(1L)
            else min(state.progress.fastestSolveMs, solveMs.coerceAtLeast(1L))
        )

        val todaySummary = ProgressCalculator.evaluate(progress, key)
        progress = progress.copy(
            bestStreak = max(progress.bestStreak, todaySummary.currentStreak),
            bestNoSnoozeStreak = max(progress.bestNoSnoozeStreak, ProgressCalculator.computeBestNoSnoozeStreak(stats))
        )

        val (withAchievements, unlocked) = awardNewAchievements(progress, now)
        pointsEarned += unlocked.size * 20
        progress = withAchievements
        update { it.copy(progress = progress) }
        appendHistory(
            AlarmEvent(
                type = AlarmEventType.SOLVED,
                alarmId = alarm.id,
                label = alarm.label,
                at = now,
                solveMs = solveMs.coerceAtLeast(0L)
            )
        )

        if (unlocked.isNotEmpty()) _unlockEvents.tryEmit(unlocked)
        return SuccessResult(pointsEarned = pointsEarned, unlockedIds = unlocked, totalPoints = progress.points)
    }

    /** Returns updated progress and ids newly unlocked; +20 points each. */
    private fun awardNewAchievements(progress: ProgressData, now: Long): Pair<ProgressData, List<String>> {
        val summary = ProgressCalculator.evaluate(progress)
        val newly = mutableListOf<String>()
        var unlocked = progress.unlocked
        var points = progress.points
        for (def in Achievements.all) {
            if (unlocked.containsKey(def.id)) continue
            val value = ProgressCalculator.achievementProgress(def, progress.copy(points = points), summary)
            if (value >= def.target) {
                unlocked = unlocked + (def.id to now)
                points += 20
                newly += def.id
            }
        }
        return progress.copy(unlocked = unlocked, points = points) to newly
    }

    fun clearStatistics() {
        _history.value = emptyList()
        prefs.edit().remove(KEY_HISTORY).apply()
        update { it.copy(progress = ProgressData()) }
    }

    /**
     * Called by [com.magd.malarm.alarm.AlarmRingService] when it cannot start ringing (audit A1).
     * Persists a flag the UI reads on next resume to explain the missed ring instead of failing
     * silently; also exposed for the ringtone fallback notice (audit A6).
     */
    fun markRingStartFailed() {
        prefs.edit().putBoolean(KEY_RING_START_FAILED, true).apply()
    }

    /** True once when a ring start failed; consumed by the UI banner and cleared on read. */
    fun consumeRingStartFailed(): Boolean {
        val flagged = prefs.getBoolean(KEY_RING_START_FAILED, false)
        if (flagged) prefs.edit().remove(KEY_RING_START_FAILED).apply()
        return flagged
    }

    /**
     * Records that the custom ringtone of an alarm failed and the default alarm tone was played
     * instead (audit A6). Persisted so a notice survives process death and is shown once.
     */
    fun markRingtoneFallback(alarmLabel: String) {
        prefs.edit().putString(KEY_RINGTONE_FALLBACK, alarmLabel.take(60)).apply()
    }

    fun consumeRingtoneFallback(): String? {
        val label = prefs.getString(KEY_RINGTONE_FALLBACK, null)
        if (label != null) prefs.edit().remove(KEY_RINGTONE_FALLBACK).apply()
        return label
    }

    /** Test/QA helper: replace state wholesale. */
    fun replaceStateForTest(state: AppState) {
        update { state }
    }

    /** Serialises the full state as a manual backup file (Phase 2 export). */
    fun exportStateJson(now: Long = System.currentTimeMillis()): String =
        BackupCodec.exportJson(_state.value, gson, now, _history.value)

    /**
     * Replaces the full state from a previously exported backup (Phase 2 import).
     * Returns false — leaving current data untouched — when the document is not a valid
     * MAlarm backup or targets a newer schema. The caller must reschedule all alarms
     * after a successful import (the repository stays scheduler-free by design).
     */
    fun importStateJson(json: String): Boolean {
        val result = BackupCodec.importJson(json, gson)
        if (result !is BackupCodec.ImportResult.Success) {
            Log.w(TAG, "import rejected: ${(result as BackupCodec.ImportResult.Failure).reason}")
            return false
        }
        update { result.state }
        if (result.state.alarms.isEmpty()) {
            // Deliberate import of an empty alarm list: mirror it into the last-good backup,
            // exactly like deleteAlarm() does for the last alarm. Otherwise the empty-means-loss
            // load rule would resurrect the pre-import alarms on the next launch (finding A1).
            prefs.edit().putString(KEY_ALARMS_BACKUP, gson.toJson(emptyList<Alarm>())).apply()
        }
        _history.value = result.history
        prefs.edit().putString(KEY_HISTORY, gson.toJson(result.history)).apply()
        return true
    }

    companion object {
        private const val TAG = "AlarmRepository"
        private const val PREFS = "malarm_store"
        private const val KEY_ALARMS = "alarms_v1"
        private const val KEY_SETTINGS = "settings_v1"
        private const val KEY_PROGRESS = "progress_v1"
        private const val KEY_ALARMS_BACKUP = "alarms_v1_lastgood"
        private const val KEY_SETTINGS_BACKUP = "settings_v1_lastgood"
        private const val KEY_PROGRESS_BACKUP = "progress_v1_lastgood"
        private const val KEY_RING_START_FAILED = "ring_start_failed_notice"
        private const val KEY_RINGTONE_FALLBACK = "ringtone_fallback_notice"
        private const val KEY_SCHEMA_VERSION = "schema_version"
        private const val KEY_HISTORY = "alarm_history_v1"
        private const val KEY_PROFILES = "profiles_v1"
        private const val KEY_PROFILES_BACKUP = "profiles_v1_lastgood"
    }
}
