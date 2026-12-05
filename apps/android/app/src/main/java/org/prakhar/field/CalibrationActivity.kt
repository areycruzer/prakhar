package org.prakhar.field

import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

class CalibrationActivity : ComponentActivity() {
    private val points = mutableListOf<XY>()
    private var solved: FloorCalibration? = null
    private lateinit var field: FieldView
    private lateinit var info: TextView
    private lateinit var width: EditText
    private lateinit var depth: EditText
    private val Int.dp get() = (this*resources.displayMetrics.density).roundToInt()

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val file=File(cacheDir,"calibration-input.jpg")
        val bitmap=BitmapFactory.decodeFile(file.path) ?: return finish()
        val layout=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(16.dp,12.dp,16.dp,12.dp)
            setBackgroundColor(ink)
        }
        fun heading(value: String,size: Float,c: Int) = TextView(this).apply {
            text=value
            textSize=size
            setTextColor(c)
        }
        layout.addView(heading("Calibrate floor",24f,lime))
        layout.addView(heading("Use a physically measured rectangle and a separate mark at its centre.",14f,soft))
        field=FieldView(this).apply {
            frame=bitmap
            contentDescription="Source frame for floor calibration and point marking"
            mark={ selection ->
                if(points.size==7) repeat(2) { points.removeAt(points.lastIndex) }
                points.add(XY(selection.x.toDouble(), selection.y.toDouble()))
                calibration=points.toList()
                invalidate()
                evaluate()
            }
        }
        layout.addView(field,LinearLayout.LayoutParams(-1,0,1f).apply { topMargin=12.dp; bottomMargin=12.dp })
        val dimensions=LinearLayout(this)
        fun entry(label: String): EditText = EditText(this).apply {
            hint=label
            contentDescription=label
            inputType=InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setSingleLine()
            setTextColor(Color.WHITE)
            setHintTextColor(soft)
            dimensions.addView(this,LinearLayout.LayoutParams(0,48.dp,1f))
        }
        width=entry("Width (m)")
        depth=entry("Depth (m)")
        layout.addView(dimensions)
        info=heading("",15f,Color.WHITE).apply { minHeight=66.dp; gravity=android.view.Gravity.CENTER_VERTICAL }
        layout.addView(info)
        val actions=LinearLayout(this)
        fun button(name: String, onClick: () -> Unit) {
            actions.addView(Button(this).apply { text=name; isAllCaps=false; setOnClickListener { onClick() } },
                LinearLayout.LayoutParams(0,50.dp,1f))
        }
        button("Evaluate") { evaluate() }
        button("Reset") { points.clear(); field.calibration=emptyList(); field.invalidate(); evaluate() }
        button("Back") { finish() }
        layout.addView(actions)
        setContentView(layout)
        evaluate()
    }

    private fun evaluate() {
        val w=width.text.toString().toDoubleOrNull()
        val d=depth.text.toString().toDoubleOrNull()
        val corners=listOf("top left","top right","bottom right","bottom left")
        solved=if (w!=null && d!=null) FloorCalibration.fit(points.take(4),w,d) else null
        val floor=solved
        val error=if (points.size>=5) floor?.midpointError(points[4]) else null
        info.text=when {
            points.size<4 -> "Tap the ${corners[points.size]} ground marker."
            w==null || d==null -> "Enter the two measured side lengths."
            floor==null -> "The rectangle is invalid. Check the marker order and reset."
            error==null -> "Tap the independently measured centre mark."
            error>.05 -> "Centre check missed by ${cm(error)} cm. Reset and check your setup."
            points.size<7 -> "Centre check ${cm(error)} cm. Tap ${if(points.size==5) "the first" else "the second"} ground point."
            else -> {
                val a=floor.within(points[5])
                val b=floor.within(points[6])
                if(a==null || b==null) "Use ground points inside the marked rectangle."
                else "${cm(a.distance(b))} cm between marked points · centre check ${cm(error)} cm"
            }
        }
    }
    private fun cm(m:Double) = String.format(Locale.US,"%.1f",m*100)
    override fun onDestroy() {
        if (isFinishing) File(cacheDir,"calibration-input.jpg").delete()
        super.onDestroy()
    }
}
