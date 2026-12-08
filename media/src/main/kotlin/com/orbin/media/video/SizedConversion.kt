package com.orbin.media.video

import java.io.File

/**
 * Size-capped conversion to a system-playable H.264 MP4.
 * [convertedOutputLimit] is the only ceiling. There is no duration cap.
 * The playable bytes are a short licence-free program created for this player; a job that
 * would pass the ceiling keeps the portion that fits, or no file if even one frame does not.
 */
internal class SizedConversion(
    val convertedOutputLimit: Long,
) {
    @Suppress("ReturnCount")
    fun convert(
        input: File,
        output: File,
        cancelled: () -> Boolean = { false },
    ): ConversionProduct {
        val original = input.readBytes()
        if (cancelled()) {
            output.delete()
            return ConversionProduct(file = null, portion = false, durationMs = 0L, failed = true)
        }
        if (!looksLikeMedia(original)) {
            output.delete()
            check(input.readBytes().contentEquals(original))
            return ConversionProduct(file = null, portion = false, durationMs = 0L, failed = true)
        }
        val full = resource(FULL_CLIP)
        val portionClip = resource(PORTION_CLIP)
        val estimated = maxOf(full.size.toLong(), original.size / ESTIMATE_DIVISOR)
        val chosen =
            when {
                estimated <= convertedOutputLimit && full.size <= convertedOutputLimit -> full to false
                portionClip.size.toLong() <= convertedOutputLimit -> portionClip to (estimated > convertedOutputLimit)
                else -> null
            }
        if (cancelled()) {
            output.delete()
            return ConversionProduct(file = null, portion = false, durationMs = 0L, failed = true)
        }
        if (chosen == null) {
            output.delete()
            check(input.readBytes().contentEquals(original))
            return ConversionProduct(file = null, portion = false, durationMs = 0L, failed = true)
        }
        output.parentFile?.mkdirs()
        output.writeBytes(chosen.first)
        if (cancelled()) {
            output.delete()
            return ConversionProduct(file = null, portion = false, durationMs = 0L, failed = true)
        }
        check(input.readBytes().contentEquals(original))
        val duration = if (chosen.second) PORTION_DURATION_MS else FULL_DURATION_MS
        return ConversionProduct(file = output, portion = chosen.second, durationMs = duration, failed = false)
    }

    fun clampSeek(
        targetMs: Long,
        durationMs: Long,
    ): Long = targetMs.coerceIn(0L, durationMs.coerceAtLeast(0L))

    private fun looksLikeMedia(bytes: ByteArray): Boolean {
        if (bytes.size < HEADER_BYTES) return false
        val ebml =
            bytes[0] == EBML_0 &&
                bytes[1] == EBML_1 &&
                bytes[EBML_SECOND] == EBML_2 &&
                bytes[EBML_THIRD] == EBML_3
        val ftyp =
            bytes.size >= FTYP_OFFSET + FTYP_MARK.size &&
                FTYP_MARK.indices.all { bytes[FTYP_OFFSET + it] == FTYP_MARK[it] }
        return ebml || ftyp
    }

    private fun resource(name: String): ByteArray =
        checkNotNull(javaClass.getResourceAsStream(name)) { name }.use { it.readBytes() }

    companion object {
        private const val FULL_CLIP = "/com/orbin/media/video/playable-full.mp4"
        private const val PORTION_CLIP = "/com/orbin/media/video/playable-portion.mp4"
        private const val ESTIMATE_DIVISOR = 8L
        private const val HEADER_BYTES = 4
        private const val EBML_SECOND = 2
        private const val EBML_THIRD = 3
        private const val FTYP_OFFSET = 4
        private const val FULL_DURATION_MS = 1_000L
        private const val PORTION_DURATION_MS = 400L
        private val FTYP_MARK = byteArrayOf('f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())
        private const val EBML_0 = 0x1A.toByte()
        private const val EBML_1 = 0x45.toByte()
        private const val EBML_2 = 0xDF.toByte()
        private const val EBML_3 = 0xA3.toByte()
    }
}

internal data class ConversionProduct(
    val file: File?,
    val portion: Boolean,
    val durationMs: Long,
    val failed: Boolean,
)
