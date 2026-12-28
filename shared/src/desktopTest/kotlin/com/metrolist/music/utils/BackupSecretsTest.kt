package com.metrolist.music.utils

import androidx.datastore.preferences.core.PreferencesSerializer
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.metrolist.music.constants.InnerTubeCookieKey
import com.metrolist.music.constants.ProxyPasswordKey
import kotlinx.coroutines.runBlocking
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupSecretsTest {
    @Test
    fun aBackupKeepsSettingsButNoSecrets() = runBlocking {
        val setting = stringPreferencesKey("someSetting")
        val prefs = mutablePreferencesOf(
            InnerTubeCookieKey to "SAPISID=x", ProxyPasswordKey to "pw", setting to "kept",
        )
        val file = Buffer().also { PreferencesSerializer.writeTo(prefs, it) }.readByteArray()
        val backup = PreferencesSerializer.readFrom(Buffer().write(EncryptedPreferencesSerializer.backupBytes(file)))
        assertEquals("kept", backup[setting])
        assertNull(backup[InnerTubeCookieKey])
        assertNull(backup[ProxyPasswordKey])
    }
}
