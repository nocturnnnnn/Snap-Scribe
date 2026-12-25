package com.genius.snapscribe.ui.screens.camera

import java.io.InputStream

internal fun sameImage(first: InputStream, second: InputStream): Boolean {
    val a = ByteArray(DEFAULT_BUFFER_SIZE)
    val b = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val size = first.readBlock(a)
        if (size != second.readBlock(b)) return false
        if (!a.contentEquals(b)) return false
        // Unused bytes in the final block match from the previous iteration.
        if (size < a.size) return true
    }
}

private fun InputStream.readBlock(buffer: ByteArray): Int {
    var offset = 0
    while (offset < buffer.size) {
        val count = read(buffer, offset, buffer.size - offset)
        if (count == -1) break
        offset += count
    }
    return offset
}
