package com.magd.malarm.alarm

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns

/**
 * Pure decision logic for accepting a user-picked ringtone URI (audit A6b). Split from the
 * Compose screen so it is unit-testable. The Android-bound check itself
 * ([isReadable]) queries the ContentResolver but keeps no state.
 */
object RingtoneUriValidator {

    /** True when the URI scheme can never be persisted/read by a background service. */
    fun isSchemeUnsupported(uri: Uri): Boolean = isSchemeUnsupported(uri.toString())

    /**
     * String-level scheme check (kept separate from [Uri] so plain JVM unit tests can cover it
     * without the Android framework). Anything that is not a content/file/android.resource URI
     * would crash or silently fail when reopened at ring time.
     */
    fun isSchemeUnsupported(uriString: String): Boolean {
        val scheme = uriString.substringBefore(':', missingDelimiterValue = "").lowercase()
        if (scheme.isEmpty() || scheme == uriString.lowercase()) return true
        return scheme !in setOf("content", "file", "android.resource")
    }

    /**
     * Opens the URI through the resolver to prove it is readable now. A URI that cannot be
     * opened once will not magically open at 6 AM from a killed process.
     */
    fun isReadable(context: Context, uri: Uri): Boolean = runCatching {
        val descriptor = context.contentResolver.openAssetFileDescriptor(uri, "r")
        descriptor?.use { it.length >= 0L } ?: false
    }.getOrDefault(false)

    /** Best-effort display name; never throws, falls back to the last path segment. */
    fun queryDisplayName(context: Context, uri: Uri): String {
        var name: String? = null
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) name = cursor.getString(index)
                }
            }
        }
        return name?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "Audio"
    }
}
