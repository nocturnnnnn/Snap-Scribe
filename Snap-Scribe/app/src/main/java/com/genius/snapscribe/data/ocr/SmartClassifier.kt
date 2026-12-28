package com.genius.snapscribe.data.ocr

import com.genius.snapscribe.domain.model.DetectedEntity
import com.genius.snapscribe.domain.model.EntityType
import com.genius.snapscribe.domain.model.ImageSource
import com.genius.snapscribe.domain.model.OcrBlock
import com.genius.snapscribe.domain.model.Snap
import com.genius.snapscribe.domain.model.SnapCategory
import com.genius.snapscribe.domain.model.SnapSource
import com.genius.snapscribe.util.formatRupiah
import java.time.Instant
import java.util.UUID

private fun receiptTitle(lines: List<String>, amount: Long?): String {
    val merchant = lines.firstOrNull { it.length in 3..28 } ?: "Struk"
    return if (amount == null) merchant else "$merchant – ${formatRupiah(amount)}"
}

internal fun Snap.reviewedTitle(input: String, lines: List<String>, total: Long?): String {
    if (category != SnapCategory.RECEIPTS || input.trim() != title || amountRupiah == null ||
        title != receiptTitle(fullText, amountRupiah)) return input.trim()
    return receiptTitle(lines, total)
}

class SmartClassifier {

    fun classify(
        lines: List<String>,
        blocks: List<OcrBlock>,
        image: ImageSource,
        source: SnapSource,
        capturedAt: Instant = Instant.now(),
        id: String = "snap-${UUID.randomUUID()}",
        fallbackTitle: String = "Dokumen Terpindai",
    ): Snap {
        val fullJoined = lines.joinToString("\n")
        val lower = fullJoined.lowercase()

        val entities = mutableListOf<DetectedEntity>()
        var parsedAmountRupiah: Long? = null

        // 1. Extract Amounts (Rp / IDR)
        val amountText = lines.joinToString("\n") { normalizeRupiah(it) }
        val amountMatches = AMOUNT_REGEX.findAll(amountText)
            .mapNotNull { match ->
                val rawDigits = match.groupValues[1]
                    .replace(".", "")
                    .replace(",", "")
                    .toLongOrNull()
                if (rawDigits != null && rawDigits >= 500L) rawDigits else null
            }
            .toList()
        if (amountMatches.isNotEmpty()) {
            val topAmount = TOTAL_REGEX.find(amountText)?.groupValues?.get(1)?.filter(Char::isDigit)?.toLongOrNull()?.takeIf { it in amountMatches } ?: amountMatches.max()
            parsedAmountRupiah = topAmount
            entities += DetectedEntity(
                type = EntityType.AMOUNT,
                value = formatRupiah(topAmount),
                label = "Nominal",
            )
        }

        // 2. Extract Wi-Fi Passwords
        PASSWORD_REGEX.find(fullJoined)?.groupValues?.getOrNull(1)?.trim()?.let { pass ->
            if (pass.isNotEmpty()) {
                entities += DetectedEntity(
                    type = EntityType.PASSWORD,
                    value = pass,
                    label = "Sandi Wi-Fi",
                )
            }
        }

        // 3. Extract Courier Tracking Numbers (Resi)
        val resiMatch = RESI_COURIER_REGEX.find(fullJoined)?.value
            ?: RESI_LABEL_REGEX.find(fullJoined)?.groupValues?.getOrNull(1)
        if (!resiMatch.isNullOrBlank()) {
            entities += DetectedEntity(
                type = EntityType.TRACKING_NUMBER,
                value = resiMatch.trim(),
                label = "No. Resi",
            )
        }

        // 4. Extract URLs
        URL_REGEX.find(fullJoined)?.value?.trim()?.let { url ->
            entities += DetectedEntity(
                type = EntityType.URL,
                value = url,
                label = "Tautan",
            )
        }

        // 5. Extract OTP / PIN
        OTP_REGEX.find(fullJoined)?.groupValues?.getOrNull(1)?.trim()?.let { otp ->
            entities += DetectedEntity(
                type = EntityType.OTP,
                value = otp,
                label = "Kode OTP",
            )
        }

        // 6. Extract Street Address line
        val addressLine = lines.firstOrNull { line -> ADDRESS_LINE_REGEX.containsMatchIn(line) }
        if (addressLine != null) {
            entities += DetectedEntity(
                type = EntityType.ADDRESS,
                value = addressLine,
                label = "Alamat",
            )
        }

        // 7. Extract Date / Schedule
        val scheduleLine = lines.firstOrNull { line -> SCHEDULE_REGEX.containsMatchIn(line) }
        if (scheduleLine != null) {
            entities += DetectedEntity(
                type = EntityType.DATE,
                value = scheduleLine,
                label = "Jadwal",
            )
        }

        // 8. Extract Phone
        PHONE_REGEX.find(fullJoined)?.value?.trim()?.let { phone ->
            entities += DetectedEntity(
                type = EntityType.PHONE,
                value = phone,
                label = "Telepon",
            )
        }

        val category = if (parsedAmountRupiah != null && TOTAL_REGEX.containsMatchIn(amountText)) {
            SnapCategory.RECEIPTS
        } else inferCategory(lower, entities)
        val orderedEntities = reorderEntitiesForCategory(category, entities)
        val merchantOrTag = inferMerchantOrTag(lines, category)
        val title = buildTitle(lines, category, parsedAmountRupiah, orderedEntities, fallbackTitle)
        val summary = lines
            .dropWhile { it.equals(title, ignoreCase = true) }
            .take(2)
            .joinToString(" • ")
            .ifBlank { lines.firstOrNull() ?: fallbackTitle }

        return Snap(
            id = id,
            image = image,
            category = category,
            title = title,
            summary = summary,
            merchantOrTag = merchantOrTag,
            capturedAt = capturedAt,
            source = source,
            fullText = lines,
            entities = orderedEntities,
            blocks = blocks,
            amountRupiah = if (category == SnapCategory.RECEIPTS) parsedAmountRupiah else null,
            verified = false,
        )
    }

