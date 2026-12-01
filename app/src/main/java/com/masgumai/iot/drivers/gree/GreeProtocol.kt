package com.masgumai.iot.drivers.gree

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.charset.StandardCharsets
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Versi protokol enkripsi AC Gree lokal (port UDP 7000):
 * - V1: AES-128-ECB (kunci umum "a3K8Bx%2r8Y7#xDh")
 * - V2: AES-128-GCM (referensi greeclimate >= 2.1.0 & homebridge-gree-airconditioner)
 */
enum class GreeProtocolVersion(
    val id: String,
    val displayLabel: String
) {
    V1("v1-ecb", "V1 (AES-128-ECB)"),
    V2("v2-gcm", "V2 (AES-128-GCM)");

    companion object {
        fun fromMetadata(value: String?): GreeProtocolVersion? = when (value?.lowercase()?.trim()) {
            "v1", "v1-ecb" -> V1
            "v2", "v2-gcm" -> V2
            else -> null
        }
    }
}

/**
 * Pilihan mode protokol pada pengaturan "Lanjutan" di detail perangkat AC Gree.
 */
enum class GreeProtocolMode(
    val id: String,
    val labelId: String
) {
    AUTO("auto", "Auto"),
    V1("v1", "V1"),
    V2("v2", "V2");

    companion object {
        fun fromId(value: String?): GreeProtocolMode = when (value?.lowercase()?.trim()) {
            "v1", "v1-ecb" -> V1
            "v2", "v2-gcm" -> V2
            else -> AUTO
        }
    }
}

/**
 * Hasil enkripsi paket Gree: V1 hanya menghasilkan [pack],
 * sedangkan V2 (AES-GCM) memisahkan ciphertext ([pack]) dan tag autentikasi ([tag]).
 */
data class GreeEncryptedPayload(
    val pack: String,
    val tag: String? = null
)

/**
 * Abstraksi protokol enkripsi Gree agar varian V1 (AES-ECB) dan V2 (AES-GCM)
 * dapat dipakai secara polimorfik oleh GreeDriver tanpa duplikasi alur kontrol.
 */
interface GreeProtocol {
    val version: GreeProtocolVersion
    val protocolVersion: String get() = version.id

    fun encryptGenericPacket(plainJson: String): GreeEncryptedPayload
    fun decryptGenericPacket(pack: String, tag: String? = null): String
    fun encryptWithKeyPacket(plainJson: String, key: String): GreeEncryptedPayload
    fun decryptWithKeyPacket(pack: String, key: String, tag: String? = null): String
}

/**
 * Dekoder Base64 toleran untuk modul WiFi Gree.
 * Sebagian firmware Gree mengirim string Base64 dengan spasi/baris baru,
 * padding `=` yang kurang/berlebih, atau bit padding akhir tidak kanonik.
 */
object GreeBase64 {
    private val decodeTable = IntArray(256) { -1 }.apply {
        for (c in 'A'..'Z') this[c.code] = c - 'A'
        for (c in 'a'..'z') this[c.code] = c - 'a' + 26
        for (c in '0'..'9') this[c.code] = c - '0' + 52
        this['+'.code] = 62
        this['-'.code] = 62 // URL-safe alias
        this['/'.code] = 63
        this['_'.code] = 63 // URL-safe alias
    }

    fun decodeLenient(input: String): ByteArray {
        val cleaned = input
            .filterNot { it.isWhitespace() }
            .trimEnd('=')

        if (cleaned.isEmpty()) return ByteArray(0)

        val n = cleaned.length
        val rem = n % 4
        require(rem != 1) { "Panjang Base64 tidak valid: $n karakter." }

        val fullQuartets = n / 4
        val outLen = fullQuartets * 3 + when (rem) {
            2 -> 1
            3 -> 2
            else -> 0
        }
        val out = ByteArray(outLen)
        var inIdx = 0
        var outIdx = 0

        for (q in 0 until fullQuartets) {
            val v0 = decodeChar(cleaned[inIdx++])
            val v1 = decodeChar(cleaned[inIdx++])
            val v2 = decodeChar(cleaned[inIdx++])
            val v3 = decodeChar(cleaned[inIdx++])
            val block = (v0 shl 18) or (v1 shl 12) or (v2 shl 6) or v3
            out[outIdx++] = ((block ushr 16) and 0xFF).toByte()
            out[outIdx++] = ((block ushr 8) and 0xFF).toByte()
            out[outIdx++] = (block and 0xFF).toByte()
        }

        when (rem) {
            2 -> {
                val v0 = decodeChar(cleaned[inIdx++])
                val v1 = decodeChar(cleaned[inIdx])
                // Abaikan bit padding rendah non-kanonik pada kuartet akhir
                out[outIdx] = (((v0 shl 2) or (v1 ushr 4)) and 0xFF).toByte()
            }
            3 -> {
                val v0 = decodeChar(cleaned[inIdx++])
                val v1 = decodeChar(cleaned[inIdx++])
                val v2 = decodeChar(cleaned[inIdx])
                out[outIdx++] = (((v0 shl 2) or (v1 ushr 4)) and 0xFF).toByte()
                // Abaikan 2 bit padding rendah non-kanonik
                out[outIdx] = (((v1 shl 4) or (v2 ushr 2)) and 0xFF).toByte()
            }
        }

        return out
    }

    fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    private fun decodeChar(ch: Char): Int {
        val code = ch.code
        if (code >= 256) throw IllegalArgumentException("Karakter Base64 tidak valid: '$ch'")
        val mapped = decodeTable[code]
        if (mapped < 0) throw IllegalArgumentException("Karakter Base64 tidak valid: '$ch'")
        return mapped
    }
}

internal fun normalizeGreeAesKey(key: String): ByteArray {
    val raw = key.toByteArray(StandardCharsets.UTF_8)
    return when {
        raw.size == 16 -> raw
        raw.size > 16 -> raw.copyOf(16)
        else -> raw + ByteArray(16 - raw.size)
    }
}

@Singleton
class GreeProtocolV1 @Inject constructor() : GreeProtocol {
    override val version: GreeProtocolVersion = GreeProtocolVersion.V1

    companion object {
        const val GENERIC_KEY = "a3K8Bx%2r8Y7#xDh"
        private const val TRANSFORMATION = "AES/ECB/PKCS5Padding"
    }

    override fun encryptGenericPacket(plainJson: String): GreeEncryptedPayload =
        GreeEncryptedPayload(pack = encryptGeneric(plainJson), tag = null)

    override fun decryptGenericPacket(pack: String, tag: String?): String =
        decryptGeneric(pack)

    override fun encryptWithKeyPacket(plainJson: String, key: String): GreeEncryptedPayload =
        GreeEncryptedPayload(pack = encryptWithKey(plainJson, key), tag = null)

    override fun decryptWithKeyPacket(pack: String, key: String, tag: String?): String =
        decryptWithKey(pack, key)

    fun encryptGeneric(plainJson: String): String =
        encryptWithKey(plainJson, GENERIC_KEY)

    fun decryptGeneric(base64Cipher: String): String =
        decryptWithKey(base64Cipher, GENERIC_KEY)

    fun encryptWithKey(plainJson: String, key: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val keySpec = SecretKeySpec(normalizeGreeAesKey(key), "AES")
        cipher.init(Cipher.ENCRYPT_MODE, keySpec)
        val encrypted = cipher.doFinal(plainJson.toByteArray(StandardCharsets.UTF_8))
        return GreeBase64.encode(encrypted)
    }

    fun decryptWithKey(base64Cipher: String, key: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val keySpec = SecretKeySpec(normalizeGreeAesKey(key), "AES")
        cipher.init(Cipher.DECRYPT_MODE, keySpec)
        val decoded = GreeBase64.decodeLenient(base64Cipher)
        val decrypted = cipher.doFinal(decoded)
        return String(decrypted, StandardCharsets.UTF_8)
    }
}

/**
 * Implementasi protokol AC Gree V2 menggunakan AES-128-GCM.
 *
 * Sumber spesifikasi & konstanta V2:
 * - Library Python `greeclimate` versi 2.1.0+ (`greeclimate/cipher.py` — `CipherV2`)
 * - `homebridge-gree-airconditioner` (dukungan enkripsi GCM V2 dengan `pack` + `tag` terpisah)
 *
 * Bentuk paket V2:
 * - Kunci umum: `"{yxAHAY_Lm6pbC/<"`
 * - Nonce tetap 12 byte: `[0x54, 0x40, 0x78, 0x44, 0x49, 0x67, 0x5a, 0x51, 0x6c, 0x5e, 0x63, 0x13]`
 * - AAD: `"qualcomm-test"`
 * - Payload luar menyertakan `"pack"` (Base64 ciphertext tanpa tag) dan `"tag"` (Base64 GCM tag 16 byte).
 */
