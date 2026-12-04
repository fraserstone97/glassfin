package com.github.damontecres.wholphin.util

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import timber.log.Timber
import java.io.ByteArrayOutputStream
import kotlin.math.min

/**
 * Glassfin: keeps the player on the server's copy of the picture in an HLS stream.
 *
 * When only the audio needs converting (Glassfin can ask for a stereo mix for stereo speakers), the
 * server copies the video untouched, but for an HDR film its master playlist also lists
 * "backward compatibility" versions that re-encode the picture to SDR (HEVC Main, and an entry
 * labelled H.264 that is the same HEVC re-encode), all at the same bitrate. Until the player has
 * measured the connection it takes the last of equal-bitrate variants, so Dolby Vision films
 * started on the re-encode and the TV's decoder rejected it (and HDR10 films started in SDR, then
 * switched).
 *
 * This wraps the data source: a master playlist is read whole and every variant the server marks
 * `AllowVideoStreamCopy=false` is dropped, as long as one that copies the video remains. The rest
 * of the playlist (subtitle groups, the copy's CODECS and Dolby Vision SUPPLEMENTAL-CODECS) is
 * left as it is. Everything else passes straight through.
 */
@OptIn(UnstableApi::class)
class HlsCopyOnlyDataSource(
    private val upstream: DataSource,
) : DataSource {
    class Factory(
        private val upstream: DataSource.Factory,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = HlsCopyOnlyDataSource(upstream.createDataSource())
    }

    private var bytes: ByteArray? = null
    private var readPos = 0
    private var uri: Uri? = null
    private var headers: Map<String, List<String>> = emptyMap()

    override fun addTransferListener(transferListener: TransferListener) = upstream.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long {
        if (!isMasterPlaylist(dataSpec.uri)) {
            bytes = null
            return upstream.open(dataSpec)
        }
        val raw =
            try {
                upstream.open(dataSpec.buildUpon().setPosition(0).setLength(C.LENGTH_UNSET.toLong()).build())
                headers = upstream.responseHeaders
                uri = upstream.uri ?: dataSpec.uri
                readAll()
            } finally {
                upstream.close()
            }
        val out = filter(raw)
        val start = dataSpec.position.toInt().coerceIn(0, out.size)
        val end = if (dataSpec.length == C.LENGTH_UNSET.toLong()) out.size else min(out.size.toLong(), start + dataSpec.length).toInt()
        bytes = out.copyOfRange(start, end)
        readPos = 0
        return (end - start).toLong()
    }

    private fun readAll(): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = upstream.read(buf, 0, buf.size)
            if (n == C.RESULT_END_OF_INPUT) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    override fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        val b = bytes ?: return upstream.read(buffer, offset, length)
        if (length == 0) return 0
        if (readPos >= b.size) return C.RESULT_END_OF_INPUT
        val n = min(length, b.size - readPos)
        System.arraycopy(b, readPos, buffer, offset, n)
        readPos += n
        return n
    }

    override fun getUri(): Uri? = if (bytes != null) uri else upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = if (bytes != null) headers else upstream.responseHeaders

    override fun close() {
        if (bytes != null) {
            bytes = null
        } else {
            upstream.close()
        }
    }

    companion object {
        private const val NO_COPY = "allowvideostreamcopy=false"

        fun isMasterPlaylist(uri: Uri): Boolean = uri.path?.endsWith("/master.m3u8", ignoreCase = true) == true

        /** The playlist without its re-encoding variants, or unchanged if every variant re-encodes. */
        fun filter(raw: ByteArray): ByteArray {
            val lines = String(raw, Charsets.UTF_8).lines()
            // Each variant is a #EXT-X-STREAM-INF line and the URI line after it.
            val variants = mutableListOf<Pair<Int, Int>>()
            var i = 0
            while (i < lines.size) {
                if (lines[i].startsWith("#EXT-X-STREAM-INF")) {
                    var j = i + 1
                    while (j < lines.size && (lines[j].isBlank() || lines[j].startsWith("#"))) j++
                    if (j < lines.size) variants += i to j
                    i = j + 1
                } else {
                    i++
                }
            }
            val reencode = variants.filter { (_, u) -> lines[u].lowercase().contains(NO_COPY) }
            if (reencode.isEmpty() || reencode.size == variants.size) return raw
            val drop = reencode.flatMap { (s, u) -> listOf(s, u) }.toSet()
            Timber.i("HLS: dropped %d re-encoding variant(s) of %d", reencode.size, variants.size)
            return lines
                .filterIndexed { index, _ -> index !in drop }
                .joinToString("\n")
                .toByteArray(Charsets.UTF_8)
        }
    }
}
