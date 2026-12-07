package org.prakhar.field

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

val lime = Color.rgb(218, 255, 103)
val ink = Color.rgb(19, 19, 41)
val soft = Color.rgb(186, 186, 207)

class FieldView(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val bounds = RectF()
    private val clip = Path()
    private val inset = RectF()
    var frame: Bitmap? = null
    var sample: Sample? = null
    var target: Target? = null
    var ghost: Sample? = null
    var mark: (Target) -> Unit = {}
    var live = false
    var recording = false
    var upperBodyOnly = false
    var calibration: List<XY> = emptyList()

    private fun Canvas.line(x: Float,y: Float,x2: Float,y2: Float,color: Int, size: Float) {
        p.color=color
        p.strokeWidth=size*density
        drawLine(x,y,x2,y2,p)
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val w = width.toFloat()
        val h = height.toFloat()
        val image = frame
        p.style = Paint.Style.FILL
        p.color = Color.rgb(29, 30, 51)
        c.drawRoundRect(0f,0f,w,h,18*density,18*density,p)
        c.save()
        inset.set(0f,0f,w,h)
        clip.rewind()
        clip.addRoundRect(inset,18*density,18*density,Path.Direction.CW)
        c.clipPath(clip)
        if (image != null) {
            val scale = min(w/image.width,h/image.height)
            val dx = (w-image.width*scale)/2
            val dy = (h-image.height*scale)/2
            bounds.set(dx,dy,w-dx,h-dy)
            p.alpha = 255
            c.drawBitmap(image,null,bounds,p)
        } else {
            bounds.setEmpty()
            for (i in -6..6) c.line(w/2+i*w/16,h*.14f,w/2+i*w/4,h,0xff353754.toInt(),1f)
            for (i in 1..12) c.line(0f,h*(.14f+i*i/170f),w,h*(.14f+i*i/170f),0xff353754.toInt(),1f)
            val a = w*.21f
            val b = w*.79f
            c.line(a,h*.23f,b,h*.23f,soft,1.2f)
            c.line(a,h*.23f,-.04f*w,h*.87f,soft,1.2f)
            c.line(b,h*.23f,w*1.04f,h*.87f,soft,1.2f)
            c.line(w*.112f,h*.48f,w*.888f,h*.48f,soft,1.2f)
            c.line(w/2,h*.23f,w/2,h*.48f,soft,1.2f)
            val short=h < 185*density
            val targetY=if(short) h*.53f else h*.60f
            for (i in 0..2) {
                p.color=lime
                p.style=if (i==0) Paint.Style.FILL else Paint.Style.STROKE
                p.strokeWidth=1.5f*density
                c.drawOval(w*.5f-(6+i*20)*density,targetY-(4+i*10)*density,
                    w*.5f+(6+i*20)*density,targetY+(4+i*10)*density,p)
            }
            p.style=Paint.Style.FILL
            p.color=Color.WHITE
            p.textSize = 16*density
            p.typeface=Typeface.DEFAULT_BOLD
            p.textAlign=Paint.Align.CENTER
            val titleY=if(short) h-15*density else h*.81f
            c.drawText("Frame one athlete",w/2,titleY,p)
            if(!short) {
                p.color=soft
                p.textSize=12*density
                val hint = if (upperBodyOnly) "Keep arms and shoulders in view" else "Keep the phone steady and feet in view"
                c.drawText(hint,w/2,(titleY+21*density).coerceAtMost(h-8*density),p)
            }
        }
        fun x(v: Float) = bounds.left + v*bounds.width()
        fun y(v: Float) = bounds.top + v*bounds.height()
        if (image != null) {
            c.save()
            c.clipRect(bounds)
            target?.let {
                p.color=0x553debf1
                val r=it.radius*bounds.height()
                c.drawCircle(x(it.x),y(it.y),r,p)
                p.style=Paint.Style.STROKE
                p.color=0xff64eaf1.toInt()
                p.strokeWidth=2*density
                c.drawCircle(x(it.x),y(it.y),r,p)
                p.style=Paint.Style.FILL
            }
            fun pose(s: Sample?, color: Int) {
                if (s == null) return
                for ((first, second) in bones) {
                    val a = s.joint(first) ?: continue
                    val b = s.joint(second) ?: continue
                    c.line(x(a.x),y(a.y),x(b.x),y(b.y),0x80000000.toInt(),3.8f)
                    c.line(x(a.x),y(a.y),x(b.x),y(b.y),color,2f)
                }
                for (i in nodes) s.joint(i)?.let {
                    p.color=ink
                    c.drawCircle(x(it.x),y(it.y),3.8f*density,p)
                    p.color=color
                    c.drawCircle(x(it.x),y(it.y),2.7f*density,p)
                }
            }
            calibration.forEachIndexed { i, point ->
                val cx=x(point.x.toFloat())
                val cy=y(point.y.toFloat())
                p.color=ink
                c.drawCircle(cx,cy,12*density,p)
                p.color=lime
                p.textAlign=Paint.Align.CENTER
                p.textSize=12*density
                c.drawText((i+1).toString(),cx,cy+4*density,p)
            }
            pose(ghost,0xff6fe3ff.toInt())
            pose(sample,lime)
            c.restore()
        }
        val label = when {
            recording -> "●   RECORDING LOCALLY"
            live -> "●   LIVE CAMERA"
            image == null -> "FIELD SETUP"
            else -> "LOCAL REPLAY"
        }
        p.color=0xde131329.toInt()
        p.textSize = 10*density
        p.typeface=Typeface.DEFAULT_BOLD
        p.textAlign=Paint.Align.LEFT
        c.drawRoundRect(12*density,12*density,p.measureText(label)+34*density,38*density,12*density,12*density,p)
        p.color=if(recording) 0xffffa6a0.toInt() else lime
        c.drawText(label,23*density,29*density,p)
        c.restore()
    }

    override fun performClick(): Boolean { super.performClick(); return true }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP && bounds.contains(event.x,event.y)) {
            performClick()
            mark(Target((event.x-bounds.left)/bounds.width(), (event.y-bounds.top)/bounds.height()))
        }
        return true
    }
    companion object {
        private val bones = listOf(11 to 12,11 to 13,13 to 15,12 to 14,14 to 16,11 to 23,
            12 to 24,23 to 24,23 to 25,25 to 27,24 to 26,26 to 28,27 to 29,29 to 31,28 to 30,30 to 32)
        private val nodes = bones.flatMap { listOf(it.first,it.second) }.distinct()
    }
}
