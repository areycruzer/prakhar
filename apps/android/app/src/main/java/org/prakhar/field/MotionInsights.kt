package org.prakhar.field

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import org.prakhar.field.development.DevelopmentUi
import org.prakhar.field.development.cyan
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private fun seconds(value: Double) = String.format(Locale.US, "%.2f s", value)
private fun degrees(value: Double?) = value?.let { "${it.roundToInt()}°" } ?: "—"

object MotionInsights {
    fun show(activity: Activity, samples: List<Sample>, sport: Int, initialIndex: Int, onSelect: (Int) -> Unit) {
        val report = MotionAnalytics.analyse(samples, sport)
        val dialog = Dialog(activity, android.R.style.Theme_Material_NoActionBar)
        val times = samples.map { it.time }
        val pairs = report.traces.chunked(2).filter { pair -> pair.any { it.median != null } }
        val names = pairs.map { it.first().name.removePrefix("Left ").replaceFirstChar(Char::uppercaseChar) }
        var current = initialIndex.coerceIn(0, samples.lastIndex.coerceAtLeast(0))
        var selected = 0
        with(DevelopmentUi(activity)) {
            val root = column().apply {
                setBackgroundColor(ink)
                setPadding(dp(16), dp(10), dp(16), 0)
                place(row(text("Motion analysis", 21, bold = true) to 3f,
                    button("Back") { dialog.dismiss() } to 1f), 0)
            }
            val content = column().apply { setPadding(0, 0, 0, dp(30)) }
            val scroller = ScrollView(activity).apply { addView(content) }
            root.addView(scroller, LinearLayout.LayoutParams(-1, 0, 1f))

            fun LinearLayout.coverage() {
                heading("Tracking coverage")
                report.traces.chunked(2).forEach { group ->
                    val joint = group.first().name.removePrefix("Left ").replaceFirstChar(Char::uppercaseChar)
                    val left = (group[0].coverage * 100).roundToInt()
                    val right = (group[1].coverage * 100).roundToInt()
                    place(row(text(joint, 14) to 1.4f, text("L $left%", 13, lime) to .8f,
                        text("R $right%", 13, cyan) to .8f))
                }
                caption("Visibility is the share of sampled frames with all required landmarks. Each summary needs at least five clear samples and half the window.")
            }

            fun render(): Unit = with(content) section@{
                removeAllViews()
                caption(report.message)
                if (pairs.isEmpty()) {
                    if (report.traces.isNotEmpty()) coverage()
                    return@section
                }
                val pair = pairs[selected]
                val elapsed = times.last() - times.first()
                caption("${samples.size} samples  ·  ${seconds(elapsed / 1000.0)} window  ·  2D projection", cyan)
                val frequency = (times.size - 1) * 1000.0 / elapsed
                val gap = times.zipWithNext { a, b -> b - a }.max()
                caption(String.format(Locale.US, "%.1f samples/s   ·   Largest time step %d ms", frequency, gap))
                place(button("Joint   ·   ${names[selected]}   ▾") {
                    AlertDialog.Builder(activity).setTitle("Choose a trace")
                        .setItems(names.toTypedArray()) { _, which ->
                            selected = which
                            render()
                            scroller.scrollTo(0, 0)
                        }.show()
                })
                place(row(text("Left  ·  solid", 13, lime, true) to 1f,
                    text("Right  ·  markers", 13, cyan, true) to 1f))
                val chart = AngleChart(activity, times, pair, current)
                addView(chart, LinearLayout.LayoutParams(-1, dp(168)).apply { topMargin = dp(10) })
                val reading = text("", 15, bold = true)
                place(reading, 0)
                fun update(index: Int) {
                    current = index
                    chart.cursor = index
                    val t = seconds(times[index] / 1000.0)
                    val left = degrees(pair[0].reading(index))
                    val right = degrees(pair[1].reading(index))
                    reading.text = "$t    ·    Left $left    ·    Right $right"
                }
                update(current)
                val slider = SeekBar(activity).apply {
                    contentDescription = "Sample time within the trace"
                    progressTintList = ColorStateList.valueOf(lime)
                    thumbTintList = progressTintList
                    max = 10000
                    progress = ((times[current] - times.first()).toDouble() / elapsed * max).roundToInt()
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                            if (!fromUser) return
                            val position = elapsed.toDouble() * progress / bar.max
                            update(times.indices.minBy { abs((times[it] - times.first()) - position) })
                        }
                        override fun onStartTrackingTouch(bar: SeekBar) = Unit
                        override fun onStopTrackingTouch(bar: SeekBar) = Unit
                    })
                }
                addView(slider, LinearLayout.LayoutParams(-1, dp(48)))
                place(button("Open selected frame", true) {
                    dialog.dismiss()
                    onSelect(current)
                }, 0)
                val columns = pair.mapIndexed { index, trace ->
                    column().apply {
                        background = panel()
                        setPadding(dp(12), dp(12), dp(12), dp(14))
                        place(text(if (index == 0) "Left" else "Right", 15, if (index == 0) lime else cyan, true), 0)
                        caption("${trace.visible}/${samples.size} visible")
                        if (trace.median == null) {
                            caption("More visible samples needed")
                        } else {
                            place(text(degrees(trace.span), 27, bold = true))
                            caption("Trimmed span")
                            caption("${degrees(trace.low)} – ${degrees(trace.high)}")
                            caption("Median  ${degrees(trace.median)}")
                            trace.rate?.let { caption("Rate  ${degrees(it)}/s") }
                            if (trace.cycleIntervals.isNotEmpty()) {
                                caption("Return intervals")
                                copy(trace.cycleIntervals.joinToString("  ·  ") { seconds(it) })
                            }
                        }
                    }
                }
                place(row(columns[0] to 1f, columns[1] to 1f), 14)
                coverage()
                caption("Tilt uses the downward screen axis. Span removes the outer 10% on each end, at least one sample each. Rate is the median absolute change per second across three-sample windows with enough continuous data.")
                if (sport == 4) caption("Return intervals use consecutive detected cycles on the same knee. Gaps over 0.5 seconds or missing detections break the interval.")
            }
            render()
            dialog.setContentView(root)
            dialog.show()
        }
    }
}

