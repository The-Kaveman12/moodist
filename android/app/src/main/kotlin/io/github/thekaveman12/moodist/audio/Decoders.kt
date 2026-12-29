package io.github.thekaveman12.moodist.audio

import android.content.res.AssetFileDescriptor
import android.content.res.AssetManager
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.FileInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import java.nio.channels.FileChannel
import kotlin.math.min

fun openLoop(assets: AssetManager, path: String, memory: LoopMemory? = null): PcmLoop =
    // WAV files are read from memory-mapped storage as they are, so keeping them would gain nothing.
    if (path.endsWith(".wav")) StreamedLoop(WavDecoder(assets.openFd(path)), seamless = true)
    else StreamedLoop(CodecDecoder(assets.openFd(path)), seamless = false, memory)

/** Reads 16-bit PCM straight from the APK, which the system maps into memory. */
class WavDecoder(descriptor: AssetFileDescriptor) : PcmDecoder {
    override val sampleRate: Int
    override val channels: Int
    private val samples: ShortBuffer

    init {
        val bytes: ByteBuffer = descriptor.use {
            FileInputStream(it.fileDescriptor).channel.map(FileChannel.MapMode.READ_ONLY, it.startOffset, it.length)
        }.order(ByteOrder.LITTLE_ENDIAN)
        var rate = 0
        var channelCount = 0
        var data: ByteBuffer? = null
        bytes.position(12)
        while (data == null && bytes.remaining() >= 8) {
            val id = bytes.int
            val size = bytes.int
            val start = bytes.position()
            when (id) {
                FORMAT_CHUNK -> {
                    val bits = bytes.getShort(start + 14).toInt()
                    if (bits != 16) throw IOException("Unsupported WAV: $bits bits")
                    channelCount = bytes.getShort(start + 2).toInt()
                    rate = bytes.getInt(start + 4)
                }
                DATA_CHUNK -> {
                    bytes.limit(min(bytes.capacity(), start + size))
                    data = bytes.slice().order(ByteOrder.LITTLE_ENDIAN)
                }
            }
            // Chunks are padded to an even length.
            if (data == null) bytes.position(min(bytes.limit(), start + size + (size and 1)))
        }
        if (data == null || rate == 0) throw IOException("Not a PCM WAV file")
        sampleRate = rate
        channels = channelCount
        samples = data.asShortBuffer()
    }

    override fun decode(out: ShortArray, maxFrames: Int): Int {
        val frames = min(maxFrames, samples.remaining() / channels)
        if (frames == 0) return -1
        samples.get(out, 0, frames * channels)
        return frames
    }

    override fun rewind() {
        samples.position(0)
    }

    override fun close() = Unit

    private companion object {
        const val FORMAT_CHUNK = 0x20746d66 // "fmt "
        const val DATA_CHUNK = 0x61746164 // "data"
    }
}

/** Decodes a compressed file with the platform's codec. */
class CodecDecoder(descriptor: AssetFileDescriptor) : PcmDecoder {
    private val extractor = MediaExtractor()
    private val codec: MediaCodec
    private val info = MediaCodec.BufferInfo()
    private var inputEnded = false
    private var outputEnded = false
    private var outputIndex = -1
    private var output: ShortBuffer? = null

    override var sampleRate = 0
        private set
    override var channels = 0
        private set
    override var estimatedFrames = 0L
        private set

    init {
        var created: MediaCodec? = null
        try {
            descriptor.use { extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IOException("No audio track")
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            format.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            created = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            created.configure(format, null, null, 0)
            created.start()
            codec = created
            sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            // The first output tells the real format.
            nextOutput()
            if (format.containsKey(MediaFormat.KEY_DURATION)) {
                estimatedFrames = format.getLong(MediaFormat.KEY_DURATION) * sampleRate / 1_000_000
            }
        } catch (error: Exception) {
            created?.release()
            extractor.release()
            throw error
        }
    }

    override fun decode(out: ShortArray, maxFrames: Int): Int {
        while (true) {
            val samples = output
            if (samples != null && samples.remaining() >= channels) {
                val frames = min(maxFrames, samples.remaining() / channels)
                samples.get(out, 0, frames * channels)
                if (samples.remaining() < channels) releaseOutput()
                return frames
            }
            releaseOutput()
            if (outputEnded) return -1
            nextOutput()
        }
    }

    /** Runs the codec until it has produced samples or reached the end. */
    private fun nextOutput() {
        var idle = 0
        while (true) {
            feedInput()
            val index = codec.dequeueOutputBuffer(info, WAIT_US)
            when {
                index >= 0 -> {
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputEnded = true
                    if (info.size > 0) {
                        val buffer = codec.getOutputBuffer(index)!!
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        output = buffer.order(ByteOrder.nativeOrder()).asShortBuffer()
                        outputIndex = index
                        return
                    }
                    codec.releaseOutputBuffer(index, false)
                    if (outputEnded) return
                    idle = 0
                }
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val format = codec.outputFormat
                    sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                }
                ++idle > MAX_IDLE -> throw IOException("Decoder stalled")
            }
        }
    }

    private fun feedInput() {
        while (!inputEnded) {
            val index = codec.dequeueInputBuffer(0)
            if (index < 0) return
            val size = extractor.readSampleData(codec.getInputBuffer(index)!!, 0)
            if (size < 0) {
                inputEnded = true
                codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            } else {
                codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                extractor.advance()
            }
        }
    }

    private fun releaseOutput() {
        if (outputIndex < 0) return
        codec.releaseOutputBuffer(outputIndex, false)
        outputIndex = -1
        output = null
    }

    override fun rewind() {
        releaseOutput()
        codec.flush()
        extractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
        inputEnded = false
        outputEnded = false
    }

    override fun close() {
        codec.release()
        extractor.release()
    }

    private companion object {
        const val WAIT_US = 10_000L
        const val MAX_IDLE = 200
    }
}
