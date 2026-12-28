package com.genius.snapscribe.data.repository

import com.genius.snapscribe.data.local.db.SnapDao
import com.genius.snapscribe.data.local.db.toDomain
import com.genius.snapscribe.data.local.db.toEntity
import com.genius.snapscribe.domain.model.Snap
import com.genius.snapscribe.domain.model.SnapCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.combine
import com.genius.snapscribe.domain.model.preview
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
        return source.map { entities -> entities.map { it.toDomain().preview() } }.flowOn(Dispatchers.Default)
    }

    override fun search(query: String, category: SnapCategory?): Flow<List<SearchHit>> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return observeSnaps(category).map { rows ->
            rows.map { SearchHit(it, it.fullText.joinToString(" • "), emptyList()) }
        }.flowOn(Dispatchers.Default)
        val tokens = Regex("""[\p{L}\p{N}]+""").findAll(trimmed).take(24).map { it.value }.toList()
        if (tokens.isEmpty()) return kotlinx.coroutines.flow.flowOf(emptyList())
        val queryText = tokens.joinToString(" ") { if (it.any(Char::isDigit)) "\"$it\"" else "\"$it*\"" }
        val amount = parseAmount(trimmed)
        val exact = if (amount == null) kotlinx.coroutines.flow.flowOf(emptyList()) else snapDao.byAmount(amount)
        return combine(exact, snapDao.searchFts(queryText)) { amounts, matches ->
            (amounts + matches).distinctBy { it.id }.filter { category == null || it.category == category.name }
                .sortedByDescending { row ->
                    when {
                        amount != null && row.amountRupiah == amount -> 3
                        row.title.equals(trimmed, true) -> 2
                        row.merchantOrTag.equals(trimmed, true) -> 1
                        else -> 0
                    }
                }.map { row ->
                    val snap = row.toDomain().preview()
                    val direct = amount != null && amount == snap.amountRupiah
                    val source = (snap.fullText + snap.tags).joinToString(" • ").trimEnd(' ', '•')
                    val first = tokens.map { source.indexOf(it, ignoreCase = true) }.filter { it >= 0 }.minOrNull() ?: 0
                    val snippet = if (direct) trimmed + " • " + snap.title
                        else source.drop((first - 26).coerceAtLeast(0)).take(300)
                    SearchHit(snap, snippet, if (direct) listOf(trimmed.indices) else findMatchRanges(snippet, tokens.joinToString(" ")))
                }
        }.flowOn(Dispatchers.Default)
    }

    override suspend fun correct(snap: Snap) {
        require(!snap.hidden)
        snapDao.correct(snap.toEntity())
    }

    override suspend fun favorite(ids: List<String>, value: Boolean) {
        ids.chunked(500).forEach { snapDao.favorite(it, value) }
    }

    override fun observeSnap(id: String): Flow<Snap?> =
        snapDao.observeById(id).map { it?.toDomain() }.flowOn(Dispatchers.Default)

    override fun observeCategoryStats(): Flow<Map<SnapCategory, CategoryStat>> =
        observeSnaps(null).map { snaps ->
            SnapCategory.entries.associateWith { cat ->
                val matching = snaps.filter { it.category == cat }
                CategoryStat(
                    category = cat,
                    count = matching.size,
                    totalAmountRupiah = matching.filter { it.verified }.sumOf { it.amountRupiah ?: 0L },
                    latestSummary = matching.firstOrNull()?.title.orEmpty(),
                    topTags = matching
                        .map { it.merchantOrTag }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .take(3),
                )
            }
        }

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

    suspend fun duplicate(hash: String) = snapDao.duplicate(hash)

    suspend fun existsByMediaStoreId(mediaStoreId: Long): Boolean =
        snapDao.existsByMediaStoreId(mediaStoreId)

    override suspend fun clearAllLocalData() {
        snapDao.deleteAll()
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

internal fun matchesAmount(amount: Long?, query: String) = amount != null && amount == parseAmount(query)

internal fun parseAmount(query: String): Long? {
    val value = query.trim().replace(Regex("""(?i)^(?:rp\.?|idr)\s*"""), "")
    if (!Regex("""(?:\d+|\d{1,3}(?:[.,]\d{3})+)""").matches(value)) return null
    return value.filter(Char::isDigit).toLongOrNull()
}
