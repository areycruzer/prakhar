package org.prakhar.field

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.ByteArrayOutputStream
import java.util.UUID

data class ReviewStats(val count: Int, val elapsed: Long, val aspect: Float, val metrics: List<MotionMetric>) {
    companion object {
        fun compute(samples: List<Sample>, sport: Int) = ReviewStats(samples.size,
            samples.last().time - samples.first().time, samples.first().aspect, MotionAnalytics.analyse(samples, sport).metrics)
    }
}

data class ReviewHeader(val id: String, val timestamp: Long, val title: String, val sport: Int, val source: String,
                        val profileId: String? = null, val setup: String = "", val takeId: String = id, val stats: ReviewStats? = null)
data class Review(
    val header: ReviewHeader,
    val samples: List<Sample>,
    val frames: List<Bitmap>,
    val target: Target?,
    val cursor: Int,
    val video: Uri?,
    val marks: PhaseMarks
)

/** Each directory becomes visible only after all chosen evidence has been written. */
class ReviewArchive(private val context: Context) {
    private val root = File(context.filesDir, "motion-reviews").apply { mkdirs() }
    fun list(): List<ReviewHeader> = root.listFiles().orEmpty()
        .filter { it.isDirectory && !it.name.startsWith(".") }
        .mapNotNull { directory ->
            // Small encrypted index avoids reading every trajectory just to render the history list.
            runCatching {
                val index = requireNotNull(decrypt(directory, "summary-v1.json"))
                header(directory, JSONObject(index.toString(Charsets.UTF_8)))
            }.getOrNull() ?: runCatching { header(directory, metadata(directory)) }.getOrNull()
        }
        .sortedByDescending { it.timestamp }

    fun save(title: String, sport: Int, source: String, samples: List<Sample>, frames: List<Bitmap>,
             target: Target?, cursor: Int, retainFrames: Boolean, video: Uri?, marks: PhaseMarks,
             profileId: String? = null, setup: String = "", takeId: String? = null): ReviewHeader {
        require(samples.size == frames.size && samples.isNotEmpty())
        val id = UUID.randomUUID().toString()
        val staging = File(root, ".$id")
        check(staging.mkdir())
        try {
            val meta = JSONObject().put("title", title).put("sport", sport).put("source", source)
                .put("timestamp", System.currentTimeMillis()).put("cursor", cursor)
                .put("sampledImages", retainFrames).put("takeId", takeId ?: id)
            if (profileId != null) meta.put("profileId", profileId).put("setup", setup.trim())
            if (marks.out!=null) meta.put("cornerSample",marks.out)
            if (marks.back!=null) meta.put("returnSample",marks.back)
            if (target != null) meta.put("target", JSONArray(listOf(target.x, target.y, target.radius)))
            val array = JSONArray()
            samples.forEachIndexed { i, s ->
                if (retainFrames) {
                    val buffer=ByteArrayOutputStream()
                    check(frames[i].compress(Bitmap.CompressFormat.JPEG, 83, buffer))
                    encrypt(staging,id,"$i.jpg",buffer.toByteArray())
                }
                array.put(JSONObject().put("time", s.time).put("aspect", s.aspect)
                    .put("multiple", s.multiple).put("joints", encode(s.points)).put("world", encode(s.world)))
            }
            if (video != null) {
                val original = video.path?.let(::File)
                if (video.scheme == "file" && original?.name == "source.mp4.enc") {
                    val temporary = File.createTempFile("review-copy-", ".mp4", context.cacheDir)
                    try {
                        temporary.outputStream().use {
                            ReviewEncryption.read(original,it,"${original.parentFile?.name}/source.mp4")
                        }
                        temporary.inputStream().use { ReviewEncryption.write(it, File(staging,"source.mp4.enc"), "$id/source.mp4") }
                    } finally { temporary.delete() }
                } else requireNotNull(context.contentResolver.openInputStream(video)).use {
                    ReviewEncryption.write(it, File(staging,"source.mp4.enc"), "$id/source.mp4")
                }
            }
            val index = JSONObject(meta.toString())
            if (profileId != null) {
                val stats = ReviewStats.compute(samples, sport)
                index.put("count", stats.count).put("elapsed", stats.elapsed).put("aspect", stats.aspect)
                index.put("metrics", JSONArray(stats.metrics.map {
                    JSONArray(listOf(it.name, it.value, it.unit, it.coverage))
                }))
            }
            encrypt(staging,id,"summary-v1.json",index.toString().toByteArray(Charsets.UTF_8))
            meta.put("samples", array)
            encrypt(staging,id,"review.json",meta.toString().toByteArray(Charsets.UTF_8))
            check(staging.renameTo(File(root, id))) { "Could not finalize local review" }
            return header(File(root, id), index)
        } finally {
            staging.deleteRecursively()
        }
    }

