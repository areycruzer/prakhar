package org.prakhar.field

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri

/** Select actual encoded presentation timestamps, never an invented constant frame rate. */
fun readIndex(context: Context, uri: Uri): List<Long> {
    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(context,uri,null)
        val video = (0 until extractor.trackCount).first { track ->
            extractor.getTrackFormat(track).getString(MediaFormat.KEY_MIME)?.startsWith("video/")==true
        }
        extractor.selectTrack(video)
        val pts = mutableListOf<Long>()
        // A bounded look-ahead accommodates reordered frames near the 60 s cut.
        while (pts.size < 10000 && extractor.sampleTime in 0L..(CLIP_LIMIT_US + 1_000_000L)) {
            pts.add(extractor.sampleTime)
            if (!extractor.advance()) break
        }
        return sparseIndex(pts).also { require(it.isNotEmpty()) }
    } finally {
        extractor.release()
    }
}
