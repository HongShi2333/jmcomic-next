package com.par9uet.jm.store

import com.google.gson.JsonParser
import com.par9uet.jm.data.models.ReadingPreferenceProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupManagerTest {
    private val backupManager = BackupManager()
    private val password = "测试用长口令 Example-42"

    @Test
    fun readingPreferenceCanBeBackedUpAndRestored() {
        val profile = ReadingPreferenceProfile(
            orderedTags = listOf("校园", "奇幻", "日常"),
            excludedTags = setOf("猎奇"),
            displayTagCount = 75,
        )
        val json = backupManager.createBackup(
            localSetting = null,
            aiChats = null,
            personas = null,
            readingPreference = profile,
            options = BackupContentOptions(
                includeLocalSetting = false,
                includeReadingPreference = true,
            ),
            password = password,
        )

        assertTrue(backupManager.requiresDecryption(json))
        assertFalse(json.contains("校园"))
        assertFalse(json.contains("passwordHash"))
        assertTrue(backupManager.parseBackup(json).isFailure)
        assertTrue(backupManager.parseBackup(json, "an incorrect password").isFailure)

        val backup = backupManager.parseBackup(json, password).getOrThrow()
        assertTrue(backup.meta.includeReadingPreference)
        assertEquals(profile, backupManager.extractReadingPreference(backup))

        val envelope = JsonParser.parseString(json).asJsonObject
        val ciphertext = envelope.get("ciphertext").asString
        val newFirstCharacter = if (ciphertext.first() == 'A') 'B' else 'A'
        envelope.addProperty("ciphertext", newFirstCharacter + ciphertext.drop(1))
        assertTrue(backupManager.parseBackup(envelope.toString(), password).isFailure)
    }

    @Test
    fun oldBackupWithoutReadingPreferenceRemainsCompatible() {
        val json = """
            {
              "meta": {
                "version": 4,
                "timestamp": 1,
                "protectionType": "none",
                "includeLocalSetting": false,
                "includeDownloadPath": false,
                "includeAiChats": false,
                "includePersonas": false,
                "includeComicCache": false,
                "comicCacheCount": 0
              },
              "data": {}
            }
        """.trimIndent()

        val backup = backupManager.parseBackup(json).getOrThrow()
        assertNotNull(backup.meta)
        assertFalse(backup.meta.includeReadingPreference)
        assertEquals(null, backupManager.extractReadingPreference(backup))
    }
}
