package com.masgumai.iot.drivers.gree

import java.nio.charset.StandardCharsets
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Abstraksi protokol enkripsi Gree agar varian baru (misalnya GreeProtocolV2 dengan AES-GCM)
 * dapat ditambahkan tanpa mengubah logika inti GreeDriver.
 */
interface GreeProtocol {
    val protocolVersion: String
    fun encryptGeneric(plainJson: String): String
    fun decryptGeneric(base64Cipher: String): String
    fun encryptWithKey(plainJson: String, key: String): String
    fun decryptWithKey(base64Cipher: String, key: String): String
}

@Singleton
class GreeProtocolV1 @Inject constructor() : GreeProtocol {
    override val protocolVersion: String = "v1-ecb"

    private companion object {
        const val GENERIC_KEY = "a3K8Bx%2r8Y7#xDh"
        const val TRANSFORMATION = "AES/ECB/PKCS5Padding"
    }

    override fun encryptGeneric(plainJson: String): String =
        encryptWithKey(plainJson, GENERIC_KEY)

    override fun decryptGeneric(base64Cipher: String): String =
        decryptWithKey(base64Cipher, GENERIC_KEY)

    override fun encryptWithKey(plainJson: String, key: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val keySpec = SecretKeySpec(normalizeKey(key), "AES")
        cipher.init(Cipher.ENCRYPT_MODE, keySpec)
        val encrypted = cipher.doFinal(plainJson.toByteArray(StandardCharsets.UTF_8))
        return Base64.getEncoder().encodeToString(encrypted)
    }

    override fun decryptWithKey(base64Cipher: String, key: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val keySpec = SecretKeySpec(normalizeKey(key), "AES")
        cipher.init(Cipher.DECRYPT_MODE, keySpec)
        val decoded = Base64.getDecoder().decode(base64Cipher.trim())
        val decrypted = cipher.doFinal(decoded)
        return String(decrypted, StandardCharsets.UTF_8)
    }

    private fun normalizeKey(key: String): ByteArray {
        val raw = key.toByteArray(StandardCharsets.UTF_8)
        return when {
            raw.size == 16 -> raw
            raw.size > 16 -> raw.copyOf(16)
            else -> raw + ByteArray(16 - raw.size)
        }
    }
}