@Singleton
class GreeProtocolV2 @Inject constructor() : GreeProtocol {
    override val version: GreeProtocolVersion = GreeProtocolVersion.V2

    companion object {
        const val GENERIC_KEY = "{yxAHAY_Lm6pbC/<"
        val GCM_NONCE: ByteArray = byteArrayOf(
            0x54, 0x40, 0x78, 0x44,
            0x49, 0x67, 0x5a, 0x51,
            0x6c, 0x5e, 0x63, 0x13
        )
        const val GCM_AAD_TEXT = "qualcomm-test"
        private val GCM_AAD_BYTES: ByteArray = GCM_AAD_TEXT.toByteArray(StandardCharsets.UTF_8)
        private const val GCM_TAG_BITS = 128
        private const val GCM_TAG_BYTES = 16
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }

    override fun encryptGenericPacket(plainJson: String): GreeEncryptedPayload =
        encryptWithKeyPacket(plainJson, GENERIC_KEY)

    override fun decryptGenericPacket(pack: String, tag: String?): String =
        decryptWithKeyPacket(pack, GENERIC_KEY, tag)

    override fun encryptWithKeyPacket(plainJson: String, key: String): GreeEncryptedPayload {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val keySpec = SecretKeySpec(normalizeGreeAesKey(key), "AES")
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, GCM_NONCE))
        cipher.updateAAD(GCM_AAD_BYTES)
        val combined = cipher.doFinal(plainJson.toByteArray(StandardCharsets.UTF_8))
        require(combined.size >= GCM_TAG_BYTES) { "Keluaran AES-GCM tidak valid." }

        val cipherBytes = combined.copyOfRange(0, combined.size - GCM_TAG_BYTES)
        val tagBytes = combined.copyOfRange(combined.size - GCM_TAG_BYTES, combined.size)
        return GreeEncryptedPayload(
            pack = GreeBase64.encode(cipherBytes),
            tag = GreeBase64.encode(tagBytes)
        )
    }

    override fun decryptWithKeyPacket(pack: String, key: String, tag: String?): String {
        val tagText = tag?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Paket Gree V2 memerlukan field 'tag' AES-GCM.")
        val cipherBytes = GreeBase64.decodeLenient(pack)
        val tagBytes = GreeBase64.decodeLenient(tagText)
        require(tagBytes.size == GCM_TAG_BYTES) {
            "Panjang tag AES-GCM harus $GCM_TAG_BYTES byte (diterima ${tagBytes.size})."
        }

        val combined = ByteArray(cipherBytes.size + tagBytes.size)
        System.arraycopy(cipherBytes, 0, combined, 0, cipherBytes.size)
        System.arraycopy(tagBytes, 0, combined, cipherBytes.size, tagBytes.size)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        val keySpec = SecretKeySpec(normalizeGreeAesKey(key), "AES")
        cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, GCM_NONCE))
        cipher.updateAAD(GCM_AAD_BYTES)
        val plainBytes = cipher.doFinal(combined)
        return String(plainBytes, StandardCharsets.UTF_8)
    }
}

sealed class GreeScanDecodeResult {
    data class Success(
        val version: GreeProtocolVersion,
        val mac: String,
        val cid: String,
        val name: String,
        val brand: String,
        val model: String,
        val firmwareVer: String?,
        val decryptedJson: JsonObject
    ) : GreeScanDecodeResult()

    data class DecryptionFailed(
        val hasTag: Boolean,
        val cid: String?,
        val envelopeKeys: List<String>,
        val errorSummary: String
    ) : GreeScanDecodeResult()

    data object NotGreePacket : GreeScanDecodeResult()
}

data class GreePackDecodeResult(
    val version: GreeProtocolVersion,
    val payload: JsonObject
)

/**
 * Pembentuk & dekoder pesan Gree V1/V2 berbasis `kotlinx.serialization.json`
 * sesuai format `greeclimate` (v2.1.0+) dan `homebridge-gree-airconditioner`.
 */
