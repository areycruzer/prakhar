package org.prakhar.field

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class DecodedFrame(val presentationUs: Long, val bitmap: Bitmap)

/** Sequential video decode. Store timestamps reported by the decoder, including variable-rate spacing. */
object ClipDecoder {
    fun read(context: Context, uri: Uri, selectedUs: List<Long>, cancelled: () -> Boolean, emit: (DecodedFrame) -> Unit) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            val index = (0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            }
            extractor.selectTrack(index)
            val format = extractor.getTrackFormat(index)
            val rotation = if (format.containsKey(MediaFormat.KEY_ROTATION)) format.getInteger(MediaFormat.KEY_ROTATION) else 0
            format.setInteger(MediaFormat.KEY_ROTATION, 0)
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            val decoder = MediaCodec.createDecoderByType(requireNotNull(format.getString(MediaFormat.KEY_MIME)))
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()
            val info = MediaCodec.BufferInfo()
            val selected = selectedUs.toHashSet()
            var inputEnded = false
            var lastProgress = SystemClock.elapsedRealtime()
            var emitted = 0
            while (!cancelled()) {
                if (!inputEnded) {
                    val input = decoder.dequeueInputBuffer(5_000)
                    if (input >= 0) {
                        val buffer = requireNotNull(decoder.getInputBuffer(input))
                        buffer.clear()
                        val time = extractor.sampleTime
                        val size = if (time < 0 || time > selectedUs.last() + 1_000_000) -1
                            else extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEnded = true
                        } else {
                            decoder.queueInputBuffer(input, 0, size, time, 0)
                            extractor.advance()
                        }
                        lastProgress = SystemClock.elapsedRealtime()
                    }
                }
                val output = decoder.dequeueOutputBuffer(info, 10_000)
                if (output >= 0) {
                    val end = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    val time = info.presentationTimeUs
                    try {
                        if (info.size > 0 && selected.remove(time)) {
                            val img = requireNotNull(decoder.getOutputImage(output)) { "Decoder does not expose frames" }
                            val upright = img.use { toBitmap(it, rotation) }
                            emit(DecodedFrame(time, upright))
                            emitted++
                        }
                    } finally {
                        decoder.releaseOutputBuffer(output, false)
                    }
                    if (end || selected.isEmpty()) break
                    lastProgress = SystemClock.elapsedRealtime()
                }
                check(SystemClock.elapsedRealtime() - lastProgress < 5_000) { "Video decoder stalled" }
            }
            check(emitted > 0 || cancelled()) { "No video frames decoded" }
        } finally {
            codec?.release()
            extractor.release()
        }
    }

    private fun toBitmap(image: Image, rotation: Int): Bitmap {
        require(image.format == ImageFormat.YUV_420_888)
        val crop = image.cropRect
        val scale = min(1f, 416f / max(crop.width(), crop.height()))
        val width = max(1, (crop.width() * scale).roundToInt())
        val height = max(1, (crop.height() * scale).roundToInt())
        val planes = image.planes
        val data = planes.map { it.buffer }
        val starts = data.map { it.position() }
        fun read(k: Int, x: Int, y: Int): Int {
            val plane = planes[k]
            return data[k].get(starts[k] + y * plane.rowStride + x * plane.pixelStride).toInt() and 255
        }
        val pixels = IntArray(width * height)
        for (row in 0 until height) {
            val y = crop.top + row * crop.height() / height
            for (col in 0 until width) {
                val x = crop.left + col * crop.width() / width
                val luma = (read(0, x, y) - 16).coerceAtLeast(0) * 298
                val u = read(1, x / 2, y / 2) - 128
                val v = read(2, x / 2, y / 2) - 128
                val r = ((luma + 409*v + 128) shr 8).coerceIn(0,255)
                val g = ((luma - 100*u - 208*v + 128) shr 8).coerceIn(0,255)
                val b = ((luma + 516*u + 128) shr 8).coerceIn(0,255)
                pixels[row * width + col] = (255 shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        if (rotation % 360 == 0) return bitmap
        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, width, height, matrix, true).also {
            if (it !== bitmap) bitmap.recycle()
        }
    }
}