    private fun inferCategory(lowerText: String, entities: List<DetectedEntity>): SnapCategory {
        var receiptScore = 0
        var codesScore = 0
        var addressScore = 0
        var notesScore = 0

        if (entities.any { it.type == EntityType.AMOUNT }) receiptScore += 4
        if (entities.any {
                it.type == EntityType.PASSWORD ||
                    it.type == EntityType.TRACKING_NUMBER ||
                    it.type == EntityType.URL ||
                    it.type == EntityType.OTP
            }
        ) {
            codesScore += 4
        }
        if (entities.any { it.type == EntityType.ADDRESS }) addressScore += 4
        if (entities.any { it.type == EntityType.DATE }) notesScore += 2

        RECEIPT_KEYWORDS.forEach { if (it.containsMatchIn(lowerText)) receiptScore += 2 }
        CODES_KEYWORDS.forEach { if (lowerText.contains(it)) codesScore += 2 }
        ADDRESS_KEYWORDS.forEach { if (lowerText.contains(it)) addressScore += 2 }
        NOTES_KEYWORDS.forEach { if (lowerText.contains(it)) notesScore += 2 }

        val maxScore = maxOf(receiptScore, codesScore, addressScore, notesScore)
        return when {
            maxScore == 0 -> SnapCategory.NOTES
            receiptScore == maxScore -> SnapCategory.RECEIPTS
            codesScore == maxScore -> SnapCategory.CODES_LINKS
            addressScore == maxScore -> SnapCategory.ADDRESSES
            else -> SnapCategory.NOTES
        }
    }

