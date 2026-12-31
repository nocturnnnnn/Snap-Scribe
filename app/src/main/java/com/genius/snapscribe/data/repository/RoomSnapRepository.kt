package com.genius.snapscribe.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import com.genius.snapscribe.data.local.db.SnapDao
import com.genius.snapscribe.data.local.db.toDomain
import com.genius.snapscribe.data.local.db.toEntity
import com.genius.snapscribe.domain.model.Snap
import com.genius.snapscribe.domain.model.SnapCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomSnapRepository(
    private val snapDao: SnapDao,
) : SnapRepository {

    override fun observeSnaps(category: SnapCategory?): Flow<List<Snap>> {
        val source = if (category == null) {
            snapDao.observeAll()
        } else {
            snapDao.observeByCategory(category.name)
        }
        return source.map { entities -> entities.map { it.toDomain() } }.flowOn(Dispatchers.Default)
    }

    override fun search(query: String, category: SnapCategory?): Flow<List<SearchHit>> {
        val trimmed = query.trim()
        val ftsQuery = buildFtsQuery(trimmed)

        if (trimmed.isEmpty() || ftsQuery == null) {
            return observeSnaps(category).map { snaps ->
                snaps.mapNotNull { snap ->
                    if (trimmed.isEmpty()) {
                        SearchHit(
                            snap = snap,
                            matchedSnippet = snap.fullText.joinToString(" • ").ifBlank { snap.summary },
                            matchRanges = emptyList(),
                        )
                    } else {
                        toSearchHitIfMatches(snap, trimmed)
                    }
                }
            }.flowOn(Dispatchers.Default)
        }

        val ftsFlow = if (category == null) {
            snapDao.searchFts(ftsQuery)
        } else {
            snapDao.searchFtsByCategory(ftsQuery, category.name)
        }

        return ftsFlow.map { entities ->
            entities.map { entity ->
                val snap = entity.toDomain()
                val snippet = snap.fullText.joinToString(" • ").ifBlank { snap.summary }
                SearchHit(
                    snap = snap,
                    matchedSnippet = snippet,
                    matchRanges = findMatchRanges(snippet, trimmed),
                )
            }
        }.flowOn(Dispatchers.Default)
    }

    override fun observeSnap(id: String): Flow<Snap?> =
        snapDao.observeById(id).map { it?.toDomain() }

    override fun observeCategoryStats(): Flow<Map<SnapCategory, CategoryStat>> =
        observeSnaps(null).map { snaps ->
            val grouped = snaps.groupBy { it.category }
            SnapCategory.entries.associateWith { cat ->
                val matching = grouped[cat].orEmpty()
                CategoryStat(
                    category = cat,
                    count = matching.size,
                    totalAmountRupiah = matching.sumOf { it.amountRupiah ?: 0L },
                    latestSummary = matching.firstOrNull()?.title.orEmpty(),
                    topTags = matching.asSequence()
                        .map { it.merchantOrTag }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .take(3).toList(),
                )
            }
        }.flowOn(Dispatchers.Default)

    override suspend fun updateCategory(id: String, category: SnapCategory) {
        snapDao.updateCategory(id = id, category = category.name)
    }

    override suspend fun delete(id: String) {
        snapDao.deleteById(id)
    }

    override suspend fun addSnap(snap: Snap) {
        snapDao.insert(snap.toEntity())
    }

    suspend fun addSnapWithMediaStoreId(snap: Snap, mediaStoreId: Long) {
        snapDao.insert(snap.toEntity(mediaStoreId = mediaStoreId))
    }

    suspend fun existsByMediaStoreId(mediaStoreId: Long): Boolean =
        snapDao.existsByMediaStoreId(mediaStoreId)

    override suspend fun clearAllLocalData() {
        snapDao.deleteAll()
    }

    private fun buildFtsQuery(rawQuery: String): String? {
        val tokens = rawQuery
            .split(Regex("\\s+"))
            .map { token -> token.replace(Regex("[^\\p{L}\\p{N}_]"), "") }
            .filter { it.isNotBlank() }
        if (tokens.isEmpty()) return null
        return tokens.joinToString(" ") { "$it*" }
    }

    private fun toSearchHitIfMatches(snap: Snap, query: String): SearchHit? {
        val snippet = snap.fullText.joinToString(" • ").ifBlank { snap.summary }
        val matches = listOf(snap.title, snap.summary, snap.merchantOrTag, snippet)
            .any { it.contains(query, ignoreCase = true) }
        if (!matches) return null
        return SearchHit(
            snap = snap,
            matchedSnippet = snippet,
            matchRanges = findMatchRanges(snippet, query),
        )
    }

    private fun findMatchRanges(text: String, query: String): List<IntRange> {
        val tokens = query.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()
        val ranges = mutableListOf<IntRange>()
        tokens.forEach { token ->
            var start = 0
            while (start < text.length) {
                val found = text.indexOf(token, startIndex = start, ignoreCase = true)
                if (found < 0) break
                ranges += found until (found + token.length)
                start = found + token.length
            }
        }
        return ranges.sortedBy { it.first }
    }
}
