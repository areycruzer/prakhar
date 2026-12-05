package org.prakhar.field

import android.content.Context
import android.graphics.Bitmap
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker

/** IMAGE mode deliberately keeps independent seeks and source switches stateless. */
class PoseEngine(context: Context, variant: String) : AutoCloseable {
    private val model = PoseLandmarker.createFromOptions(context,
        PoseLandmarker.PoseLandmarkerOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath("pose_landmarker_$variant.task").build())
            .setNumPoses(2).build())
    fun analyse(bitmap: Bitmap, time: Long): Sample {
        // Closing MPImage recycles its bitmap. Keep the preview owned by the UI.
        val image = BitmapImageBuilder(bitmap.copy(Bitmap.Config.ARGB_8888, false)).build()
        try {
            val result = model.detect(image)
            val results = result.landmarks()
            val points = results.singleOrNull()?.map {
                Joint(it.x(), it.y(), minOf(it.visibility().orElse(0f), it.presence().orElse(0f)))
            }.orEmpty()
            val world = result.worldLandmarks().singleOrNull()?.map {
                Joint(it.x(), it.y(), minOf(it.visibility().orElse(0f), it.presence().orElse(0f)), it.z())
            }.orEmpty()
            return Sample(time, points, bitmap.width.toFloat()/bitmap.height, results.size > 1, world)
        } finally {
            image.close()
        }
    }
    /** Whole-frame detection sometimes chooses a single subject in a wide view.
     * Check independent halves for separated torsos. Overlapping people remain ambiguous. */
    fun separatedPeople(bitmap: Bitmap): Boolean {
        if (bitmap.width <= bitmap.height) return false
        val half=bitmap.width/2
        fun hasTorso(x: Int): Boolean {
            val crop=Bitmap.createBitmap(bitmap,x,0,half,bitmap.height)
            return try {
                val response=analyse(crop,0)
                val torso=listOf(11,12,23,24).mapNotNull { response.joint(it) }
                response.multiple || (torso.size==4 && torso.map { it.x }.average() in 0.16..0.84)
            } finally { crop.recycle() }
        }
        return hasTorso(0) && hasTorso(bitmap.width-half)
    }

    override fun close() = model.close()
}
