package org.prakhar.field

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.*
import android.widget.*
import android.app.AlertDialog
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import kotlin.math.*
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val executor = Executors.newSingleThreadExecutor()
    private val engine = lazy { PoseEngine(applicationContext, "lite") }
    private val imported = lazy { PoseEngine(applicationContext, "full") }
    private var camera: ProcessCameraProvider? = null
    @Volatile private var generation = 0
    private var live = false
    private var clipSource = false
    private var running = false
    private var playing = false
    private var sport = 0
    private val tracks = mutableListOf<Sample>()
    private val thumbs = mutableListOf<Bitmap>()
    private lateinit var view: FieldView
    private lateinit var status: TextView
    private lateinit var title: TextView
    private lateinit var task: TextView
    private lateinit var metrics: List<TextView>
    private lateinit var scrub: SeekBar
    private lateinit var start: Button
    private lateinit var play: Button
    private lateinit var ghost: Button
    private lateinit var save: Button
    private val sports = listOf("Badminton", "Athletics", "Football", "Cricket", "Squat check", "Samarth")
    private val labels = listOf("Return to base", "Step into a zone", "Footwork review", "Foot placement", "Knee bend cycles", "Upper-body review")
    private val pick = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) openClip(uri)
    }
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) openCamera() else status.text = "Camera access declined. You can still import a clip."
    }
    private val Int.dp get() = (this*resources.displayMetrics.density).roundToInt()
    private val history by lazy { getSharedPreferences("reviews", MODE_PRIVATE) }
    private fun text(value: String, size: Int, color: Int = Color.WHITE): TextView =
        TextView(this).apply {
            text = value
            setTextColor(color)
            textSize = size.toFloat()
            gravity = Gravity.CENTER_VERTICAL
            if (size >= 18) typeface = Typeface.DEFAULT_BOLD
        }
    private fun btn(value: String, primary: Boolean = false, action: () -> Unit): Button =
        Button(this).apply {
            text = value
            isAllCaps = false
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(4.dp,0,4.dp,0)
            setTextColor(if (primary) ink else Color.WHITE)
            background = android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33444444),
                GradientDrawable().also {
                    it.cornerRadius = 14.dp.toFloat()
                    it.setColor(if (primary) lime else Color.rgb(34,49,49))
                }, null)
            setOnClickListener { action() }
        }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.statusBarColor = ink
        window.navigationBarColor = ink
        val root = LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setBackgroundColor(ink)
            setPadding(16.dp,10.dp,16.dp,14.dp)
        }
        fun row(h: Int, vararg parts: Pair<View,Float>) {
            val line = LinearLayout(this)
            parts.forEachIndexed { i,(v,weight) ->
                line.addView(v,LinearLayout.LayoutParams(0,-1,weight).apply { if (i>0) leftMargin = 8.dp })
            }
            root.addView(line,LinearLayout.LayoutParams(-1,h.dp).apply { bottomMargin=8.dp })
        }
        title = btn(sports[sport]+"  ▾") { chooseSport() }
        row(48, text("PRAKHAR",21,lime).apply { letterSpacing=.07f } to 1.5f, title to 1.4f, btn("History") { showHistory() } to 1f)
        task = text(labels[sport],24)
        row(48,task to 2.7f,btn("AR court") {
            pause()
            if (live) finishRun()
            camera?.unbindAll()
            startActivity(Intent(this,org.prakhar.field.ar.CourtActivity::class.java))
        } to 1f)
        view=FieldView(this).apply {
            contentDescription="Analysis image. Tap to set a fixed two-dimensional target."
            mark = { zone ->
                if (sport < 4) { target = zone; invalidate(); refresh() }
            }
        }
        root.addView(view,LinearLayout.LayoutParams(-1,0,1f).apply { topMargin=6.dp; bottomMargin=6.dp })
        scrub = SeekBar(this).apply {
            progressTintList=android.content.res.ColorStateList.valueOf(lime)
            thumbTintList=progressTintList
            contentDescription="Review sampled frames"
            setOnSeekBarChangeListener(object: SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(bar: SeekBar) = pause()
                override fun onStopTrackingTouch(bar: SeekBar) {}
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (fromUser && !live) show(progress)
                }
            })
        }
        root.addView(scrub,LinearLayout.LayoutParams(-1,48.dp))
        metrics = List(3) { text("—",18).apply { gravity=Gravity.CENTER } }
        row(48,*metrics.map { it to 1f }.toTypedArray())
        metrics[2].setOnClickListener {
            if (!running) {
                val events = when {
                    !save.isEnabled -> emptyList()
                    sport==4 -> cycleIndices(tracks)
                    view.target!=null -> entries(tracks,view.target!!).map { time -> tracks.indexOfFirst { it.time==time } }
                    else -> emptyList()
                }
                if (events.isNotEmpty()) {
                    pause()
                    show(events.firstOrNull { it>scrub.progress } ?: events.first())
                }
            }
        }
        status = text("",13,soft)
        root.addView(status,LinearLayout.LayoutParams(-1,50.dp))
        play = btn("Play") { if (playing) pause() else playTrack() }
        ghost = btn("Pin pose") {
            view.ghost = if (view.ghost == null) view.sample?.takeIf { it.points.isNotEmpty() } else null
            refresh()
        }
        save = btn("Save review") { saveReview() }
        row(48,play to 1f,ghost to 1f,save to 1.25f)
        start=btn("Live camera",true) {
            when {
                live -> finishRun()
                checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED -> openCamera()
                else -> permission.launch(Manifest.permission.CAMERA)
            }
        }
        row(54,start to 1f,btn("Import clip") { pause(); pick.launch(arrayOf("video/*")) } to 1f)
        setContentView(root)
        reset()
        if (intent.action==Intent.ACTION_VIEW) intent.data?.takeIf { it.scheme=="content" }?.let { openClip(it) }
    }
    private fun chooseSport() {
        pause()
        AlertDialog.Builder(this).setTitle("Choose a review").setItems(sports.toTypedArray()) { _, i ->
            sport=i
            title.text=sports[i]+"  ▾"
            task.text=labels[i]
            view.target=null
            view.ghost=null
            refresh()
        }.show()
    }
    private fun reset() {
        generation++
        camera?.unbindAll()
        pause()
        tracks.clear()
        thumbs.clear()
        view.apply { frame=null; sample=null; target=null; ghost=null; live=false; invalidate() }
        live=false
        running=false
        scrub.progress=0
        refresh()
        status.text="Live camera or a short clip. Processing stays on this phone."
    }
    private fun show(index: Int) {
        if (index !in tracks.indices) return
        view.frame=thumbs[index]
        view.sample=tracks[index]
        scrub.max=tracks.lastIndex
        scrub.progress=index
        refresh()
    }
    private fun append(bitmap: Bitmap, sample: Sample) {
        if (tracks.size==90) { tracks.removeAt(0); thumbs.removeAt(0) }
        tracks.add(sample)
        thumbs.add(bitmap)
        show(tracks.lastIndex)
    }
    private fun usable(s: Sample): Boolean = when (sport) {
        5 -> listOf(11,12,13,14,15,16).count { s.joint(it)!=null } >= 4
        4 -> s.knee()!=null
        else -> s.joint(27)!=null || s.joint(28)!=null
    }
    private fun refresh() {
        val visible=tracks.count(::usable)
        val ambiguous=tracks.any { it.multiple }
        val eligible=canReview(visible,tracks.size,ambiguous)
        val s=tracks.getOrNull(scrub.progress)
        view.sample=if ((running && !ambiguous) || eligible) s else null
        if (ambiguous) view.ghost=null
        start.text=if(live) "Stop & review" else "Live camera"
        play.text=if(playing) "Pause" else "Play"
        ghost.text=if(view.ghost!=null) "Unpin" else "Pin pose"
        fun View.enable(v:Boolean) { isEnabled=v; alpha=if(v) 1f else .45f }
        scrub.enable(!running && tracks.size>1)
        play.enable(!running && tracks.size>1)
        ghost.enable(view.ghost!=null || (view.sample!=null && s!=null && usable(s)))
        save.enable(!running && s!=null && usable(s) && eligible)
        val zone=view.target
        metrics[0].text=s?.let { String.format(Locale.US,"%.2f s",it.time/1000.0) } ?: "Time"
        metrics[1].text=if(tracks.isEmpty()) "Visible" else "$visible/${tracks.size} seen"
        metrics[2].text=when {
            sport==5 -> "Upper body"
            sport==4 && !eligible -> "— cycles"
            zone!=null && !eligible -> "— entries"
            sport==4 -> "${cycleIndices(tracks).size} cycles"
            zone!=null -> "${entries(tracks,zone).size} entries"
            else -> view.sample?.knee()?.let { "$it° knee" } ?: "— knee"
        }
        view.invalidate()
        status.text=when {
            s==null -> "Open a clip or start the camera to review movement."
            ambiguous -> "Multiple people detected. Isolate one athlete and retake."
            !running && !eligible -> "Too few usable samples. Retake with one athlete clearly in view."
            !usable(s) -> "No clear ${if (sport==5) "upper body" else "leg view"}. Reframe or choose another sample."
            view.ghost!=null -> "Blue is the pinned pose. Compare only from a fixed camera."
            sport==5 -> "Review visible arm movement. No lower-body score."
            sport==4 -> "Estimated from this clip’s angle range. Tap the count to review."
            zone==null -> "Tap the image to mark a fixed target for ankle entries."
            else -> "2D entries only. Tap the count to replay or the image to move the target."
        }
    }
    private fun finishRun() {
        generation++
        camera?.unbindAll()
        live=false
        view.live=false
        running=false
        refresh()
    }
    private fun pause() {
        playing=false
        play.text="Play"
        view.removeCallbacks(step)
    }
    private val step=object : Runnable {
        override fun run() {
            if (!playing) return
            val i=scrub.progress
            if(i>=tracks.lastIndex) { pause(); return }
            show(i+1)
            schedule()
        }
    }
    private fun schedule() {
        val i=scrub.progress
        if (i>=tracks.lastIndex) pause()
        else view.postDelayed(step,(tracks[i+1].time-tracks[i].time).coerceIn(40,2000))
    }
    private fun playTrack() {
        if(scrub.progress==tracks.lastIndex) show(0)
        playing=true
        refresh()
        schedule()
    }
    private fun fail(id: Int, reason: String) = runOnUiThread {
        if(generation==id) { reset(); status.text=reason; android.util.Log.i("FieldQA","Source unavailable") }
    }
    private fun openCamera() {
        reset()
        val id=generation
        clipSource=false
        running=true
        live=true
        view.live=true
        refresh()
        status.text="Starting rear camera…"
        val request=ProcessCameraProvider.getInstance(this)
        request.addListener({
            if(generation!=id) return@addListener
            try {
                val provider=request.get()
                camera=provider
                val analysis=ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                val startTime=SystemClock.elapsedRealtime()
                analysis.setAnalyzer(executor) { image ->
                    try {
                        if(generation!=id) return@setAnalyzer
                        val time=SystemClock.elapsedRealtime()-startTime
                        val source=image.toBitmap()
                        val rotate=Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) }
                        val upright=Bitmap.createBitmap(source,0,0,source.width,source.height,rotate,true)
                        val bitmap=scale(upright)
                        val sample=engine.value.analyse(bitmap,time)
                        runOnUiThread { if(generation==id) append(bitmap,sample) }
                    } catch(e: Exception) { fail(id,"Camera analysis stopped. Try a local clip.") }
                    finally { image.close() }
                }
                provider.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,analysis)
            } catch(e: Exception) { fail(id,"Rear camera unavailable. Try importing a clip.") }
        },ContextCompat.getMainExecutor(this))
    }
    private fun scale(b:Bitmap):Bitmap {
        val ratio=min(1f,416f/max(b.width,b.height))
        return Bitmap.createScaledBitmap(b,(b.width*ratio).roundToInt().coerceAtLeast(1),
            (b.height*ratio).roundToInt().coerceAtLeast(1),true)
    }
    private fun openClip(uri: Uri) {
        reset()
        val id=generation
        running=true
        clipSource=true
        status.text="Opening local video…"
        executor.execute {
            val decoder=MediaMetadataRetriever()
            try {
                decoder.setDataSource(this,uri)
                val duration=decoder.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
                require(duration>0 && decoder.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)=="yes")
                val index=readIndex(this,uri)
                for((number,pts) in index.withIndex()) {
                    if (generation!=id) return@execute
                    val raw=decoder.getScaledFrameAtTime(pts,MediaMetadataRetriever.OPTION_CLOSEST,416,416)
                        ?: throw IllegalArgumentException("Missing frame")
                    val bitmap=if(raw.config==Bitmap.Config.ARGB_8888) raw else raw.copy(Bitmap.Config.ARGB_8888,false)
                    val proposed=imported.value.analyse(bitmap,pts/1000)
                    val sample=if(number % 12 == 0 && imported.value.separatedPeople(bitmap))
                        proposed.copy(points=emptyList(), multiple=true) else proposed
                    runOnUiThread {
                        if(generation==id) {
                            append(bitmap,sample)
                            status.text="Sampling clip on device · ${100*(number+1)/index.size}%"
                        }
                    }
                }
                runOnUiThread {
                    if(generation==id) {
                        finishRun()
                        show(tracks.indexOfFirst(::usable).coerceAtLeast(0))
                        if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) {
                            android.util.Log.i("FieldQA","samples=${tracks.size} usable=${tracks.count(::usable)} eligible=${save.isEnabled} multiple=${tracks.count { it.multiple }} cycles=${cycleIndices(tracks).size} size=${thumbs.first().width}x${thumbs.first().height}")
                        }
                        if (duration>15000) status.text = "Only the first 15 seconds were sampled. Check visibility."
                    }
                }
            } catch(e: Exception) { fail(id,"Cannot analyse this clip. Try a local H.264 MP4 with a video track.") }
            finally { runCatching { decoder.release() } }
        }
    }
    private fun saveReview() {
        pause()
        val summary = "${if (clipSource) "Clip" else "Camera"} · ${sports[sport]} · ${metrics[1].text} · ${metrics[2].text}\nSample at ${metrics[0].text} · ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date())}"
        AlertDialog.Builder(this).setTitle("Save observation?").setMessage("$summary\n\nConfirm that one athlete is visible throughout. Only this summary is saved on this phone. Video and landmarks stay in memory.")
            .setPositiveButton("Save") { _,_ ->
                history.edit().putString(System.currentTimeMillis().toString(),summary).apply()
                status.text="Saved on this phone. Open History to review or delete."
            }.setNegativeButton("Cancel",null).show()
    }
    private fun showHistory() {
        pause()
        val rows=history.all.toSortedMap(reverseOrder())
        val dialog=AlertDialog.Builder(this).setTitle("Local observations")
        if(rows.isEmpty()) dialog.setMessage("No observations saved yet.")
        else dialog.setItems(rows.values.map { it.toString() }.toTypedArray()) { _, i ->
            AlertDialog.Builder(this).setTitle("Delete observation?").setMessage(rows.values.elementAt(i).toString())
                .setPositiveButton("Delete") { _,_ -> history.edit().remove(rows.keys.elementAt(i)).apply() }
                .setNegativeButton("Keep",null).show()
        }
        dialog.setNegativeButton("Close",null).show()
    }
    override fun onStop() {
        pause()
        if(live) finishRun()
        super.onStop()
    }
    override fun onDestroy() {
        generation++
        camera?.unbindAll()
        executor.execute {
            if(engine.isInitialized()) engine.value.close()
            if(imported.isInitialized()) imported.value.close()
        }
        executor.shutdown()
        super.onDestroy()
    }
}
