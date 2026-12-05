package org.prakhar.field.development

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import org.prakhar.field.ink
import org.prakhar.field.lime
import org.prakhar.field.soft
import kotlin.math.max

/** Comparable observations and target on a shared linear scale. */
internal class DevelopmentChart(
    context: Context,
    private val values: List<Double?>,
    private val target: Double,
    unit: String,
) : View(context) {
    private val padding = resources.displayMetrics.density * 16
    private val card = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dashes = DashPathEffect(floatArrayOf(8f, 8f), 0f)
    private val range = values.filterNotNull() + target
    private val lower = range.min()
    private val span = max(0.000001, range.max() - lower)

    init {
        contentDescription = "Comparable readings in date order. " +
            values.joinToString(", ") { it?.toBigDecimal()?.plain() ?: "Unresolved" } + " $unit. " +
            "Target ${target.toBigDecimal().plain()} $unit."
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val dp = resources.displayMetrics.density
        val horizontal = width - 2 * padding
        val top = padding * 2
        val vertical = height - top - padding
        if (horizontal <= 0f || vertical <= 0f) return
        fun x(index: Int) = padding + horizontal * index / values.lastIndex.coerceAtLeast(1)
        fun y(value: Double) = top + (vertical * (1.0 - (value - lower) / span)).toFloat()
        paint.color = ink
        card.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(card, padding, padding, paint)

        paint.color = border
        paint.strokeWidth = dp
        for (step in 0..3) {
            val line = top + vertical * step / 3
            canvas.drawLine(padding, line, width - padding, line, paint)
        }
        paint.color = cyan
        paint.pathEffect = dashes
        canvas.drawLine(padding, y(target), width - padding, y(target), paint)
        paint.pathEffect = null

        paint.color = lime
        paint.strokeWidth = dp * 2.5f
        values.forEachIndexed { index, value ->
            if (value != null) {
                values.getOrNull(index - 1)?.let { previous ->
                    canvas.drawLine(x(index - 1), y(previous), x(index), y(value), paint)
                }
                canvas.drawCircle(x(index), y(value), dp * 4, paint)
            }
        }
        paint.textSize = dp * 11
        paint.color = soft
        canvas.drawText("Matched readings", padding, dp * 18, paint)
        paint.textAlign = Paint.Align.RIGHT
        paint.color = cyan
        canvas.drawText("Target", width - padding, dp * 18, paint)
        paint.textAlign = Paint.Align.LEFT
    }
}