    private fun reorderEntitiesForCategory(
        category: SnapCategory,
        entities: List<DetectedEntity>,
    ): List<DetectedEntity> {
        val priority: (DetectedEntity) -> Int = when (category) {
            SnapCategory.RECEIPTS -> { e -> if (e.type == EntityType.AMOUNT) 0 else 1 }
            SnapCategory.CODES_LINKS -> { e ->
                when (e.type) {
                    EntityType.PASSWORD -> 0
                    EntityType.TRACKING_NUMBER -> 1
                    EntityType.URL -> 2
                    EntityType.OTP -> 3
                    else -> 4
                }
            }
            SnapCategory.ADDRESSES -> { e -> if (e.type == EntityType.ADDRESS) 0 else 1 }
            SnapCategory.NOTES -> { e -> if (e.type == EntityType.DATE) 0 else 1 }
        }
        return entities.sortedBy(priority)
    }

    private fun inferMerchantOrTag(lines: List<String>, category: SnapCategory): String {
        val joined = lines.joinToString(" ").lowercase()
        val knownMerchant = KNOWN_MERCHANTS.firstOrNull { (key, _) -> key.containsMatchIn(joined) }?.second
        if (knownMerchant != null) return knownMerchant

        val firstClean = lines.firstOrNull { it.length in 3..26 }
        if (firstClean != null) return firstClean.take(20)

        return when (category) {
            SnapCategory.RECEIPTS -> "Struk"
            SnapCategory.CODES_LINKS -> "Kode"
            SnapCategory.ADDRESSES -> "Lokasi"
            SnapCategory.NOTES -> "Catatan"
        }
    }

    private fun buildTitle(
        lines: List<String>,
        category: SnapCategory,
        amountRupiah: Long?,
        entities: List<DetectedEntity>,
        fallbackTitle: String,
    ): String {
        val firstLine = lines.firstOrNull()?.take(42)
        return when {
            category == SnapCategory.RECEIPTS && amountRupiah != null -> receiptTitle(lines, amountRupiah)
            category == SnapCategory.CODES_LINKS && entities.isNotEmpty() -> {
                val primary = entities.first()
                when (primary.type) {
                    EntityType.PASSWORD -> "Wi-Fi: ${firstLine ?: primary.value}"
                    EntityType.TRACKING_NUMBER -> "Resi ${primary.value}"
                    EntityType.URL -> primary.value
                    else -> firstLine ?: primary.value
                }
            }
            category == SnapCategory.ADDRESSES && entities.any { it.type == EntityType.ADDRESS } -> {
                entities.first { it.type == EntityType.ADDRESS }.value.take(56)
            }
            firstLine != null -> firstLine
            else -> fallbackTitle
        }
    }

    // Only correct number-like tokens following an explicit currency marker.
    // The original lines and every secret or tracking character remain unchanged.
    private fun normalizeRupiah(line: String): String {
        if (PRIVATE_LINE.containsMatchIn(line)) return line
        return CURRENCY_TOKEN.replace(line) { match ->
            val token = match.groupValues[1].filterNot(Char::isWhitespace)
            if (token.count(Char::isDigit) < 2) match.value else
                "Rp " + token.uppercase().replace('O','0').replace('I','1').replace('L','1')
        }
    }

