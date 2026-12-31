package com.genius.snapscribe

import app.cash.turbine.test
import com.genius.snapscribe.data.repository.FakeSessionRepository
import com.genius.snapscribe.data.repository.FakeSnapRepository
import com.genius.snapscribe.data.sample.SampleSnaps
import com.genius.snapscribe.ui.screens.folders.FoldersViewModel
import com.genius.snapscribe.ui.screens.home.HomeViewModel
import com.genius.snapscribe.ui.screens.home.SnapSortOrder
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class LibraryViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private val snaps = SampleSnaps.buildDefaultSnaps(Instant.parse("2026-11-20T09:00:00Z"))
    private val repo = FakeSnapRepository(snaps)
    private val session = FakeSessionRepository(delayMs = 0L)

    @Test
    fun categoryAndSortKeepLibraryCountsUpToDate() = runTest(dispatcher) {
        val home = HomeViewModel(repo, session)
        val category = snaps.first().category
        home.uiState.test {
            awaitItem()
            assertEquals(snaps.sortedByDescending { it.capturedAt }, awaitItem().snaps)
            home.selectCategory(category)
            val filtered = awaitItem()
            assertEquals(snaps.count { it.category == category }, filtered.snaps.size)
            home.setSortOrder(SnapSortOrder.OLDEST)
            assertEquals(filtered.snaps.reversed(), awaitItem().snaps)
            repo.delete(snaps.first().id)
            val updated = awaitItem()
            assertEquals(snaps.size - 1, updated.totalCount)
            assertEquals(filtered.snaps.size - 1, updated.categoryCounts[category])
        }
    }

    @Test
    fun filteringFoldersPreservesTotal() = runTest(dispatcher) {
        val folders = FoldersViewModel(repo, session)
        folders.uiState.test {
            awaitItem()
            assertEquals(snaps.size, awaitItem().totalSlips)
            folders.onFilterQueryChange("no-matching-folder")
            val filtered = awaitItem()
            assertEquals(0, filtered.smartFolders.size)
            assertEquals(snaps.size, filtered.totalSlips)
        }
    }
}
