package com.genius.snapscribe

import com.genius.snapscribe.data.local.db.*
import com.genius.snapscribe.data.ocr.SmartClassifier
import com.genius.snapscribe.data.ocr.reviewedTitle
import com.genius.snapscribe.domain.model.*
import org.junit.Test
import org.junit.Assert.*

class BetaNineTest {
    private fun sample(vararg lines: String) = SmartClassifier().classify(
        lines.toList(), emptyList(), ImageSource.Uri("file:///private"), SnapSource.SCANNED)

    @Test fun rupiahOnly() {
        val scan = sample("Total Rp 1O.O00", "PIN: 1lO1", "Resi: JNE0I1OABC", "12 Januari 2026")
        assertEquals(10000L, scan.amountRupiah)
        assertFalse(scan.verified)
        assertTrue(scan.fullText.contains("PIN: 1lO1"))
        assertTrue(scan.entities.any { it.value == "JNE0I1OABC" })
        assertTrue(scan.entities.any { it.type == EntityType.DATE })
    }

    @Test fun spacedTotalBeatsLargerCashPayment() {
        val receipt = sample("KOPI SENJA", "Struk Pembelian", "Kopi", "25.000", "Roti",
            "20.000", "TOTAL Rp 45. 000", "Tunai Rp 50.000")
        assertEquals(45000L, receipt.amountRupiah)
        assertEquals("KOPI SENJA – Rp 45.000", receipt.title)
        assertEquals("TOTAL Rp 45. 000", receipt.fullText[6])
        assertFalse(receipt.verified)
        assertEquals(1450000L, sample("TOTAL IDR 1 . 450.\u202f000,00", "Tunai Rp 2.000.000").amountRupiah)
    }

    @Test fun correctionsKeepGeneratedTitlesInSync() {
        val receipt = sample("KOPI SENJA", "TOTAL Rp 50.000")
        assertEquals("KOPI SENJA – Rp 45.000", receipt.reviewedTitle(receipt.title, receipt.fullText, 45000))
        assertEquals("KOPI SENJA", receipt.reviewedTitle(receipt.title, receipt.fullText, null))
        assertEquals("Dinner", receipt.reviewedTitle("Dinner", receipt.fullText, 45000))
        val named = receipt.copy(title = "Trip – Rp 50.000")
        assertEquals(named.title, named.reviewedTitle(named.title, named.fullText, 45000))
    }

    @Test fun compoundFilters() {
        val row = sample("Total Rp 45.000").copy(favorite = true, tags = "office", capturedAt = java.time.Instant.parse("2026-01-05T09:00:00Z"))
        val filter = com.genius.snapscribe.ui.screens.search.Filters(merchant = "Office", minimum = "45000",
            maximum = "45000", favorite = true, from = "2026-01-01", until = "2026-01-31", source = SnapSource.SCANNED)
        assertTrue(filter.accepts(row))
        assertFalse(filter.accepts(row.copy(favorite = false)))
        assertFalse(filter.accepts(row.copy(amountRupiah = null)))
        assertFalse(filter.copy(from = "2026-02-31").valid)
        assertFalse(filter.copy(source = SnapSource.CAMERA).accepts(row))
    }

    @Test fun previewsHideSourceAndMetadata() {
        for (line in listOf("OTP: 4312","Password: abcd","No rekening 1234567890","PIN: OIl1")) {
            val preview = sample(line).preview()
            assertTrue(preview.hidden)
            assertEquals(ImageSource.Uri(""), preview.image)
            assertTrue(preview.entities.isEmpty())
            assertFalse(preview.toString().contains(line))
        }
    }

    @Test fun encryptedRoundTrip() {
        fun password() = "synthetic-test-phrase".toCharArray()
        val row = sample("Password: test-only").copy(tags="demo",favorite=true).toEntity(23)
        val data = Archive.seal(listOf(row),password())
        assertFalse(data.decodeToString().contains("test-only"))
        val decoded = Archive.open(data,password()).single()
        assertEquals(row.fullTextJson,decoded.fullTextJson)
        assertTrue(decoded.favorite)
        assertEquals("",decoded.imageUri)
        assertNull(decoded.mediaStoreId)
        assertTrue(runCatching { Archive.open(data,"different-password".toCharArray()) }.isFailure)
        data[data.lastIndex] = (data.last().toInt() xor 1).toByte()
        assertTrue(runCatching { Archive.open(data,password()) }.isFailure)
    }
}