object GreeProtocolCodec {
    const val SCAN_REQUEST_JSON = """{"t":"scan"}"""

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun normalizeMac(mac: String): String =
        mac.trim().lowercase().replace(":", "").replace("-", "")

    fun protocolFor(
        version: GreeProtocolVersion,
        v1: GreeProtocolV1,
        v2: GreeProtocolV2
    ): GreeProtocol = when (version) {
        GreeProtocolVersion.V1 -> v1
        GreeProtocolVersion.V2 -> v2
    }

    fun candidateVersions(
        hasTag: Boolean,
        mode: GreeProtocolMode,
        hintedVersion: GreeProtocolVersion? = null
    ): List<GreeProtocolVersion> = when (mode) {
        GreeProtocolMode.V1 -> listOf(GreeProtocolVersion.V1)
        GreeProtocolMode.V2 -> listOf(GreeProtocolVersion.V2)
        GreeProtocolMode.AUTO -> when {
            // Sesuai greeclimate >= 2.1.0: respons dengan field "tag" menandakan V2 (AES-GCM)
            hasTag -> listOf(GreeProtocolVersion.V2, GreeProtocolVersion.V1)
            hintedVersion == GreeProtocolVersion.V2 -> listOf(GreeProtocolVersion.V2, GreeProtocolVersion.V1)
            // Tanpa "tag": coba V1 dahulu; jika dekripsi V1 gagal, coba V2 sebagai fallback
            else -> listOf(GreeProtocolVersion.V1, GreeProtocolVersion.V2)
        }
    }

    fun buildBindPackPlain(mac: String): String = buildJsonObject {
        put("mac", JsonPrimitive(mac))
        put("t", JsonPrimitive("bind"))
        put("uid", JsonPrimitive(0))
    }.toString()

    fun buildStatusPackPlain(mac: String, cols: List<String>): String = buildJsonObject {
        put("cols", buildJsonArray { cols.forEach { add(JsonPrimitive(it)) } })
        put("mac", JsonPrimitive(mac))
        put("t", JsonPrimitive("status"))
    }.toString()

    fun buildCommandPackPlain(opts: List<String>, params: List<Int>): String = buildJsonObject {
        put("opt", buildJsonArray { opts.forEach { add(JsonPrimitive(it)) } })
        put("p", buildJsonArray { params.forEach { add(JsonPrimitive(it)) } })
        put("t", JsonPrimitive("cmd"))
    }.toString()

    fun buildPackEnvelopeJson(
        cid: String = "app",
        i: Int,
        tcid: String,
        encrypted: GreeEncryptedPayload
    ): String = buildJsonObject {
        put("cid", JsonPrimitive(cid))
        put("i", JsonPrimitive(i))
        put("t", JsonPrimitive("pack"))
        put("uid", JsonPrimitive(0))
        put("tcid", JsonPrimitive(tcid))
        put("pack", JsonPrimitive(encrypted.pack))
        if (!encrypted.tag.isNullOrBlank()) {
            put("tag", JsonPrimitive(encrypted.tag))
        }
    }.toString()

    fun buildBindMessageJson(mac: String, protocol: GreeProtocol): String {
        val plain = buildBindPackPlain(mac)
        val encrypted = protocol.encryptGenericPacket(plain)
        // Format greeclimate / homebridge-gree-airconditioner: i=1 saat memakai kunci umum (bind)
        return buildPackEnvelopeJson(
            cid = "app",
            i = 1,
            tcid = mac,
            encrypted = encrypted
        )
    }

    fun buildStatusMessageJson(
        mac: String,
        key: String,
        cols: List<String>,
        protocol: GreeProtocol
    ): String {
        val plain = buildStatusPackPlain(mac, cols)
        val encrypted = protocol.encryptWithKeyPacket(plain, key)
        // i=0 saat memakai kunci perangkat hasil bind
        return buildPackEnvelopeJson(
            cid = "app",
            i = 0,
            tcid = mac,
            encrypted = encrypted
        )
    }

    fun buildCommandMessageJson(
        mac: String,
        key: String,
        opts: List<String>,
        params: List<Int>,
        protocol: GreeProtocol
    ): String {
        val plain = buildCommandPackPlain(opts, params)
        val encrypted = protocol.encryptWithKeyPacket(plain, key)
        return buildPackEnvelopeJson(
            cid = "app",
            i = 0,
            tcid = mac,
            encrypted = encrypted
        )
    }