private fun AngleTrace.reading(index: Int): Double? = if (median == null) null else points[index]

private class AngleChart(
    context: Context,
    private val times: List<Long>,
    private val pair: List<AngleTrace>,
    initialIndex: Int
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density
    private val colors = intArrayOf(lime, cyan)
    private val span = times.last() - times.first()
    var cursor = initialIndex
        set(value) {
            field = value
            invalidate()
        }

    init {
        contentDescription = "Projected angle in degrees over elapsed seconds. Solid line for left, dotted markers for right."
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val left = 38f * density
        val right = width - 8f * density
        val top = 10f * density
        val bottom = height - 30f * density
        fun x(i: Int) = left + (right - left) * (times[i] - times.first()) / span
        fun y(angle: Double) = bottom - (bottom - top) * (angle.toFloat() / 180)
        paint.textSize = 11f * density
        paint.strokeWidth = density
        paint.textAlign = Paint.Align.RIGHT
        for (level in 0..180 step 45) {
            val y = y(level.toDouble())
            paint.color = soft
            canvas.drawText("$level°", left - 7f * density, y + 4f * density, paint)
            paint.alpha = 55
            canvas.drawLine(left, y, right, y, paint)
        }
        paint.color = soft
        canvas.drawText(seconds(span / 1000.0), right, bottom + 20f * density, paint)
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("0 s", left, bottom + 20f * density, paint)
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("Elapsed", (right + left) * .5f, bottom + 20f * density, paint)
        canvas.drawLine(x(cursor), top, x(cursor), bottom, paint)
        pair.forEachIndexed { side, trace ->
            if (trace.median == null) return@forEachIndexed
            paint.color = colors[side]
            paint.strokeWidth = (if (side == 0) 2.3f else 1.3f) * density
            for (i in times.indices) {
                val angle = trace.points[i] ?: continue
                val before = trace.points.getOrNull(i - 1)
                if (before != null && times[i] - times[i - 1] <= MotionAnalytics.MAX_GAP_MS) {
                    canvas.drawLine(x(i - 1), y(before), x(i), y(angle), paint)
                }
                val radius = if (i == cursor) 5f else if (side == 0) 1.2f else 2.1f
                canvas.drawCircle(x(i), y(angle), radius * density, paint)
            }
        }
    }
}
