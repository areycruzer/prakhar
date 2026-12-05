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
            val results = model.detect(image).landmarks()
            val points = results.singleOrNull()?.map {
                Joint(it.x(), it.y(), minOf(it.visibility().orElse(0f), it.presence().orElse(0f)))
            }.orEmpty()
            return Sample(time, points, bitmap.width.toFloat()/bitmap.height, results.size > 1)
        } finally {
            image.close()
        }
    }
    override fun close() = model.close()
}