    fun load(row: ReviewHeader, referenceOnly: Boolean = false): Review {
        val directory = File(root, row.id)
        val meta = metadata(directory)
        val array = meta.getJSONArray("samples")
        require(array.length() in 1..REVIEW_CAPACITY)
        val samples = (0 until array.length()).map { index ->
            val obj = array.getJSONObject(index)
            Sample(obj.getLong("time"), decode(obj.getJSONArray("joints")), obj.getDouble("aspect").toFloat(),
                obj.getBoolean("multiple"), decode(obj.optJSONArray("world") ?: JSONArray()))
        }
        val blanks = mutableMapOf<Float, Bitmap>()
        val frames = if(referenceOnly) emptyList() else samples.mapIndexed { i, sample ->
            val bytes = decrypt(directory,"$i.jpg")
            val bitmap = bytes?.let { BitmapFactory.decodeByteArray(it,0,it.size) }
                ?: BitmapFactory.decodeFile(File(directory, "$i.jpg").path)
            bitmap ?: blanks.getOrPut(sample.aspect) { Bitmap.createBitmap(
                (220 * sample.aspect).toInt().coerceIn(1, 416), 220, Bitmap.Config.ARGB_8888
            ).apply { eraseColor(ink) } }
        }
        val target = meta.optJSONArray("target")?.let {
            Target(it.getDouble(0).toFloat(), it.getDouble(1).toFloat(), it.getDouble(2).toFloat())
        }
        val video = if(referenceOnly) null else sourceVideo(row.id)
        val marks=PhaseMarks(meta.optInt("cornerSample",-1).takeIf { it in samples.indices },
            meta.optInt("returnSample",-1).takeIf { it in samples.indices })
        return Review(row, samples, frames, target, meta.optInt("cursor"), video, marks)
    }

    fun sourceVideo(id: String): Uri? {
        if (runCatching { UUID.fromString(id).toString() }.getOrNull() != id) return null
        val directory=File(root,id)
        return listOf("source.mp4.enc","source.mp4").map { File(directory,it) }
            .firstOrNull { it.isFile }?.let(Uri::fromFile)
    }

    fun delete(row: ReviewHeader): Boolean = File(root, row.id).deleteRecursively()
    private fun encrypt(directory: File, id: String, name: String, bytes: ByteArray) {
        bytes.inputStream().use { ReviewEncryption.write(it,File(directory,"$name.enc"),"$id/$name") }
    }
    private fun decrypt(directory: File,name: String): ByteArray? {
        val file=File(directory,"$name.enc").takeIf { it.isFile } ?: return null
        val buffer=ByteArrayOutputStream()
        ReviewEncryption.read(file,buffer,"${directory.name}/$name")
        return buffer.toByteArray()
    }
    private fun metadata(directory: File) = JSONObject(
        decrypt(directory,"review.json")?.toString(Charsets.UTF_8) ?: File(directory,"review.json").readText()
    )
    private fun header(dir: File, obj: JSONObject) = ReviewHeader(dir.name, obj.getLong("timestamp"),
        obj.getString("title"), obj.getInt("sport"), obj.getString("source"),
        obj.optString("profileId").takeIf { it.isNotBlank() }, obj.optString("setup"), obj.optString("takeId", dir.name),
        obj.optJSONArray("metrics")?.let { metrics ->
            ReviewStats(obj.getInt("count"), obj.getLong("elapsed"), obj.getDouble("aspect").toFloat(),
                List(metrics.length()) { i ->
                    val row = metrics.getJSONArray(i)
                    MotionMetric(row.getString(0), row.getDouble(1), row.getString(2), row.getDouble(3))
                })
        })
    private fun encode(joints: List<Joint>) = JSONArray(joints.map { JSONArray(listOf(it.x, it.y, it.confidence, it.z)) })
    private fun decode(array: JSONArray) = (0 until array.length()).map { index ->
        val p = array.getJSONArray(index)
        Joint(p.getDouble(0).toFloat(),p.getDouble(1).toFloat(),p.getDouble(2).toFloat(),p.optDouble(3, 0.0).toFloat())
    }
}
