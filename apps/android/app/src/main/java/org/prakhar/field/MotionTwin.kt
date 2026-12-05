package org.prakhar.field

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class MotionTwin(context: Context, private val joints: List<Joint>) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bones = listOf(11 to 12,11 to 13,13 to 15,12 to 14,14 to 16,11 to 23,12 to 24,
        23 to 24,23 to 25,25 to 27,24 to 26,26 to 28,27 to 29,29 to 31,28 to 30,30 to 32)
    private var angle = .35
    private var tilt = .08
    private var lastX = 0f
    private var lastY = 0f
    init {
        contentDescription = "Estimated 3D pose. Drag to rotate. Use the rotate button as an alternative."
    }
    fun rotate() { angle += .45; invalidate() }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(ink)
        val scale = min(width, height) * .62f
        fun project(p: Joint): Pair<Float, Float> {
            val x = (cos(angle)*p.x + sin(angle)*p.z).toFloat()
            val z = (-sin(angle)*p.x + cos(angle)*p.z)
            val y = (cos(tilt)*p.y - sin(tilt)*z).toFloat()
            return width/2f + x*scale to height*.52f + y*scale
        }
        paint.color = Color.rgb(49, 75, 71)
        for (row in 0..4) canvas.drawLine(width*.08f, height*(.78f+.042f*row), width*.92f,
            height*(.78f+.042f*row), paint)
        paint.strokeWidth = 4f
        for ((i,j) in bones) {
            val a = joints.getOrNull(i) ?: continue
            val b = joints.getOrNull(j) ?: continue
            if (a.confidence < .6f || b.confidence < .6f) continue
            val (x,y) = project(a)
            val (u,v) = project(b)
            paint.color = lime
            canvas.drawLine(x,y,u,v,paint)
            paint.color = Color.WHITE
            canvas.drawCircle(x,y,5f,paint)
            canvas.drawCircle(u,v,5f,paint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { lastX=event.x; lastY=event.y }
            MotionEvent.ACTION_MOVE -> {
                angle += (event.x-lastX) * .01
                tilt = (tilt + (event.y-lastY) * .008).coerceIn(-1.1,1.1)
                lastX=event.x
                lastY=event.y
                invalidate()
            }
            MotionEvent.ACTION_UP -> performClick()
        }
        return true
    }
    override fun performClick(): Boolean { super.performClick(); return true }
}
