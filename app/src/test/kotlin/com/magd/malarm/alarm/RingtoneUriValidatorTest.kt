package com.magd.malarm.alarm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unsupported-scheme rejection for user-picked ringtones (audit A6b). The readability check
 * needs a real ContentResolver and is verified on-device; the scheme decision is pure and
 * covered here against the raw URI string (android.net.Uri is not mocked on the JVM).
 */
class RingtoneUriValidatorTest {
    @Test
    fun contentFileAndAndroidResourceSchemesAreSupported() {
        assertFalse(RingtoneUriValidator.isSchemeUnsupported("content://media/external/audio/media/42"))
        assertFalse(RingtoneUriValidator.isSchemeUnsupported("file:///storage/emulated/0/tone.mp3"))
        assertFalse(RingtoneUriValidator.isSchemeUnsupported("android.resource://com.magd.malarm/raw/tone"))
    }

    @Test
    fun httpHttpsAndSchemelessUrisAreRejected() {
        assertTrue(RingtoneUriValidator.isSchemeUnsupported("https://example.com/tone.mp3"))
        assertTrue(RingtoneUriValidator.isSchemeUnsupported("http://example.com/tone.mp3"))
        // Schemeless garbage would crash a background service at ring time.
        assertTrue(RingtoneUriValidator.isSchemeUnsupported("just some text"))
        assertTrue(RingtoneUriValidator.isSchemeUnsupported(""))
        // A colon alone or a bare scheme with nothing after it is not a usable URI either.
        assertTrue(RingtoneUriValidator.isSchemeUnsupported(":"))
        assertTrue(RingtoneUriValidator.isSchemeUnsupported("content"))
    }

    @Test
    fun schemeCaseInsensitivity() {
        assertFalse(RingtoneUriValidator.isSchemeUnsupported("CONTENT://media/42"))
        assertTrue(RingtoneUriValidator.isSchemeUnsupported("HTTPS://example.com/tone.mp3"))
    }
}
