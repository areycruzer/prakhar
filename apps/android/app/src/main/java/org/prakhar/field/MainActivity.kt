package org.prakhar.field

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.*
import android.widget.*
import android.app.AlertDialog
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import java.io.File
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
    private var currentUri: Uri? = null
    private var automaticReference: Review? = null
    private var aligned = emptyMap<Int, Int>()
    private var comparePhase = false
    private var marks = PhaseMarks()
    private var capture: VideoCapture<Recorder>? = null
    private var recording: Recording? = null
    private var finalizing = false
    private var storing = false
    private var activeReviewId: String? = null
    private val archive by lazy { ReviewArchive(this) }
    private lateinit var record: Button
    private lateinit var readiness: View
    private lateinit var framing: CheckBox
    private lateinit var steady: CheckBox
    private lateinit var reviewRow: View
    private lateinit var metricRow: View
    private lateinit var importButton: Button
    private val stageLabels = listOf("Setup", "Capture", "Review", "Saved")
    private lateinit var stages: List<TextView>
    private lateinit var coverage: ProgressBar
    private var shownStage = -1
    private val arReview = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val evidence = result.data?.getStringExtra("evidence_ref")
        if (result.resultCode == RESULT_OK && evidence != null) launchSport("badminton", evidence)
    }
    private var running = false
    private var playing = false
    private var sport = 0
    private val tracks = mutableListOf<Sample>()
    private val thumbs = mutableListOf<Bitmap>()
    private lateinit var view: FieldView
    private lateinit var status: TextView
    private lateinit var title: TextView
    private lateinit var task: TextView
    private lateinit var options: Button
    private lateinit var metrics: List<TextView>
    private lateinit var scrub: SeekBar
    private lateinit var start: Button
    private lateinit var play: Button
    private lateinit var ghost: Button
    private lateinit var save: Button
    private val sports = motionDrills.map { it.name }
    private val labels = motionDrills.map { it.focus }
    private val profile by lazy { PersonalProfile.load(this) }
    private val available by lazy { availableDrills(profile?.sportIds) }
    private var takeId = java.util.UUID.randomUUID().toString()
    private var priorHeader: ReviewHeader? = null
    private lateinit var insights: Button
    private var liveChoice = 0
    private val pick = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) openClip(uri)
    }
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) openCamera() else status.text = "Camera access declined. You can still import a clip."
    }
    private fun launchSport(id: String? = null, evidence: String? = null) {
        pause()
        startActivity(Intent().setClassName(this, "org.prakhar.field.sports.SportsActivity")
            .putExtra("sport_id", id).putExtra("evidence_ref", evidence))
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
                    it.setColor(if (primary) lime else Color.rgb(41, 42, 68))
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
        var rowHost = root
        fun row(h: Int, vararg parts: Pair<View,Float>): LinearLayout {
            val line = LinearLayout(this)
            parts.forEachIndexed { i,(v,weight) ->
                line.addView(v,LinearLayout.LayoutParams(0,-1,weight).apply { if (i>0) leftMargin = 8.dp })
            }
            rowHost.addView(line,LinearLayout.LayoutParams(-1,h.dp).apply { bottomMargin=8.dp })
            return line
        }
        val compact = resources.configuration.screenWidthDp < 370 ||
            resources.configuration.fontScale > 1.15f
        fun Button.fitLabel() = apply {
            maxLines=1
            setAutoSizeTextTypeUniformWithConfiguration(10,13,1,android.util.TypedValue.COMPLEX_UNIT_SP)
        }
        sport = when (intent.getStringExtra("home_action")) {
            "squat" -> 4
            "samarth" -> 5
            else -> available.first()
        }
        row(48, text("Gati Lab",if(compact) 15 else 18,lime)
            .apply { letterSpacing=.02f; maxLines=1; typeface=Typeface.DEFAULT_BOLD } to 1.24f,
            btn("Sports") { launchSport() }.fitLabel() to .9f,
            btn("Athletes") { startActivity(Intent().setClassName(this, "org.prakhar.field.development.DevelopmentActivity")) }.fitLabel() to 1.07f,
            btn("History") { showHistory() }.fitLabel() to .97f)
        title = btn(sports[sport]+"  ▾") { chooseSport() }.fitLabel()
        task = text(labels[sport],if(compact) 15 else 19).apply { maxLines=2 }
        row(48, task to 1.55f, title to 1.18f, btn("AR court", action = ::openCourt).fitLabel().apply { if (0 !in available) visibility=View.GONE } to 1f)
        val landscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        stages = stageLabels.map { label ->
            text(label, 12, soft).apply {
                gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                setAutoSizeTextTypeUniformWithConfiguration(9, 12, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
            }
        }
        if (!landscape) row(30, *stages.map { it to 1f }.toTypedArray())
        view=FieldView(this).apply {
            contentDescription="Analysis image. Tap to set a fixed two-dimensional target."
            mark = { zone ->
                if (sport < 4) { activeReviewId = null; target = zone; invalidate(); refresh() }
            }
        }
        val cameraLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(view, LinearLayout.LayoutParams(-1, -1))
        }
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val work = LinearLayout(this).apply {
            orientation = if (landscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            addView(cameraLayout, if (landscape) LinearLayout.LayoutParams(0, -1, 1.2f)
                else LinearLayout.LayoutParams(-1, 0, 1f).apply { bottomMargin = 6.dp })
            val controls = ScrollView(this@MainActivity).apply { addView(panel) }
            addView(controls, if (landscape) LinearLayout.LayoutParams(0, -1, 1f).apply { leftMargin = 12.dp }
                else LinearLayout.LayoutParams(-1, -2))
        }
        root.addView(work, LinearLayout.LayoutParams(-1, 0, 1f))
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
        rowHost = panel
        if (landscape) row(30, *stages.map { it to 1f }.toTypedArray())
        fun readinessCheck(label: String) = CheckBox(this).apply {
            text = label
            setTextColor(Color.WHITE)
            setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
            maxLines = 2
            buttonTintList = android.content.res.ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(lime, soft)
            )
            setPadding(5.dp, 0, 0, 0)
        }
        steady = readinessCheck("Phone steady")
        framing = readinessCheck("")
        readiness = row(48, steady to 1f, framing to 1.15f)
        panel.addView(scrub,LinearLayout.LayoutParams(-1,48.dp))
        metrics = List(3) {
            text("—",18).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                setAutoSizeTextTypeUniformWithConfiguration(10, 18, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
            }
        }
        metricRow = row(39, *metrics.map { it to 1f }.toTypedArray())
        coverage = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            progressTintList = android.content.res.ColorStateList.valueOf(lime)
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(57, 58, 88))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        panel.addView(coverage, LinearLayout.LayoutParams(-1, 7.dp))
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
        panel.addView(status,LinearLayout.LayoutParams(-1,-2).apply { topMargin=4.dp; bottomMargin=9.dp })
        status.minHeight = 41.dp
        play = btn("Play") { if (playing) pause() else playTrack() }
        ghost = btn("Pin pose") {
            if (automaticReference != null) {
                automaticReference = null
                view.ghost = null
                refresh()
                return@btn
            }
            view.ghost = if (view.ghost == null) view.sample?.takeIf { it.points.isNotEmpty() } else null
            refresh()
        }
        save = btn("Save review") { saveReview() }
        reviewRow = row(48,play to 1f,ghost to 1f,save to 1.25f)
        record = btn("Record video") { toggleRecording() }.apply { visibility=View.GONE }
        options = btn("Tools") { tools() }
        insights = btn("Analytics", true) {
            if (live) {
                val choices = MotionAnalytics.liveOptions(sport).toTypedArray()
                AlertDialog.Builder(this).setTitle("Live joint readout").setSingleChoiceItems(choices, liveChoice) { dialog, index ->
                    liveChoice = index
                    dialog.dismiss()
                    refresh()
                }.show()
                return@btn
            }
            pause()
            MotionInsights.show(this, tracks.toList(), sport, scrub.progress) { show(it) }
        }
        insights.fitLabel()
        row(48,options to 1f, insights to 1f, record.fitLabel() to 1f)
        start=btn("Live camera",true) {
            when {
                live && recording != null -> { toggleRecording() }
                live && !finalizing -> finishRun()
                running || finalizing -> { reset(); status.text="Analysis cancelled." }
                checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED -> openCamera()
                else -> permission.launch(Manifest.permission.CAMERA)
            }
        }
        importButton = btn("Import clip") { pause(); pick.launch(arrayOf("video/*")) }
        row(54,start to 1f,importButton to 1f)
        if(landscape) {
            val sources=panel.getChildAt(panel.childCount-1)
            panel.removeView(sources)
            panel.addView(sources,0)
            val tools=panel.getChildAt(panel.childCount-1)
            panel.removeView(tools)
            panel.addView(tools,1)
        }
        setContentView(root)
        reset()
        if (state == null) {
            val review = intent.getStringExtra("personal_review_id")
            if (review != null && profile != null && intent.action != Intent.ACTION_VIEW) {
                val token = generation
                executor.execute {
                    val row = archive.list().find { it.id == review && it.profileId == profile?.id }
                    runOnUiThread {
                        if (!isDestroyed && generation == token) {
                            if (row != null) openReview(row) else status.text = "This review is unavailable."
                        }
                    }
                }
            } else if (intent.action == Intent.ACTION_VIEW) {
                intent.data?.takeIf { it.scheme == "content" }?.let { openClip(it) }
            } else when (intent.getStringExtra("home_action")) {
                "ar" -> openCourt()
                "history" -> showHistory()
                "import" -> importButton.performClick()
            }
        }
        if (state==null) executor.execute {
            val expire=System.currentTimeMillis()-24*60*60*1000L
            cacheDir.listFiles()?.filter { it.name.startsWith("review-copy-") || it.name.startsWith("replay-") || it.name.startsWith("take-") }
                ?.filter { it.lastModified()<expire }?.forEach { it.delete() }
        }
    }
    private fun openCourt() {
        pause()
        if (live) finishRun()
        camera?.unbindAll()
        arReview.launch(Intent(this, org.prakhar.field.ar.CourtActivity::class.java))
    }

    private fun updateStage() {
        val stage = when {
            running || finalizing -> 1
            tracks.isEmpty() -> 0
            activeReviewId != null -> 3
            else -> 2
        }
        if (stage == shownStage) return
        shownStage = stage
        stages.forEachIndexed { i, label ->
            val name = stageLabels[i]
            val complete = i < stage || stage == 3
            label.text = if (complete) "✓  $name" else name
            label.contentDescription = when {
                complete -> "$name complete"
                i == stage -> "Current step, $name"
                else -> name
            }
            label.setTextColor(when {
                complete -> lime
                i == stage -> Color.WHITE
                else -> soft
            })
            label.background = GradientDrawable().apply {
                cornerRadius = 9.dp.toFloat()
                setColor(when {
                    complete -> Color.rgb(48, 61, 43)
                    i == stage -> Color.rgb(85, 66, 182)
                    else -> Color.rgb(32, 33, 55)
                })
            }
        }
    }

    private fun chooseSport() {
        pause()
        AlertDialog.Builder(this).setTitle("Choose a review").setItems(available.map { sports[it] }.toTypedArray()) { _, position ->
            val i = available[position]
            if (sport != i || view.target != null || marks != PhaseMarks()) activeReviewId = null
            framing.isChecked = false
            sport=i
            liveChoice = 0
            title.text=sports[i]+"  ▾"
            task.text=labels[i]
            view.target=null
            view.ghost=null
            automaticReference=null
            marks=PhaseMarks()
            refresh()
        }.show()
    }
    private fun reset() {
        takeId = java.util.UUID.randomUUID().toString()
        priorHeader = null
        generation++
        recording?.stop()
        recording=null
        capture=null
        finalizing=false
        val old = currentUri
        currentUri = null
        val temporary=old?.path?.let(::File)?.takeIf { old.scheme=="file" && it.parentFile==cacheDir && it.name.startsWith("take-") }
        if(temporary!=null) {
            temporary.delete()
            getSharedPreferences("capture-draft",MODE_PRIVATE).edit().remove("name").apply()
        }
        automaticReference=null
        activeReviewId=null
        aligned=emptyMap()
        comparePhase=false
        marks=PhaseMarks()
        camera?.unbindAll()
        pause()
        steady.isChecked = false
        framing.isChecked = false
        tracks.clear()
        thumbs.clear()
        view.apply { frame=null; sample=null; target=null; ghost=null; live=false; invalidate() }
        live=false
        running=false
        scrub.progress=0
        refresh()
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
        if (tracks.size==REVIEW_CAPACITY) { tracks.removeAt(0); thumbs.removeAt(0) }
        // Keep full analysis resolution at inference. Compact only the older replay thumbnails.
        if (thumbs.size >= 72) {
            // Downsample two at a time to avoid a single long pause when crossing the threshold.
            val first = minOf(2 * (thumbs.size - 72), thumbs.size - 24)
            for (old in first..minOf(first + 1, thumbs.size - 24)) {
                thumbs[old] = scale(thumbs[old], 192f)
            }
        }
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
        updateStage()
        val visible=tracks.count(::usable)
        val hasSamples = tracks.isNotEmpty()
        val reviewing = hasSamples && !running && !finalizing
        readiness.visibility = if (hasSamples || running || finalizing) View.GONE else View.VISIBLE
        if (readiness.visibility == View.VISIBLE) {
            framing.text = when (sport) {
                4 -> "Knees visible"
                5 -> "Arms visible"
                else -> "Feet visible"
            }
        }
        insights.visibility = if (reviewing || live) View.VISIBLE else View.GONE
        insights.text = if (live) "Live joint  ▾" else "Analytics"
        scrub.visibility = if (reviewing) View.VISIBLE else View.GONE
        metricRow.visibility = if (hasSamples) View.VISIBLE else View.GONE
        coverage.visibility = metricRow.visibility
        coverage.max = tracks.size.coerceAtLeast(1)
        coverage.progress = visible
        reviewRow.visibility = if (reviewing || (live && hasSamples)) View.VISIBLE else View.GONE
        play.visibility = if (reviewing) View.VISIBLE else View.GONE
        save.visibility = play.visibility
        importButton.visibility = if (running || finalizing) View.GONE else View.VISIBLE
        view.upperBodyOnly = sport == 5
        view.contentDescription = when {
            !hasSamples -> if (sport == 5) "Frame one athlete with arms and shoulders in view." else "Frame one athlete with feet in view."
            sport < 4 -> "Analysis image. Tap to set a fixed two-dimensional target."
            else -> "Movement review for ${sports[sport]}."
        }
        val ambiguous=tracks.any { it.multiple }
        val eligible=canReview(visible,tracks.size,ambiguous)
        val s=tracks.getOrNull(scrub.progress)
        view.sample=if ((running && !ambiguous) || eligible) s else null
        if (ambiguous) view.ghost=null
        start.text=when {
            finalizing -> "Finalizing…"
            recording!=null -> "Stop recording"
            live -> "Stop & review"
            running -> "Cancel analysis"
            else -> "Live camera"
        }
        record.visibility = if (live && capture != null && !finalizing) View.VISIBLE else View.GONE
        record.text = if (recording != null) "End video" else "Record video"
        view.recording = recording != null
        val ref = automaticReference
        if (ref != null) {
            val current = scrub.progress
            val match = if (comparePhase) aligned[current] else elapsedReferenceIndex(tracks, ref.samples, current)
            view.ghost = ref.samples.getOrNull(match ?: -1)
        }
        play.text=if(playing) "Pause" else "Play"
        ghost.text=if(view.ghost!=null || ref!=null) "Unpin" else "Pin pose"
        fun View.enable(v:Boolean) { isEnabled=v; alpha=if(v) 1f else .45f }
        scrub.enable(!running && tracks.size>1)
        play.enable(!running && tracks.size>1)
        ghost.enable(view.ghost!=null || (view.sample!=null && s!=null && usable(s)))
        save.enable(!running && !storing && s!=null && usable(s) && eligible)
        options.enable(!running || live)
        val zone=view.target
        metrics[0].text=s?.let { String.format(Locale.US,"%.2f s",it.time/1000.0) } ?: "Time"
        metrics[1].text=if(tracks.isEmpty()) "Visible" else "$visible/${tracks.size} seen"
        metrics[2].text=when {
            sport==5 -> "Upper body"
            sport==4 && !eligible -> "— cycles"
            sport==0 && recoveryDuration()!=null -> "${recoveryDuration()} s"
            zone!=null && !eligible -> "— entries"
            sport==4 -> "${cycleIndices(tracks).size} cycles"
            zone!=null -> "${entries(tracks,zone).size} entries"
            else -> view.sample?.knee()?.let { "$it° knee" } ?: "— knee"
        }
        view.invalidate()
        status.text=when {
            finalizing -> "Finalizing local video…"
            recording!=null && s==null -> "Recording without audio · 60 s limit"
            s==null && live -> "Waiting for the first camera frame…"
            s==null -> "On this phone · first 60 s of clips, latest 360 live samples."
            ambiguous -> "Multiple people detected. Isolate one athlete and retake."
            !running && !eligible -> "Too few usable samples. Retake with one athlete clearly in view."
            live && view.ghost == null -> MotionAnalytics.liveLabel(s, sport, liveChoice) + when {
                recording != null -> "  ·  REC 60 s max"
                tracks.size == REVIEW_CAPACITY -> "  ·  Last $REVIEW_CAPACITY samples"
                else -> "  ·  Live"
            }
            !usable(s) -> "No clear ${if (sport==5) "upper body" else "leg view"}. Reframe or choose another sample."
            ref!=null && comparePhase && view.ghost==null -> "Outside the confirmed phase. The reference is hidden."
            ref!=null && view.ghost!=null -> "${if (comparePhase) "Phase" else "Elapsed"} comparison · A ${metrics[0].text} / B ${"%.2f".format(Locale.US,view.ghost!!.time/1000.0)} s"
            view.ghost!=null -> "Blue is the pinned pose. Compare only from a fixed camera."
            sport >= 6 -> "Open Analytics to inspect joint movement. Confirm drill outcomes in Sports."
            sport==5 -> "Review visible arm movement. No lower-body score."
            sport==4 -> "Tap the cycle count to replay each detected movement."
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
                var firstTimestamp = -1L
                analysis.setAnalyzer(executor) { image ->
                    try {
                        if(generation!=id) return@setAnalyzer
                        val timestamp=image.imageInfo.timestamp
                        if(firstTimestamp<0) firstTimestamp=timestamp
                        val time=((timestamp-firstTimestamp)/1_000_000).coerceAtLeast(0)
                        val source=image.toBitmap()
                        val rotate=Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) }
                        val upright=Bitmap.createBitmap(source,0,0,source.width,source.height,rotate,true)
                        val bitmap=scale(upright)
                        val sample=engine.value.analyse(bitmap,time)
                        runOnUiThread { if(generation==id) append(bitmap,sample) }
                    } catch(e: Exception) { fail(id,"Camera analysis stopped. Try a local clip.") }
                    finally { image.close() }
                }
                val recorder = Recorder.Builder().setQualitySelector(QualitySelector.from(Quality.LOWEST)).build()
                val video = VideoCapture.withOutput(recorder)
                try {
                    provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, analysis, video)
                    capture=video
                } catch (_: IllegalArgumentException) {
                    provider.unbindAll()
                    provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, analysis)
                    capture=null
                    status.text="Tracking only. Video recording is unavailable with this camera configuration."
                }
                refresh()
            } catch(e: Exception) { fail(id,"Rear camera unavailable. Try importing a clip.") }
        },ContextCompat.getMainExecutor(this))
    }
    private fun scale(b:Bitmap, edge:Float = 416f):Bitmap {
        val ratio=min(1f,edge/max(b.width,b.height))
        return Bitmap.createScaledBitmap(b,(b.width*ratio).roundToInt().coerceAtLeast(1),
            (b.height*ratio).roundToInt().coerceAtLeast(1),true)
    }
    private fun toggleRecording() {
        val existing = recording
        if (existing != null) {
            existing.stop()
            finalizing=true
            refresh()
            return
        }
        val video = capture ?: return
        AlertDialog.Builder(this).setTitle("Record a local take?")
            .setMessage("Confirm everyone in the frame has agreed. Audio stays off. The take remains temporary until saved.")
            .setNegativeButton("Cancel",null).setPositiveButton("Record") { _, _ ->
                val file = File.createTempFile("take-", ".mp4", cacheDir)
                val id = generation
                try {
                    recording=video.output.prepareRecording(this, FileOutputOptions.Builder(file)
                        .setDurationLimitMillis(CLIP_LIMIT_US / 1000).build()).start(ContextCompat.getMainExecutor(this)) { event ->
                        if (event is VideoRecordEvent.Finalize) {
                            if (id != generation || isDestroyed) {
                                file.delete()
                                return@start
                            }
                            recording=null
                            finalizing=false
                            val usable = file.length()>0 && (!event.hasError() ||
                                event.error == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED ||
                                event.error == VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE)
                            if (usable) {
                                getSharedPreferences("capture-draft",MODE_PRIVATE).edit().putString("name",file.name).commit()
                                openClip(Uri.fromFile(file))
                            }
                            else { file.delete(); finishRun(); status.text="Recording could not be finalized. Camera observations remain available." }
                        }
                    }
                    refresh()
                    status.text="Recording to this device · 60 second limit"
                } catch (_: Exception) {
                    file.delete()
                    status.text="Recording could not start. Check available storage and try again."
                }
            }.show()
    }

    private fun openClip(uri: Uri) {
        reset()
        currentUri=uri
        val id=generation
        running=true
        clipSource=true
        refresh()
        status.text="Opening local video…"
        executor.execute {
            try {
                val index=readIndex(this,uri)
                var number=0
                ClipDecoder.read(this,uri,index,{ id!=generation }) { frame ->
                    val bitmap=frame.bitmap
                    val sample=imported.value.analyse(bitmap,frame.presentationUs/1000)
                    val checked=if(number % 12 == 0 && imported.value.separatedPeople(bitmap))
                        sample.copy(points=emptyList(), multiple=true, world=emptyList()) else sample
                    number++
                    val progress = number * 100 / index.size
                    runOnUiThread {
                        if(generation==id) {
                            append(bitmap,checked)
                            status.text="Analysing local clip · $progress%"
                        }
                    }
                }
                runOnUiThread {
                    if(generation==id && tracks.isNotEmpty()) {
                        finishRun()
                        show(tracks.indexOfFirst(::usable).coerceAtLeast(0))
                        android.util.Log.i("FieldQA","decoded=${tracks.size} usable=${tracks.count(::usable)} eligible=${save.isEnabled} multiple=${tracks.count { it.multiple }} cycles=${cycleIndices(tracks).size} size=${thumbs.first().width}x${thumbs.first().height}")
                    }
                }
            } catch(_: Exception) { fail(id,"Cannot decode this clip. Try a local H.264 MP4 with a video track.") }
        }
    }

    private fun tools() {
        pause()
        val actions = linkedMapOf<String, () -> Unit>()
        if (profile != null && !running) actions["My progress"] = {
            startActivity(Intent(this, PersonalProgressActivity::class.java))
        }
        actions["Assessment stations"] = {
            startActivity(Intent().setClassName(this,"org.prakhar.field.assessment.AssessmentActivity"))
        }
        actions["Samarth adaptive setup"] = {
            startActivity(Intent().setClassName(this,"org.prakhar.field.development.DevelopmentActivity").putExtra("org.prakhar.field.development.SAMARTH",true))
        }
        actions["Institution sync"] = {
            startActivity(Intent(this, org.prakhar.field.sync.FieldSyncActivity::class.java))
        }
        val draft=getSharedPreferences("capture-draft",MODE_PRIVATE).getString("name",null)
            ?.takeIf { it.matches(Regex("take-[A-Za-z0-9-]+\\.mp4")) }
            ?.let { File(cacheDir,it) }?.takeIf { it.isFile && it.path!=currentUri?.path }
        if(draft!=null) actions["Recover previous camera take"] = { openClip(Uri.fromFile(draft)) }
        currentUri?.let { uri -> actions["Play original video"] = {
            val playback = Intent(this, SourcePlayerActivity::class.java).setData(uri)
            playback.putExtra("position", tracks.getOrNull(scrub.progress)?.time ?: 0L)
            startActivity(playback)
        } }
        val sample=tracks.getOrNull(scrub.progress)
        if (sample != null && !running) {
            val reviewId = activeReviewId
            if(reviewId!=null && save.isEnabled) actions["Link estimate to an athlete"] = {
                val extra = Intent().setClassName(this,"org.prakhar.field.development.DevelopmentActivity")
                    .putExtra("evidence_ref","Motion review $reviewId · ${sample.time} ms")
                when {
                    sport == 4 -> extra.putExtra("metric","Completed motion cycles")
                        .putExtra("value",cycleIndices(tracks).size.toDouble()).putExtra("unit","cycles")
                    sport==0 && marks.valid(tracks.size) -> extra.putExtra("metric","Corner to base")
                        .putExtra("value",requireNotNull(recoveryDuration()).toDouble()).putExtra("unit","s")
                    view.target != null -> extra.putExtra("metric","Image-zone entry proposals")
                        .putExtra("value",entries(tracks,requireNotNull(view.target)).size.toDouble()).putExtra("unit","entries")
                    else -> sample.knee()?.let { extra.putExtra("metric","Projected knee angle")
                        .putExtra("value",it.toDouble()).putExtra("unit","deg") }
                }
                startActivity(extra)
            }
            if (sample.world.isNotEmpty() && view.sample != null) actions["Inspect estimated 3D pose"] = { showTwin(sample) }
            if (view.ghost == null || automaticReference != null) actions["Compare a saved session"] = { chooseReference() }
            if (automaticReference != null && sport in listOf(0,4)) actions["Switch elapsed / matched phase"] = {
                if (aligned.isEmpty()) status.text=if(sport==0) "Mark a corner contact and return on both comparable clips."
                    else "Phase alignment needs complete visible knee traces."
                else { comparePhase = !comparePhase; refresh() }
            }
            if(sport==0 && save.isEnabled) {
                actions["Mark outer-corner contact"] = {
                    marks = PhaseMarks(out=scrub.progress)
                    activeReviewId = null
                    refreshAlignment()
                    refresh()
                    status.text="Corner confirmed at ${metrics[0].text}. Advance to the base return."
                }
                if(marks.out?.let { scrub.progress>it }==true) actions["Mark confirmed return to base"] = {
                    marks=marks.copy(back=scrub.progress)
                    activeReviewId = null
                    refreshAlignment()
                    refresh()
                    status.text="Return confirmed · ${recoveryDuration()} s since corner contact."
                }
            }
            actions["Step back one sample"] = { show((scrub.progress-1).coerceAtLeast(0)) }
            actions["Step forward one sample"] = { show((scrub.progress+1).coerceAtMost(tracks.lastIndex)) }
            actions["Open as evidence in a sport"] = {
                val code=motionDrills[sport].id
                val source=if (clipSource) "Clip" else "Camera"
                val stamp=activeReviewId?.let { "Motion review $it · ${sample.time} ms" } ?: "$source · ${sample.time} ms · coach review"
                launchSport(code,stamp)
            }
            if (view.frame != null) actions["Calibrate a visible floor"] = { launchCalibration() }
        }
        AlertDialog.Builder(this).setTitle("Review tools").setItems(actions.keys.toTypedArray()) { _, i ->
            actions.values.elementAt(i).invoke()
        }.setNegativeButton("Close",null).show()
    }

    private fun showTwin(sample: Sample) {
        val twin = MotionTwin(this, sample.world)
        AlertDialog.Builder(this).setTitle("Estimated 3D pose")
            .setView(FrameLayout(this).apply { addView(twin, FrameLayout.LayoutParams(-1, 340.dp)) })
            .setNegativeButton("Back to frame",null).setNeutralButton("Rotate",null).create().apply {
                show()
                getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { twin.rotate() }
            }
    }

    private fun recoveryDuration(): String? {
        if(!marks.valid(tracks.size)) return null
        val milliseconds=tracks[requireNotNull(marks.back)].time-tracks[requireNotNull(marks.out)].time
        return String.format(Locale.US,"%.3f",milliseconds/1000.0)
    }

    private fun refreshAlignment() {
        val ref=automaticReference ?: return
        aligned=when(sport) {
            0 -> alignRecovery(tracks,ref.samples,marks,ref.marks)
            4 -> alignTraces(tracks.map { it.knee() },ref.samples.map { it.knee() })
            else -> emptyMap()
        }
    }

    private fun chooseReference() {
        val rows=archive.list().filter { it.sport==sport }
        if (rows.isEmpty()) {
            status.text="Save a comparable earlier take in this drill first."
            return
        }
        AlertDialog.Builder(this).setTitle("Same athlete, framing and drill?")
            .setItems(rows.map { it.title }.toTypedArray()) { _, i ->
                readReview(rows[i], referenceOnly = true) { ref ->
                    val a=tracks.firstOrNull()?.aspect ?: return@readReview
                    val b=ref.samples.first().aspect
                    if (abs(a/b-1f) > .03f) {
                        status.text="Reference needs the same camera framing and orientation."
                    } else {
                        automaticReference = ref
                        refreshAlignment()
                        comparePhase = false
                        refresh()
                        if (view.ghost!=null) status.text="Earlier take in cyan. Confirm the same fixed view and athlete."
                    }
                }
            }.setNegativeButton("Cancel",null).show()
    }

    private fun launchCalibration() {
        val bitmap=view.frame ?: return
        val file=File(cacheDir,"calibration-input.jpg")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG,90,it) }
        startActivity(Intent(this,CalibrationActivity::class.java).putExtra("time",metrics[0].text.toString()))
    }

    private fun saveReview() {
        if (storing) return
        pause()
        val source=if (clipSource) "Clip" else "Camera"
        val window = String.format(Locale.US, "%.2f s", (tracks.last().time - tracks.first().time) / 1000.0)
        val summary = "$source · ${sports[sport]} · ${metrics[2].text} · $window"
        val options = if (currentUri!=null) arrayOf("Retain sampled images","Retain original video privately")
            else arrayOf("Retain sampled images")
        val checked = BooleanArray(options.size)
        val owner = profile?.takeIf { sport in available }
        val include = CheckBox(this).apply {
            text = "Add to my progress"
            isChecked = owner != null && (priorHeader == null || priorHeader?.profileId == owner.id)
        }
        val setup = EditText(this).apply {
            hint = "Setup, e.g. side view, tripod A"
            contentDescription = "Setup tag"
            setSingleLine()
            filters = arrayOf(android.text.InputFilter.LengthFilter(72))
            setText(priorHeader?.setup.orEmpty())
            isEnabled = include.isChecked
        }
        include.setOnCheckedChangeListener { _, checkedNow -> setup.isEnabled = checkedNow }
        val dialog = AlertDialog.Builder(this).setTitle("Save review on this phone?")
        if (owner != null) dialog.setView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20.dp,4.dp,20.dp,0)
            addView(include)
            addView(TextView(context).apply { text = "For ${owner.name} · repeat the same setup tag to compare sessions." })
            addView(setup)
        })
        dialog
            .setMultiChoiceItems(options,checked) { _, i, value -> checked[i]=value }
            .setNegativeButton("Cancel",null).setPositiveButton("Save") { _,_ ->
                val profileId = owner?.id?.takeIf { include.isChecked }
                val setupTag = setup.text.toString().trim()
                val take = takeId
                val samples=tracks.toList()
                val frames=thumbs.toList()
                val target=view.target
                val cursor=scrub.progress
                val selection=sport
                val savedMarks=marks
                val originalGeneration=generation
                val video=currentUri?.takeIf { checked.getOrElse(1) { false } }
                storing=true
                refresh()
                executor.execute {
                    val result=runCatching { archive.save(summary,selection,source,samples,frames,target,cursor,checked[0],video,savedMarks,profileId,setupTag,take) }
                    runOnUiThread {
                        if (!isDestroyed) {
                            storing=false
                            val current = generation == originalGeneration && sport == selection &&
                                view.target == target && marks == savedMarks
                            if (current && result.isSuccess) {
                                priorHeader = result.getOrThrow()
                                activeReviewId = priorHeader?.id
                            }
                            refresh()
                            val message = if (result.isSuccess) "Saved locally. Open History to review or delete." else
                                "Could not save the selected evidence. Check storage or try landmarks only."
                            if (current) status.text = message
                            else Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }.show()
    }

    private fun readReview(row: ReviewHeader, referenceOnly: Boolean = false, apply: (Review) -> Unit) {
        status.text="Opening saved review…"
        val id=generation
        executor.execute {
            val result=runCatching { archive.load(row,referenceOnly) }
            runOnUiThread {
                if(id==generation && !isDestroyed) result.fold(apply) { status.text="This review could not be opened." }
            }
        }
    }

    private fun openReview(row: ReviewHeader) = readReview(row) { saved ->
        reset()
        priorHeader = saved.header
        takeId = saved.header.takeId
        currentUri=saved.video
        activeReviewId=saved.header.id
        clipSource=saved.header.source=="Clip"
        sport=saved.header.sport.coerceIn(sports.indices)
        title.text=sports[sport]+"  ▾"
        task.text=labels[sport]
        tracks.addAll(saved.samples)
        thumbs.addAll(saved.frames)
        view.target=saved.target
        marks=saved.marks
        show(saved.cursor.coerceIn(tracks.indices))
    }

    private fun showHistory() {
        pause()
        val rows=archive.list()
        val legacy=history.all.toSortedMap(reverseOrder())
        val choices=rows.map { it.title }+legacy.values.map { it.toString() }
        val dialog=AlertDialog.Builder(this).setTitle("Local reviews")
        if(choices.isEmpty()) dialog.setMessage("No reviews saved yet.")
        else dialog.setItems(choices.toTypedArray()) { _, i ->
            val row=rows.getOrNull(i)
            AlertDialog.Builder(this).setTitle(choices[i])
                .setPositiveButton(if(row!=null) "Open" else "Keep") { _,_ ->
                    if(row!=null) openReview(row)
                }.setNeutralButton("Delete") { _,_ ->
                    AlertDialog.Builder(this).setTitle("Delete this review and its private evidence?")
                        .setNegativeButton("Keep",null).setPositiveButton("Delete") { _,_ ->
                            if(row!=null) {
                                if (activeReviewId == row.id) reset()
                                executor.execute { archive.delete(row) }
                            } else history.edit().remove(legacy.keys.elementAt(i-rows.size)).apply()
                        }.show()
                }.setNegativeButton("Close",null).show()
        }
        dialog.setNegativeButton("Close",null).show()
    }
    override fun onStop() {
        pause()
        if(live && recording == null) finishRun()
        else if (live) recording?.stop()
        super.onStop()
    }
    override fun onDestroy() {
        generation++
        recording?.stop()
        camera?.unbindAll()
        executor.execute {
            if(engine.isInitialized()) engine.value.close()
            if(imported.isInitialized()) imported.value.close()
        }
        executor.shutdown()
        super.onDestroy()
    }
}
