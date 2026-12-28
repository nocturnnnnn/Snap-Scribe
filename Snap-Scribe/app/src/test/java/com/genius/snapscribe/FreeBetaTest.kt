package com.genius.snapscribe

import com.genius.snapscribe.data.ocr.SmartClassifier
import com.genius.snapscribe.data.repository.*
import com.genius.snapscribe.domain.model.*
import com.genius.snapscribe.ui.screens.folders.*
import com.genius.snapscribe.util.canIndexMedia
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import app.cash.turbine.test
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

class FreeBetaTest {
    @Test fun legacyProfilesKeepIdentity() {
        assertEquals(Session.Guest, decodeSession("""{"type":"GUEST"}"""))
        for (kind in listOf("FREE", "PRO")) {
            val raw = """{"type":"$kind","name":"Ayu","cycle":"YEARLY","inTrial":true}"""
            assertEquals("Ayu", (decodeSession(raw) as Session.FreeAccount).user.name)
        }
    }

    @Test fun collectionsRoundTripWithoutCaps() {
        val entries = List(128) { CollectionEntry(name = "Folder $it", note = "Catatan", members = setOf("a","b")) }
        assertEquals(entries, Json.decodeFromString<List<CollectionEntry>>(Json.encodeToString(entries)))
    }

    @Test fun selectedAndDenied() {
        assertFalse(canIndexMedia(33, false, true))
        assertTrue(canIndexMedia(34, false, true))
        assertFalse(canIndexMedia(35, false, false))
        assertTrue(canIndexMedia(33, true, false))
    }

    @Test fun receiptAndChange() {
        val receipt = SmartClassifier().classify(listOf("Total Rp 45.000", "Tunai Rp 50.000"),
            emptyList(), ImageSource.Uri("file:///example"), SnapSource.CAMERA)
        assertEquals(45000L, receipt.amountRupiah)
        assertTrue(matchesAmount(receipt.amountRupiah, "IDR 45,000"))
        assertFalse(matchesAmount(receipt.amountRupiah, "4500"))
        val output = ByteArrayOutputStream()
        writeCsv(output, listOf(receipt))
        assertTrue(output.toString("UTF-8").contains("\"45000\""))
    }

    @Test fun spreadsheetSafety() {
        assertEquals("\"'=1+2\"", csvCell("=1+2"))
        assertEquals("\"a,\"\"b\"", csvCell("a,\"b"))
    }
}

class FolderParityTest {
    private val dispatcher = StandardTestDispatcher()
    @get:org.junit.Rule val main = MainDispatcherRule(dispatcher)

    @Test fun sameArchiveAfterSignInAndSignOut() = runTest(dispatcher) {
        val session = FakeSessionRepository(delayMs = 0L)
        val vm = FoldersViewModel(FakeSnapRepository(), session)
        vm.uiState.test {
            awaitItem()
            val guest = awaitItem()
            assertFalse(guest.isSignedIn)
            assertTrue(guest.scans.isNotEmpty())
            session.signIn("demo@example.org", "sample")
            val profile = awaitItem()
            assertTrue(profile.isSignedIn)
            assertEquals(guest.scans, profile.scans)
            assertEquals(guest.smartFolders, profile.smartFolders)
            session.signOut()
            assertEquals(guest, awaitItem())
        }
    }
}
