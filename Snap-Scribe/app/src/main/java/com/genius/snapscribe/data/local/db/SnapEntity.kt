package com.genius.snapscribe.data.local.db

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey
import com.genius.snapscribe.domain.model.DetectedEntity
import com.genius.snapscribe.domain.model.ImageSource
import com.genius.snapscribe.domain.model.OcrBlock
import com.genius.snapscribe.domain.model.Snap
import com.genius.snapscribe.domain.model.SnapCategory
import com.genius.snapscribe.domain.model.SnapSource
import kotlinx.serialization.json.Json
import java.time.Instant

@Entity(
    tableName = "snaps",
    indices = [
        Index(value = ["category"]),
        Index(value = ["amountRupiah"]),
        Index(value = ["digest"], unique = true),
        Index(value = ["capturedAtEpochMs"]),
        Index(value = ["mediaStoreId"], unique = true),
    ],
)
@kotlinx.serialization.Serializable
data class SnapEntity(
    @PrimaryKey val id: String,
    val imageUri: String,
    val category: String,
    val title: String,
    val summary: String,
    val merchantOrTag: String,
    val capturedAtEpochMs: Long,
    val source: String,
    val fullTextJson: String,
    val fullTextSearchable: String,
    val entitiesJson: String,
    val blocksJson: String,
    val amountRupiah: Long? = null,
    val verified: Boolean = true,
    val mediaStoreId: Long? = null,
    @androidx.room.ColumnInfo(defaultValue = "0") val favorite: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "''") val tags: String = "",
    val digest: String? = null,
)

@Fts4(contentEntity = SnapEntity::class)
@Entity(tableName = "snaps_fts")
data class SnapFtsEntity(
    val title: String,
    val summary: String,
    val merchantOrTag: String,
    val fullTextSearchable: String,
)

private val dbJson = Json { ignoreUnknownKeys = true }

private const val DRAWABLE_PREFIX = "drawable://"

fun SnapEntity.toDomain(): Snap {
    val parsedImage = if (imageUri.startsWith(DRAWABLE_PREFIX)) {
        val resId = imageUri.removePrefix(DRAWABLE_PREFIX).toIntOrNull() ?: 0
        ImageSource.Drawable(resId)
    } else {
        ImageSource.Uri(imageUri)
    }

    val parsedCategory = runCatching { SnapCategory.valueOf(category) }.getOrDefault(SnapCategory.NOTES)
    val parsedSource = runCatching { SnapSource.valueOf(source) }.getOrDefault(SnapSource.SCANNED)
    val parsedFullText = runCatching {
        dbJson.decodeFromString<List<String>>(fullTextJson)
    }.getOrDefault(emptyList())
    val parsedEntities = runCatching {
        dbJson.decodeFromString<List<DetectedEntity>>(entitiesJson)
    }.getOrDefault(emptyList())
    val parsedBlocks = runCatching {
        dbJson.decodeFromString<List<OcrBlock>>(blocksJson)
    }.getOrDefault(emptyList())

    return Snap(
        id = id,
        image = parsedImage,
        category = parsedCategory,
        title = title,
        summary = summary,
        merchantOrTag = merchantOrTag,
        capturedAt = Instant.ofEpochMilli(capturedAtEpochMs),
        source = parsedSource,
        fullText = parsedFullText,
        entities = parsedEntities,
        blocks = parsedBlocks,
        amountRupiah = amountRupiah,
        verified = verified,
        favorite = favorite,
        tags = tags,
        digest = digest,
    )
}

fun Snap.toEntity(mediaStoreId: Long? = null): SnapEntity {
    val encodedImage = when (val img = image) {
        is ImageSource.Drawable -> "$DRAWABLE_PREFIX${img.resId}"
        is ImageSource.Uri -> img.uriString
    }
    return SnapEntity(
        id = id,
        imageUri = encodedImage,
        category = category.name,
        title = title,
        summary = summary,
        merchantOrTag = merchantOrTag,
        capturedAtEpochMs = capturedAt.toEpochMilli(),
        source = source.name,
        fullTextJson = dbJson.encodeToString(fullText),
        fullTextSearchable = fullText.joinToString(" ") + " " + tags,
        entitiesJson = dbJson.encodeToString(entities),
        blocksJson = dbJson.encodeToString(blocks),
        amountRupiah = amountRupiah,
        verified = verified,
        favorite = favorite,
        tags = tags,
        digest = digest,
        mediaStoreId = mediaStoreId,
    )
}
