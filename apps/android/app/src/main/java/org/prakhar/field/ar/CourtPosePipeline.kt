package org.prakhar.field.ar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.media.Image
import com.google.ar.core.Coordinates2d
import com.google.ar.core.Frame
import com.google.ar.core.Pose
import com.google.ar.core.exceptions.DeadlineExceededException
import com.google.ar.core.exceptions.NotYetAvailableException
import com.google.ar.core.exceptions.ResourceExhaustedException
import org.prakhar.field.PoseEngine
import org.prakhar.field.Sample
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.max
import kotlin.math.roundToInt

internal data class CourtPose(
    val frameNanos: Long,
    val generation: Int,
    val cameraPose: Pose,
    val cameraInTarget: Pose?,
    val imageMap: ImageToViewport,
    val intrinsics: CameraIntrinsicsSnapshot,
    val sample: Sample
) {
    fun rawJoint(id: Int) = sample.joint(id)?.let {
        val fromSensor = toRawImage(ImagePoint(it.x, it.y), imageMap.quarterTurn)
        val displayed = imageMap.apply(fromSensor)
        fromSensor.takeIf { displayed.x in -1f..1f && displayed.y in -1f..1f }
    }
}

internal class CourtPosePipeline(private val context: Context) : AutoCloseable {
    private val executor = Executors.newSingleThreadExecutor()
    private var model: PoseEngine? = null // Worker thread only.
    private val busy = AtomicBoolean()
    private val generation = AtomicInteger()
    val result = AtomicReference<CourtPose?>()
    val failed = AtomicBoolean()
    private var lastSubmittedNanos = 0L // Render thread only while running.

    fun invalidate() {
        generation.incrementAndGet()
        result.set(null)
        lastSubmittedNanos = 0L
    }

    fun offer(frame: Frame, cameraInTarget: Pose?) {
        if (failed.get() || frame.timestamp - lastSubmittedNanos < 66_000_000L ||
            !busy.compareAndSet(false, true)) return
        val frameNanos = frame.timestamp
        try {
            val intrinsics = frame.camera.imageIntrinsics
            val snapshot = CameraIntrinsicsSnapshot(
                intrinsics.imageDimensions, intrinsics.focalLength, intrinsics.principalPoint
            )
            val image = frame.acquireCameraImage().use {
                val crop = it.cropRect
                if (it.timestamp != frameNanos || !snapshot.matches(it.width, it.height) ||
                    crop.left != 0 || crop.top != 0 || crop.width() != it.width || crop.height() != it.height
                ) null else YuvSnapshot.read(it)
            }
            if (image == null) {
                busy.set(false)
                return
            }
            val cameraPose = frame.camera.pose
            val axes = FloatArray(6)
            frame.transformCoordinates2d(
                Coordinates2d.IMAGE_NORMALIZED, floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f),
                Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, axes
            )
            val imageMap = ImageToViewport(axes)
            if (!imageMap.valid) {
                busy.set(false)
                return
            }
            val version = generation.get()
            lastSubmittedNanos = frameNanos
            executor.execute {
                try {
                    val bitmap = image.bitmap(imageMap.quarterTurn)
                    try {
                        val detector = model ?: PoseEngine(context, "lite").also { model = it }
                        val initial = detector.analyse(bitmap, frameNanos / 1_000_000L)
                        val separated = initial.points.isNotEmpty() && bitmap.width > bitmap.height &&
                            detector.separatedPeople(bitmap)
                        val sample = if (separated) initial.copy(points = emptyList(), multiple = true) else initial
                        if (version == generation.get()) {
                            result.set(CourtPose(frameNanos, version, cameraPose, cameraInTarget, imageMap, snapshot, sample))
                        }
                    } finally {
                        bitmap.recycle()
                    }
                } catch (_: Exception) {
                    failed.set(true)
                } finally {
                    busy.set(false)
                }
            }
        } catch (_: NotYetAvailableException) {
            busy.set(false)
        } catch (_: DeadlineExceededException) {
            busy.set(false)
        } catch (_: ResourceExhaustedException) {
            busy.set(false)
        } catch (_: Exception) {
            failed.set(true)
            busy.set(false)
        }
    }

    fun isCurrent(value: CourtPose) = value.generation == generation.get()

    override fun close() {
        invalidate()
        executor.execute { model?.close() }
        executor.shutdown()
    }
}

/** Copy camera planes before they are released back to ARCore. */
private class YuvSnapshot private constructor(
    private val width: Int,
    private val height: Int,
    private val y: Plane,
    private val u: Plane,
    private val v: Plane
) {
    private class Plane(val bytes: ByteArray, val row: Int, val pixel: Int) {
        fun at(x: Int, y: Int) = bytes[y * row + x * pixel].toInt() and 255
    }

    fun bitmap(turns: Int): Bitmap {
        val scale = minOf(1f, 448f / max(width, height))
        val w = (width * scale).roundToInt().coerceAtLeast(1)
        val h = (height * scale).roundToInt().coerceAtLeast(1)
        val pixels = IntArray(w * h)
        for (row in 0 until h) {
            val srcY = (row * height) / h
            for (column in 0 until w) {
                val srcX = (column * width) / w
                val luma = (y.at(srcX, srcY) - 16).coerceAtLeast(0)
                val cb = u.at(srcX / 2, srcY / 2) - 128
                val cr = v.at(srcX / 2, srcY / 2) - 128
                val r = ((298 * luma + 409 * cr + 128) shr 8).coerceIn(0, 255)
                val g = ((298 * luma - 100 * cb - 208 * cr + 128) shr 8).coerceIn(0, 255)
                val b = ((298 * luma + 516 * cb + 128) shr 8).coerceIn(0, 255)
                pixels[row * w + column] = (255 shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        val raw = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
        if (turns == 0) return raw
        return try {
            val rotation = Matrix().apply { setRotate(turns * 90f) }
            Bitmap.createBitmap(raw, 0, 0, w, h, rotation, true)
        } finally {
            raw.recycle()
        }
    }

    companion object {
        fun read(image: Image): YuvSnapshot {
            require(image.format == ImageFormat.YUV_420_888)
            val planes = image.planes.map {
                val buffer = it.buffer.duplicate()
                val storage = ByteArray(buffer.remaining())
                buffer.get(storage)
                Plane(storage, it.rowStride, it.pixelStride)
            }
            return YuvSnapshot(image.width, image.height, planes[0], planes[1], planes[2])
        }
    }
}