    fun decodeScanResponse(
        rawJson: String,
        mode: GreeProtocolMode = GreeProtocolMode.AUTO,
        v1: GreeProtocolV1 = GreeProtocolV1(),
        v2: GreeProtocolV2 = GreeProtocolV2()
    ): GreeScanDecodeResult {
        val envelope = runCatching {
            jsonParser.parseToJsonElement(rawJson).jsonObject
        }.getOrNull() ?: return GreeScanDecodeResult.NotGreePacket

        val pack = envelope["pack"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return GreeScanDecodeResult.NotGreePacket
        val tag = envelope["tag"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val hasTag = tag != null
        val outerCid = envelope["cid"]?.jsonPrimitive?.contentOrNull.orEmpty()

        val candidates = candidateVersions(hasTag = hasTag, mode = mode)
        var lastError = "Dekripsi gagal"

        for (ver in candidates) {
            val proto = protocolFor(ver, v1, v2)
            val decryptedObj = runCatching {
                val plain = proto.decryptGenericPacket(pack, tag)
                jsonParser.parseToJsonElement(plain).jsonObject
            }.onFailure { err ->
                lastError = err.message ?: err::class.simpleName.orEmpty()
            }.getOrNull() ?: continue

            val mac = decryptedObj["mac"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: outerCid.takeIf { it.isNotBlank() }
                ?: continue

            val rawName = decryptedObj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: "AC Gree"
            val brand = decryptedObj["brand"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: "Gree"
            val model = decryptedObj["model"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: "WiFi AC"
            val firmwareVer = decryptedObj["ver"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }

            return GreeScanDecodeResult.Success(
                version = ver,
                mac = mac,
                cid = outerCid.ifBlank { mac },
                name = rawName,
                brand = brand,
                model = model,
                firmwareVer = firmwareVer,
                decryptedJson = decryptedObj
            )
        }

        return GreeScanDecodeResult.DecryptionFailed(
            hasTag = hasTag,
            cid = outerCid.ifBlank { null },
            envelopeKeys = envelope.keys.sorted(),
            errorSummary = lastError
        )
    }

    fun decodePackResponse(
        rawJson: String,
        key: String?,
        isGeneric: Boolean,
        mode: GreeProtocolMode = GreeProtocolMode.AUTO,
        hintedVersion: GreeProtocolVersion? = null,
        v1: GreeProtocolV1 = GreeProtocolV1(),
        v2: GreeProtocolV2 = GreeProtocolV2()
    ): Result<GreePackDecodeResult> = runCatching {
        val envelope = jsonParser.parseToJsonElement(rawJson).jsonObject
        val pack = envelope["pack"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: error("Respons Gree tidak mengandung field 'pack'.")
        val tag = envelope["tag"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }

        val candidates = candidateVersions(
            hasTag = tag != null,
            mode = mode,
            hintedVersion = hintedVersion
        )

        var lastError: Throwable? = null
        for (ver in candidates) {
            val proto = protocolFor(ver, v1, v2)
            val attempt = runCatching {
                val plain = if (isGeneric) {
                    proto.decryptGenericPacket(pack, tag)
                } else {
                    val deviceKey = key?.takeIf { it.isNotBlank() }
                        ?: error("Kunci perangkat belum tersedia.")
                    proto.decryptWithKeyPacket(pack, deviceKey, tag)
                }
                val parsed = jsonParser.parseToJsonElement(plain).jsonObject
                GreePackDecodeResult(version = ver, payload = parsed)
            }
            if (attempt.isSuccess) return@runCatching attempt.getOrThrow()
            lastError = attempt.exceptionOrNull()
        }

        throw lastError ?: IllegalStateException("Gagal mendekripsi paket respons Gree.")
    }

    fun parseColsAndDat(payload: JsonObject): Map<String, Int> {
        val cols = (payload["cols"] as? JsonArray) ?: return emptyMap()
        val dat = (payload["dat"] as? JsonArray) ?: return emptyMap()
        val count = minOf(cols.size, dat.size)
        val map = LinkedHashMap<String, Int>(count)
        for (idx in 0 until count) {
            val colName = cols[idx].jsonPrimitive.contentOrNull ?: continue
            val value = dat[idx].jsonPrimitive.intOrNull ?: continue
            map[colName] = value
        }
        return map
    }
}
