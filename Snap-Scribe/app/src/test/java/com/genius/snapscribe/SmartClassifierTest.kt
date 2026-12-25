package com.genius.snapscribe

import com.genius.snapscribe.data.ocr.SmartClassifier
import com.genius.snapscribe.domain.model.EntityType
import com.genius.snapscribe.domain.model.ImageSource
import com.genius.snapscribe.domain.model.SnapCategory
import com.genius.snapscribe.domain.model.SnapSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartClassifierTest {

    private val classifier = SmartClassifier()

    @Test
    fun classifyReceipt_extractsAmountAndMerchant() {
        val snap = classifier.classify(
            lines = listOf(
                "SUPERINDO SUDIRMAN",
                "Total Belanja: Rp 284.500",
                "Metode: QRIS",
            ),
            blocks = emptyList(),
            image = ImageSource.Uri("content://media/external/images/media/1"),
            source = SnapSource.CAMERA,
        )

        assertEquals(SnapCategory.RECEIPTS, snap.category)
        assertEquals(284_500L, snap.amountRupiah)
        assertEquals("Superindo", snap.merchantOrTag)
        assertTrue(snap.entities.any { it.type == EntityType.AMOUNT && it.value == "Rp 284.500" })
    }

    @Test
    fun classifyWifi_extractsPasswordIntoCodesLinks() {
        val snap = classifier.classify(
            lines = listOf(
                "Roast & Brew Guest Wi-Fi",
                "SSID: RoastBrew_5G",
                "Password: morningbeans99",
            ),
            blocks = emptyList(),
            image = ImageSource.Uri("content://media/external/images/media/2"),
            source = SnapSource.SCANNED,
        )

        assertEquals(SnapCategory.CODES_LINKS, snap.category)
        assertTrue(snap.entities.any { it.type == EntityType.PASSWORD && it.value == "morningbeans99" })
    }

    @Test
    fun classifyResi_extractsTrackingNumberIntoCodesLinks() {
        val snap = classifier.classify(
            lines = listOf(
                "JNE EXPRESS",
                "No. Resi: JNE8829103984",
                "Penerima: Budi Santoso",
            ),
            blocks = emptyList(),
            image = ImageSource.Uri("content://media/external/images/media/3"),
            source = SnapSource.WHATSAPP,
        )

        assertEquals(SnapCategory.CODES_LINKS, snap.category)
        assertEquals("JNE Express", snap.merchantOrTag)
        assertTrue(
            snap.entities.any {
                it.type == EntityType.TRACKING_NUMBER && it.value == "JNE8829103984"
            },
        )
    }

    @Test
    fun classifyAddress_extractsStreetLineIntoAddresses() {
        val snap = classifier.classify(
            lines = listOf(
                "Alamat Pengantaran",
                "Jl. Senopati No. 42, Kebayoran Baru",
                "Jakarta Selatan 12190",
            ),
            blocks = emptyList(),
            image = ImageSource.Uri("content://media/external/images/media/4"),
            source = SnapSource.SCREENSHOTS,
        )

        assertEquals(SnapCategory.ADDRESSES, snap.category)
        assertTrue(
            snap.entities.any {
                it.type == EntityType.ADDRESS && it.value.contains("Jl. Senopati No. 42")
            },
        )
    }

    @Test
    fun classifySchedule_defaultsToNotesWithDateEntity() {
        val snap = classifier.classify(
            lines = listOf(
                "Jadwal Kuliah Semester 5",
                "Senin 08:00 - Pemrograman Perangkat Bergerak",
                "Ruang Lab B",
            ),
            blocks = emptyList(),
            image = ImageSource.Uri("content://media/external/images/media/5"),
            source = SnapSource.SCREENSHOTS,
        )

        assertEquals(SnapCategory.NOTES, snap.category)
        assertTrue(snap.entities.any { it.type == EntityType.DATE })
    }

    @Test
    fun bringDoesNotMatchBankName() {
        val note = classifier.classify(
            lines = listOf("Studio Notes", "Design review", "Friday at 10 AM", "Bring sketches and colour samples."),
            blocks = emptyList(),
            image = ImageSource.Uri("content://notes"),
            source = SnapSource.CAMERA,
        )
        assertEquals(SnapCategory.NOTES, note.category)
        assertEquals("Studio Notes", note.merchantOrTag)
    }

    @Test
    fun standaloneBankNameStillMatches() {
        val slip = classifier.classify(
            lines = listOf("Bank BRI:"),
            blocks = emptyList(),
            image = ImageSource.Uri("content://slip"),
            source = SnapSource.CAMERA,
        )
        assertEquals(SnapCategory.RECEIPTS, slip.category)
        assertEquals("BRI", slip.merchantOrTag)
    }
}
