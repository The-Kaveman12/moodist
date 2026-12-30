package io.github.thekaveman12.moodist.audio

import android.content.res.AssetFileDescriptor
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.Closeable
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Compressed audio, one packet at a time. */
interface PacketSource : Closeable {
    val format: MediaFormat

    /** How many frames the file holds, or 0 if it doesn't say exactly. */
    val exactFrames: Long

    /** When the next packet plays. */
    val timeUs: Long

    /** Writes the next packet to [buffer] at [offset] and returns its size, or -1 at the end. */
    fun read(buffer: ByteBuffer, offset: Int): Int

    fun rewind()
}

class ExtractorSource(descriptor: AssetFileDescriptor) : PacketSource {
    private val extractor = MediaExtractor()
    override val format: MediaFormat
    override val exactFrames = 0L
    override val timeUs get() = maxOf(0, extractor.sampleTime)

    init {
        try {
            descriptor.use { extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IOException("No audio track")
            extractor.selectTrack(track)
            format = extractor.getTrackFormat(track)
        } catch (error: Exception) {
            extractor.release()
            throw error
        }
    }

    override fun read(buffer: ByteBuffer, offset: Int): Int {
        val size = extractor.readSampleData(buffer, offset)
        if (size >= 0) extractor.advance()
        return size
    }

    override fun rewind() = extractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

    override fun close() = extractor.release()
}

/**
 * Reads the packets of an Ogg Opus file.
 *
 * Android 8 can't open files with long packets, and this also knows the exact length, so the
 * encoder's padding never ends up in the loop.
 */
class OggOpusSource(file: ByteBuffer) : PacketSource {
    private val bytes: ByteBuffer = file.slice().order(ByteOrder.LITTLE_ENDIAN)
    private var page = 0
    private var segment = 0
    private var position = 0
    private val firstPage: Int
    private val packetUs: Long

    override val format: MediaFormat
    override val exactFrames: Long
    override var timeUs = 0L
        private set

    init {
        openPage(0)
        val head = ByteArray(packetSize())
        bytes.duplicate().apply { position(this@OggOpusSource.position) }.get(head)
        if (head.size < 19 || String(head, 0, 8, Charsets.US_ASCII) != "OpusHead") throw IOException("Not an Opus file")
        val header = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
        val skip = header.getShort(10).toInt() and 0xffff

        // The header and the tags have pages of their own.
        var audio = nextPage(0)
        while (bytes.getLong(audio + GRANULE) == 0L) audio = nextPage(audio)
        firstPage = audio
        var last = audio
        while (nextPage(last) < bytes.limit()) last = nextPage(last)
        exactFrames = bytes.getLong(last + GRANULE) - skip

        openPage(firstPage)
        packetUs = packetFrames(position) * 1_000_000L / RATE

        format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, RATE, head[9].toInt())
        format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, MAX_PACKET_BYTES)
        format.setByteBuffer("csd-0", ByteBuffer.wrap(head))
        // What to drop from the start, and what to drop after a rewind. Rewinding always goes to the start.
        val delay = skip * 1_000_000_000L / RATE
        for (key in listOf("csd-1", "csd-2")) {
            format.setByteBuffer(key, ByteBuffer.allocate(8).order(ByteOrder.nativeOrder()).putLong(0, delay))
        }
    }

    override fun read(buffer: ByteBuffer, offset: Int): Int {
        var written = 0
        while (true) {
            if (segment == segments(page)) {
                val next = nextPage(page)
                if (next >= bytes.limit()) return -1
                openPage(next)
                continue
            }
            // A packet ends with the first segment that isn't full, which can be on the next page.
            val size = bytes.get(page + HEADER + segment).toInt() and 0xff
            if (size > 0) {
                val from = bytes.duplicate()
                from.limit(position + size)
                from.position(position)
                buffer.limit(buffer.capacity())
                buffer.position(offset + written)
                buffer.put(from)
            }
            segment++
            position += size
            written += size
            if (size < 255) break
        }
        timeUs += packetUs
        return written
    }

    override fun rewind() {
        timeUs = 0
        openPage(firstPage)
    }

    override fun close() = Unit

    private fun segments(at: Int) = bytes.get(at + HEADER - 1).toInt() and 0xff

    private fun openPage(at: Int) {
        if (at + HEADER > bytes.limit() || bytes.getInt(at) != MAGIC) throw IOException("Not an Ogg file")
        page = at
        segment = 0
        position = at + HEADER + segments(at)
    }

    private fun nextPage(at: Int): Int {
        if (at + HEADER > bytes.limit() || bytes.getInt(at) != MAGIC) throw IOException("Not an Ogg file")
        val count = segments(at)
        return at + HEADER + count + (0 until count).sumOf { bytes.get(at + HEADER + it).toInt() and 0xff }
    }

    /** The size of the packet that starts the current page. */
    private fun packetSize(): Int {
        var size = 0
        for (index in 0 until segments(page)) {
            val length = bytes.get(page + HEADER + index).toInt() and 0xff
            size += length
            if (length < 255) break
        }
        return size
    }

    /** The length of the packet at [at], from its first bytes (RFC 6716, section 3). */
    private fun packetFrames(at: Int): Int {
        val first = bytes.get(at).toInt() and 0xff
        val config = first shr 3
        val frame = when {
            config < 12 -> intArrayOf(480, 960, 1920, 2880)[config and 3]
            config < 16 -> intArrayOf(480, 960)[config and 1]
            else -> 120 shl (config and 3)
        }
        return frame * when (first and 3) {
            0 -> 1
            3 -> bytes.get(at + 1).toInt() and 0x3f
            else -> 2
        }
    }

    private companion object {
        const val MAGIC = 0x5367674f // "OggS"
        const val GRANULE = 6
        const val HEADER = 27
        const val RATE = 48_000
        const val MAX_PACKET_BYTES = 8_192
    }
}