    private companion object {
        val PRIVATE_LINE = Regex("""(?i)otp|pin|sandi|pass|resi|rekening|account""")
        val CURRENCY_TOKEN = Regex(
            """(?i)\b(?:rp\.?|idr)[\p{Zs}\t]*([0-9oil]{1,3}(?:[\p{Zs}\t]*[.,][\p{Zs}\t]*[0-9oil]{3})+|[0-9oil]{4,})\b"""
        )
        val AMOUNT_REGEX = Regex("""(?:Rp\.?|IDR)\s*([0-9]{1,3}(?:[.,][0-9]{3})+|[0-9]{4,})(?:[.,]\d{2})?""", RegexOption.IGNORE_CASE)
        val TOTAL_REGEX = Regex("""(?i)\btotal(?:\s+belanja)?[\s:=-]*(?:Rp\.?|IDR)\s*([0-9]{1,3}(?:[.,][0-9]{3})+|[0-9]{4,})""")
        val PASSWORD_REGEX = Regex("""(?:Password|Pass|Sandi|Kata\s*Sandi|Key)\s*[:=]\s*([^\s,]+)""", RegexOption.IGNORE_CASE)
        val RESI_COURIER_REGEX = Regex("""(?i)\b(?:JNE[A-Z0-9]{6,}|SPXID[A-Z0-9]{6,}|JP\d{8,}|TK[A-Z0-9]{8,})\b""")
        val RESI_LABEL_REGEX = Regex("""(?i)\b(?:No\.?\s*Resi|Resi|Tracking|Nomor\s*Pelacakan)\s*[:#]?\s*([A-Z0-9-]{8,})""", RegexOption.IGNORE_CASE)
        val URL_REGEX = Regex("""https?://[^\s]+|www\.[^\s]+""", RegexOption.IGNORE_CASE)
        val OTP_REGEX = Regex("""(?:OTP|Kode\s*Verifikasi|PIN)\s*[:=]?\s*(\d{4,8})""", RegexOption.IGNORE_CASE)
        val ADDRESS_LINE_REGEX = Regex("""\b(?:Jl\.?|Jalan|Komplek|Perumahan|Kav\.?|Blok)\b""", RegexOption.IGNORE_CASE)
        val SCHEDULE_REGEX = Regex("""\b\d{1,2}(?:[./-]\d{1,2}[./-]|\s+(?:Jan(?:uari)?|Feb(?:ruari)?|Mar(?:et)?|Apr(?:il)?|Mei|Jun(?:i)?|Jul(?:i)?|Agu(?:stus)?|Sep(?:tember)?|Okt(?:ober)?|Nov(?:ember)?|Des(?:ember)?)\s+)\d{2,4}\b|\b(?:Senin|Selasa|Rabu|Kamis|Jumat|Sabtu|Minggu|Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday)\b""", RegexOption.IGNORE_CASE)
        val PHONE_REGEX = Regex("""(?:\+62|08)\d[\d\s-]{7,13}""")

        private fun wholeWord(key: String) = Regex("""\b${Regex.escape(key)}\b""")

        val RECEIPT_KEYWORDS = listOf(
            "transfer", "m-transfer", "berhasil", "total", "subtotal", "kasir", "struk",
            "invoice", "qris", "debit", "kredit", "bca", "mandiri", "bri", "bni",
            "superindo", "indomaret", "alfamart", "token", "pln", "tagihan", "lunas",
        ).map(::wholeWord)
        val CODES_KEYWORDS = listOf(
            "wi-fi", "wifi", "ssid", "password", "sandi", "resi", "jne", "spx",
            "shopeexpress", "j&t", "sicepat", "anteraja", "otp", "http://", "https://",
        )
        val ADDRESS_KEYWORDS = listOf(
            "jl.", "jalan", "kec.", "kab.", "kel.", "rt ", "rw ", "kode pos",
            "jakarta", "bandung", "surabaya", "yogyakarta", "semarang", "tangerang", "alamat",
        )
        val NOTES_KEYWORDS = listOf(
            "jadwal", "kuliah", "rapat", "meeting", "catatan", "resep", "dosis",
            "obat", "daftar", "agenda", "tugas", "ruang",
        )

        val KNOWN_MERCHANTS = listOf(
            "bca" to "BCA",
            "mandiri" to "Mandiri",
            "bri" to "BRI",
            "bni" to "BNI",
            "superindo" to "Superindo",
            "indomaret" to "Indomaret",
            "alfamart" to "Alfamart",
            "pln" to "Listrik PLN",
            "jne" to "JNE Express",
            "spx" to "ShopeeXpress",
            "shopeexpress" to "ShopeeXpress",
            "wi-fi" to "Wi-Fi",
            "wifi" to "Wi-Fi",
            "ssid" to "Wi-Fi",
        ).map { (key, label) -> wholeWord(key) to label }
    }
}
