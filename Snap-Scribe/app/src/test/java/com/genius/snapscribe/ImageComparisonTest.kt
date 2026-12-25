package com.genius.snapscribe

import com.genius.snapscribe.ui.screens.camera.sameImage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageComparisonTest {
    private val bytes = ByteArray(20001) { it.toByte() }

    @Test fun differentReadSizesMatchAtBlockBoundaries() {
        for (size in listOf(0, DEFAULT_BUFFER_SIZE, bytes.size)) {
            val data = bytes.copyOf(size)
            val chunked = object : java.io.ByteArrayInputStream(data) {
                override fun read(b: ByteArray, off: Int, len: Int): Int =
                    super.read(b, off, minOf(len, 37))
            }
            assertTrue(sameImage(chunked, data.inputStream()))
        }
    }

    @Test fun identicalContentMatches() {
        assertTrue(sameImage(bytes.inputStream(), bytes.copyOf().inputStream()))
    }

    @Test fun differentContentAndLengthsStaySeparate() {
        val changed = bytes.copyOf().apply { this[lastIndex] = 1 }
        assertFalse(sameImage(bytes.inputStream(), changed.inputStream()))
        val shorter = bytes.copyOf(bytes.size - 1)
        assertFalse(sameImage(bytes.inputStream(), shorter.inputStream()))
        assertFalse(sameImage(shorter.inputStream(), bytes.inputStream()))
    }
}
