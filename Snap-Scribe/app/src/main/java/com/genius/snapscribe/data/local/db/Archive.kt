package com.genius.snapscribe.data.local.db

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.json.Json

/** Versioned, authenticated OCR records. Never trust paths or media grants from a file. */
internal object Archive {
    const val limit = 16 * 1024 * 1024
    private val magic = "SNAP09".toByteArray()
    private val rng = SecureRandom()

    private fun cipher(password: CharArray, salt: ByteArray, iv: ByteArray, mode: Int): Cipher {
        require(password.size >= 12)
        val spec = PBEKeySpec(password, salt, 600_000, 256)
        val key = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            password.fill(' ')
        }
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            try { init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv)) }
            finally { key.fill(0) }
            updateAAD(magic)
        }
    }

    fun seal(rows: List<SnapEntity>, password: CharArray): ByteArray {
        val salt = ByteArray(16).also(rng::nextBytes)
        val iv = ByteArray(12).also(rng::nextBytes)
        val data = Json.encodeToString(rows.map { it.copy(imageUri = "", mediaStoreId = null, digest = null) }).toByteArray()
        require(data.size <= limit - 50)
        return magic + salt + iv + cipher(password, salt, iv, Cipher.ENCRYPT_MODE).doFinal(data)
    }

    fun open(bytes: ByteArray, password: CharArray): List<SnapEntity> {
        require(bytes.size in 50..limit && bytes.copyOfRange(0,6).contentEquals(magic))
        val plain = cipher(password, bytes.copyOfRange(6,22), bytes.copyOfRange(22,34),
            Cipher.DECRYPT_MODE).doFinal(bytes, 34, bytes.size - 34)
        val rows = Json.decodeFromString<List<SnapEntity>>(plain.decodeToString(throwOnInvalidSequence = true))
        val ids = hashSetOf<String>()
        return rows.map { row ->
            require(row.id.isNotBlank() && row.id.length <= 160 && ids.add(row.id))
            require(row.imageUri.isEmpty() && row.mediaStoreId == null && row.digest == null)
            require(row.capturedAtEpochMs in -62135596800000L..253402300799999L)
            require((row.amountRupiah ?: 0) >= 0)
            val snap = row.toDomain()
            require(snap.category.name == row.category && snap.source.name == row.source)
            require(Json.decodeFromString<List<String>>(row.fullTextJson).isNotEmpty())
            // Recreate actions from text instead of trusting imported action payloads.
            val parsed = com.genius.snapscribe.data.ocr.SmartClassifier().classify(
                snap.fullText, emptyList(), snap.image, snap.source)
            val entities = if (!snap.verified) parsed.entities else {
                val money = snap.amountRupiah?.let {
                    com.genius.snapscribe.domain.model.DetectedEntity(
                        com.genius.snapscribe.domain.model.EntityType.AMOUNT, com.genius.snapscribe.util.formatRupiah(it))
                }
                listOfNotNull(money) + parsed.entities.filterNot { it.type == com.genius.snapscribe.domain.model.EntityType.AMOUNT }
            }
            snap.copy(entities = entities, blocks = emptyList()).toEntity()
        }
    }
}
