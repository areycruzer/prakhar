package org.prakhar.field

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import java.io.File
import androidx.activity.ComponentActivity
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

class SourcePlayerActivity : ComponentActivity() {
    private var player: ExoPlayer? = null
    private var position = 0L
    @Volatile private var destroyed = false
    private var unsealed: File? = null
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val uri = intent.data ?: return finish()
        val path=uri.path?.let { runCatching { File(it).canonicalPath }.getOrNull() }
        val accepted = uri.scheme == "content" || (uri.scheme == "file" && path != null &&
            (path.startsWith(filesDir.canonicalPath+"/") || path.startsWith(cacheDir.canonicalPath+"/")))
        if (!accepted) {
            Toast.makeText(this,"Choose a local video for playback",Toast.LENGTH_LONG).show()
            return finish()
        }
        position = state?.getLong("position") ?: intent.getLongExtra("position", 0L)
        val screen = PlayerView(this).apply { setBackgroundColor(ink) }
        setContentView(screen)
        if (uri.scheme == "file" && uri.path?.endsWith("/source.mp4.enc") == true) {
            val encrypted=File(requireNotNull(uri.path))
            Thread {
                val result=runCatching {
                    val temp=File.createTempFile("replay-", ".mp4", cacheDir)
                    try {
                        temp.outputStream().use { ReviewEncryption.read(encrypted,it,"${encrypted.parentFile?.name}/source.mp4") }
                        temp
                    } catch(error:Exception) { temp.delete(); throw error }
                }
                runOnUiThread {
                    val raw=result.getOrNull()
                    if(destroyed) raw?.delete()
                    else if(raw!=null) { unsealed=raw; prepare(screen, Uri.fromFile(raw)) }
                    else { Toast.makeText(this,"Could not open private video",Toast.LENGTH_LONG).show(); finish() }
                }
            }.start()
        } else prepare(screen,uri)
    }

    private fun prepare(screen: PlayerView, uri: Uri) {
        player = ExoPlayer.Builder(this).build().also {
            screen.player = it
            it.setMediaItem(MediaItem.fromUri(uri))
            it.seekTo(position.coerceAtLeast(0L))
            it.prepare()
            it.playWhenReady = true
        }
    }
    override fun onStop() {
        super.onStop()
        player?.pause()
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putLong("position", player?.currentPosition ?: position)
        super.onSaveInstanceState(outState)
    }
    override fun onDestroy() {
        destroyed=true
        player?.release()
        unsealed?.delete()
        super.onDestroy()
    }
}
