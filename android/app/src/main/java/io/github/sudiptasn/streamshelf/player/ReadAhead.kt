package io.github.sudiptasn.streamshelf.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec

/**
 * [source] for a file on this device, read ahead in chunks of [PIECE].
 * High-bitrate MKV/TrueHD files trigger thousands of tiny reads per second;
 * buffering sequential small reads amortizes system calls.
 */
@OptIn(UnstableApi::class)
internal class ReadAhead(private val source: DataSource) : DataSource by source {
    private val piece = ByteArray(PIECE)
    private var at = 0
    private var end = 0

    override fun open(dataSpec: DataSpec): Long {
        at = 0
        end = 0
        return source.open(dataSpec)
    }

    override fun close() {
        at = 0
        end = 0
        source.close()
    }

    override fun getResponseHeaders(): Map<String, List<String>> = source.responseHeaders

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (at == end) {
            if (length >= LARGE) return source.read(buffer, offset, length)
            val got = source.read(piece, 0, PIECE)
            if (got <= 0) return got
            at = 0
            end = got
        }
        val n = minOf(length, end - at)
        System.arraycopy(piece, at, buffer, offset, n)
        at += n
        return n
    }

    internal companion object {
        const val PIECE = 64 * 1024
        const val LARGE = 16 * 1024
    }
}
