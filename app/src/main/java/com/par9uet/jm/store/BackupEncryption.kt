package com.par9uet.jm.store

import com.google.gson.JsonObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString

internal const val MIN_BACKUP_PASSWORD_LENGTH = 12

internal object BackupEncryption {
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val TAG_BITS = 128
    private const val KEY_BITS = 256
    private const val ITERATIONS = 1_300_000
    private val random = SecureRandom()
    private val associatedData = "jm-backup/v6".toByteArray(Charsets.UTF_8)

    fun encrypt(plaintext: ByteArray, password: String): JsonObject {
        require(password.length >= MIN_BACKUP_PASSWORD_LENGTH && password.isNotBlank()) {
            "请输入至少 $MIN_BACKUP_PASSWORD_LENGTH 个字符的备份密码"
        }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val ciphertext = cipher(Cipher.ENCRYPT_MODE, password, salt, nonce).doFinal(plaintext)
        return JsonObject().apply {
            addProperty("version", BACKUP_FORMAT_VERSION)
            addProperty("salt", salt.toByteString().base64())
            addProperty("nonce", nonce.toByteString().base64())
            addProperty("ciphertext", ciphertext.toByteString().base64())
        }
    }

    fun decrypt(envelope: JsonObject, password: String): ByteArray {
        val salt = envelope.decode("salt")
        val nonce = envelope.decode("nonce")
        val ciphertext = envelope.decode("ciphertext")
        require(salt.size == SALT_BYTES && nonce.size == NONCE_BYTES && ciphertext.size >= TAG_BITS / 8) {
            "备份文件格式无效"
        }
        return cipher(Cipher.DECRYPT_MODE, password, salt, nonce).doFinal(ciphertext)
    }

    private fun cipher(mode: Int, password: String, salt: ByteArray, nonce: ByteArray): Cipher {
        // ASCII input keeps Unicode passphrases portable across older Android providers.
        val passwordBytes = password.toByteArray(Charsets.UTF_8)
        val encoded = passwordBytes.toByteString().base64().toCharArray()
        passwordBytes.fill(0)
        val spec = PBEKeySpec(encoded, salt, ITERATIONS, KEY_BITS)
        encoded.fill('\u0000')
        val key = try {
            // The SHA-1 PBKDF2 factory is available on Android 5.
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
                updateAAD(associatedData)
            }
        } finally {
            key.fill(0)
        }
    }

    private fun JsonObject.decode(name: String): ByteArray =
        get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
            ?.asString?.decodeBase64()?.toByteArray()
            ?: error("备份文件缺少有效的 $name 字段")
}
