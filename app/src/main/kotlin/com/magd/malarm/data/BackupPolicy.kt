package com.magd.malarm.data

/**
 * Pure decision logic for last-good backup resolution (audit A2), extracted so it runs in
 * plain JVM unit tests without an Android context. The repository supplies the JSON strings
 * and the parse/repair lambdas; this object decides which value wins.
 */
object BackupPolicy {

    data class Result<T>(val value: T?, val recoveredFromBackup: Boolean)

    /**
     * Resolves the effective value for one pref pair.
     *
     * Rules, in order:
     * 1. A primary that parses and passes [repair] wins — unless it decoded to "empty" while
     *    [treatEmptyAsLoss] is set and a backup exists (alarms suddenly vanishing is treated
     *    as data loss, never as the user's intent).
     * 2. Otherwise the backup wins when it parses ([recoveredFromBackup] = true when it
     *    actually carried data; an empty backup behind an empty primary reports false, since
     *    nothing was restored — that mirrors a deliberate "delete all" from deleteAlarm()).
     * 3. Otherwise the parsed primary is returned as-is (may be null → caller's default).
     *
     * Corruption therefore never silently overwrites data with an empty default.
     */
    fun <T> resolve(
        primaryJson: String?,
        backupJson: String?,
        treatEmptyAsLoss: Boolean,
        parse: (String) -> T?,
        isEmpty: (T) -> Boolean,
        repair: (T) -> T
    ): Result<T> {
        val parsed = primaryJson?.let { runCatching { parse(it) }.getOrNull() }
        val primaryWasCorrupt = parsed == null && primaryJson != null
        if (parsed != null) {
            val emptyLoss = treatEmptyAsLoss && isEmpty(parsed) && backupJson != null
            if (!emptyLoss) {
                return Result(runCatching { repair(parsed) }.getOrDefault(parsed), recoveredFromBackup = false)
            }
        }
        if (backupJson != null) {
            val fromBackup = runCatching { parse(backupJson) }.getOrNull()
            if (fromBackup != null) {
                val carriedData = primaryWasCorrupt || !isEmpty(fromBackup)
                return Result(runCatching { repair(fromBackup) }.getOrDefault(fromBackup), recoveredFromBackup = carriedData)
            }
        }
        return Result(parsed, recoveredFromBackup = false)
    }
}
