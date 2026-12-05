package org.prakhar.field.sports

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.roundToInt

private val lineColor = Color.rgb(64, 98, 97)
private val boardColor = Color.rgb(15, 38, 38)
private val lime = Color.rgb(194, 248, 98)
private val cyan = Color.rgb(104, 225, 229)
private val amber = Color.rgb(255, 188, 100)

internal class BounceMap(
    context: Context,
    private val points: List<Values>,
    private val onTap: ((Double, Double) -> Unit)? = null
) : View(context) {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val count = points.count { !it["x"].isNullOrEmpty() && !it["y"].isNullOrEmpty() }
    private val area = RectF()
    private val dp = resources.displayMetrics.density

    init {
        contentDescription = "First-bounce map, $count marked deliveries. " +
            if (onTap != null) "Tap the pitch to instead set a new mark, or enter both coordinates below." else "Recorded marks are coaching evidence."
        isClickable = onTap != null
    }

    override fun onDraw(canvas: Canvas) {
        val inset = 12 * dp
        area.set(inset, inset, width - inset, height - inset)
        ink.style = Paint.Style.FILL
        ink.color = boardColor
        canvas.drawRoundRect(area, 16 * dp, 16 * dp, ink)
        val left = area.left
        val top = area.top
        val w = area.width()
        val h = area.height()
        ink.color = Color.argb(50, 194, 248, 98)
        canvas.drawRect(left+w*.30f, top+h*.23f, left+w*.65f, top+h*.77f, ink)
        ink.strokeWidth = dp
        for (p in 1..3) {
            ink.color = lineColor
            canvas.drawLine(left+w*p/4, top, left+w*p/4, area.bottom, ink)
            canvas.drawLine(left, top+h*p/4, area.right, top+h*p/4, ink)
        }
        ink.style = Paint.Style.STROKE
        ink.color = lime
        canvas.drawRect(left+w*.30f, top+h*.23f, left+w*.65f, top+h*.77f, ink)
        ink.style = Paint.Style.FILL
        for (row in points) {
            if (row["x"].isNullOrEmpty() || row["y"].isNullOrEmpty()) continue
            ink.color = when (row["call"]) { "Inside" -> lime; "Outside" -> amber; else -> cyan }
            val x = left + w * (row.n("x") / 100).toFloat()
            val y = top + h * (row.n("y") / 100).toFloat()
            canvas.drawCircle(x, y, 4 * dp, ink)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = onTap ?: return super.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_DOWN) return true
        if (event.actionMasked == MotionEvent.ACTION_UP && area.contains(event.x, event.y)) {
            performClick()
            val x = ((event.x - area.left) / area.width() * 1000).roundToInt() / 10.0
            val y = ((event.y - area.top) / area.height() * 1000).roundToInt() / 10.0
            action(x, y)
        }
        return true
    }

    override fun performClick() = super.performClick()
}

internal class RecoveryCourt(context: Context, rows: List<Values>) : View(context) {
    private val density = resources.displayMetrics.density
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val court = RectF()
    private val results = corners.map { corner ->
        val selected = rows.filter { it["corner"] == corner }
        val reviewed = selected.filter { it["call"] == "Reviewed" }
        val onTime = reviewed.count { it.n("duration") <= it.n("deadline") }
        Triple(onTime, reviewed.size, selected.size - reviewed.size)
    }

    init {
        contentDescription = corners.zip(results).joinToString(". ") { (corner, result) ->
            "$corner, ${result.first} of ${result.second} on time, ${result.third} unresolved"
        }
    }

    override fun onDraw(canvas: Canvas) {
        val inset = 12 * density
        court.set(inset, inset, width - inset, height - inset)
        pen.color = boardColor
        canvas.drawRoundRect(court, inset, inset, pen)
        val w = court.width()
        val h = court.height()
        pen.strokeWidth = 2 * density
        pen.color = lineColor
        canvas.drawLine(width / 2f, court.top, width / 2f, court.bottom, pen)
        for (band in 1..2) canvas.drawLine(court.left, court.top + band * h / 3, court.right, court.top + band * h / 3, pen)
        pen.color = cyan
        canvas.drawCircle(width / 2f, height / 2f, 5 * density, pen)
        pen.textAlign = Paint.Align.CENTER
        pen.typeface = android.graphics.Typeface.DEFAULT_BOLD
        for ((i, score) in results.withIndex()) {
            val x = court.left + w * if (i % 2 == 0) .25f else .75f
            val y = court.top + h / 6 + h / 3 * (i / 2)
            pen.color = when {
                score.second == 0 -> cyan
                score.first == score.second -> lime
                else -> amber
            }
            pen.textSize = 16 * density
            canvas.drawText(if (score.second == 0) "—" else "${score.first} / ${score.second}", x, y, pen)
            pen.textSize = 11 * density
            pen.color = Color.rgb(179, 208, 200)
            canvas.drawText(corners[i], x, y + 15 * density, pen)
        }
    }
}

internal class PossessionPitch(context: Context, private val record: Values) : View(context) {
    private val density = resources.displayMetrics.density
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pitch = RectF()
    private val success = footballEscape(record)

    init {
        contentDescription = "Possession ${record["play"]}, ${record["unit"]}. " +
            "${record["passer"]} begins at ${record["start"]} percent. " +
            "The line is at ${record["line"]} percent and the play ends at ${record["end"]} percent. ${record["call"]}."
    }

    override fun onDraw(canvas: Canvas) {
        val inset = 12 * density
        pitch.set(inset, inset, width - inset, height - inset)
        pen.color = boardColor
        canvas.drawRoundRect(pitch, inset, inset, pen)
        val center = height / 2f
        fun x(key: String) = pitch.left + pitch.width() * (record.n(key) / 100).toFloat()
        pen.style = Paint.Style.STROKE
        pen.strokeWidth = density
        pen.color = lineColor
        canvas.drawCircle(width / 2f, center, pitch.height() * .24f, pen)
        canvas.drawRect(pitch.left, center - pitch.height() * .22f, pitch.left + pitch.width() * .13f, center + pitch.height() * .22f, pen)
        canvas.drawRect(pitch.right - pitch.width() * .13f, center - pitch.height() * .22f, pitch.right, center + pitch.height() * .22f, pen)
        canvas.drawLine(x("line"), pitch.top, x("line"), pitch.bottom, pen)
        pen.style = Paint.Style.FILL
        pen.textAlign = Paint.Align.CENTER
        pen.typeface = android.graphics.Typeface.DEFAULT_BOLD
        pen.textSize = 11 * density
        pen.color = cyan
        canvas.drawText("PRESSURE LINE", x("line").coerceIn(60 * density, width - 60 * density), pitch.top + 22 * density, pen)
        pen.strokeWidth = 3 * density
        pen.color = if (success) lime else amber
        val start = x("start")
        val end = x("end")
        canvas.drawLine(start, center, end, center, pen)
        canvas.drawCircle(start, center, 4 * density, pen)
        canvas.drawCircle(end, center, 6 * density, pen)
        canvas.drawText(record["call"].orEmpty(), end.coerceIn(56 * density, width - 56 * density), center + 26 * density, pen)
    }
}
