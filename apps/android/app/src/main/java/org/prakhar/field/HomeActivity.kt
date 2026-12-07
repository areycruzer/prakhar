package org.prakhar.field

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import org.prakhar.field.assessment.AssessmentActivity
import org.prakhar.field.development.DevelopmentActivity
import org.prakhar.field.sports.SportsActivity
import kotlin.math.roundToInt

class HomeActivity : ComponentActivity() {
    private val navy = Color.rgb(23, 23, 45)
    private val violet = Color.rgb(80, 61, 181)
    private val lavender = Color.rgb(237, 233, 255)
    private val muted = Color.rgb(95, 93, 114)
    private val type by lazy { resources.getFont(R.font.manrope) }
    private val scale get() = resources.configuration.fontScale
    private val Int.dp get() = (this * resources.displayMetrics.density).roundToInt()

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val width = resources.configuration.screenWidthDp
        val side = if (width < 360) 14 else 20
        val wide = width >= 680 && scale <= 1.3f
        val page = column().apply {
            setPadding(side.dp, 10.dp, side.dp, 24.dp)
            addView(header(), full())
        }
        val sections = LinearLayout(this).apply {
            orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        }
        val start = column().apply {
            addView(hero(), full(12))
            addView(heading("Quick start"), full(20))
            addView(shortcuts("Import clip", R.drawable.home_file_video, "import",
                "AR court", R.drawable.home_scan_line, "ar"), full(10))
            addView(shortcuts("Squat check", R.drawable.home_person_standing, "squat",
                "Samarth", R.drawable.home_accessibility, "samarth"), full(9))
        }
        val workspace = column().apply {
            addView(heading("Training"), full(if (wide) 12 else 20))
            addView(destination("Sports", "Drills and records for 16 sports", R.drawable.home_trophy) {
                startActivity(Intent(this@HomeActivity, SportsActivity::class.java))
            }, full(10))
            addView(destination("Athletes", "Profiles, goals and progress", R.drawable.home_users_round) {
                startActivity(Intent(this@HomeActivity, DevelopmentActivity::class.java))
            }, full(8))
            addView(destination("Assessments", "Run a fitness test station", R.drawable.home_list_checks) {
                startActivity(Intent(this@HomeActivity, AssessmentActivity::class.java))
            }, full(8))
        }
        if (wide) {
            sections.addView(start, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1.1f))
            sections.addView(workspace, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                marginStart = 22.dp
            })
        } else {
            sections.addView(start, full())
            sections.addView(workspace, full())
        }
        page.addView(sections, full())
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(page, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        setContentView(FrameLayout(this).apply {
            val maxWidth = if (width > 1024) 1024.dp else MATCH_PARENT
            addView(scroll, FrameLayout.LayoutParams(maxWidth, MATCH_PARENT, Gravity.CENTER_HORIZONTAL))
        })
    }

    private fun header() = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(ImageView(context).apply {
            setImageResource(R.drawable.prakhar_mark)
            background = shape(getColor(R.color.home_lime), 12)
            setPadding(5.dp, 5.dp, 5.dp, 5.dp)
        }, LinearLayout.LayoutParams(40.dp, 40.dp))
        addView(label("Prakhar", if (scale > 1.2f) 19 else 24, 800).apply {
            letterSpacing = -.05f
            isAccessibilityHeading = true
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = 9.dp })
        addView(label("History", 13, 750, violet).apply {
            gravity = Gravity.CENTER
            compoundDrawablePadding = 6.dp
            setCompoundDrawablesRelative(icon(R.drawable.home_history, 19, violet), null, null, null)
            setPadding(10.dp, 0, 10.dp, 0)
            button(lavender, 15) { openLab("history") }
        })
    }

    private fun hero() = object : FrameLayout(this@HomeActivity) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            // Only the copy determines the banner height. The photo fills that space.
            val copy = getChildAt(childCount - 1)
            copy.measure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            val height = maxOf(minimumHeight, copy.measuredHeight)
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
        }
    }.apply {
        background = shape(navy, 23)
        clipToOutline = true
        minimumHeight = if (resources.configuration.screenWidthDp < 360) 220.dp else 247.dp
        addView(ImageView(context).apply {
            setImageResource(R.drawable.home_badminton)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        addView(View(context).apply {
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xEA0B1027.toInt(), 0x760B1027, 0x000B1027))
        }, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        val details = column().apply {
            setPadding(18.dp, 22.dp, 16.dp, 18.dp)
            addView(label("MOTION LAB", 11, 800, getColor(R.color.home_lime)).apply {
                letterSpacing = .13f
            })
            addView(label("Review your\nmovement", 30, 800, Color.WHITE).apply {
                letterSpacing = -.05f
                setLineSpacing(0f, .94f)
                isAccessibilityHeading = true
            }, full(7))
            addView(label("Start session", 14, 800).apply {
                gravity = Gravity.CENTER
                setPadding(16.dp, 8.dp, 16.dp, 8.dp)
                compoundDrawablePadding = 10.dp
                setCompoundDrawablesRelative(null, null, icon(R.drawable.home_arrow_right, 19, navy), null)
                button(getColor(R.color.home_lime), 14) { openLab("lab") }
            }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = 18.dp })
        }
        addView(details, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
    }

    private fun shortcuts(first: String, firstIcon: Int, firstAction: String,
                          second: String, secondIcon: Int, secondAction: String) =
        LinearLayout(this).apply {
            isBaselineAligned = false
            addView(shortcut(first, firstIcon, firstAction), LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
            addView(shortcut(second, secondIcon, secondAction), LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply {
                marginStart = 9.dp
            })
        }

    private fun shortcut(name: String, image: Int, action: String) = label(name, 13, 750).apply {
        setPadding(12.dp, 12.dp, 8.dp, 12.dp)
        compoundDrawablePadding = 9.dp
        gravity = Gravity.CENTER_VERTICAL
        setCompoundDrawablesRelative(icon(image, 21, violet), null, null, null)
        button(lavender, 15) { openLab(action) }
        minimumHeight = 56.dp
    }

    private fun destination(name: String, detail: String, image: Int, click: () -> Unit) =
        LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(12.dp, 12.dp, 12.dp, 12.dp)
            button(Color.WHITE, 17, click)
            addView(ImageView(context).apply {
                setImageDrawable(icon(image, 21, violet))
                background = shape(lavender, 12)
                setPadding(9.dp, 9.dp, 9.dp, 9.dp)
            }, LinearLayout.LayoutParams(40.dp, 40.dp))
            addView(column().apply {
                addView(label(name, 15, 800))
                addView(label(detail, 12, 550, muted), full(2))
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                marginStart = 12.dp
                marginEnd = 5.dp
            })
            addView(ImageView(context).apply { setImageDrawable(icon(R.drawable.home_chevron_right, 19, muted)) },
                LinearLayout.LayoutParams(19.dp, 19.dp))
        }

    private fun openLab(action: String) {
        startActivity(Intent(this, MainActivity::class.java).putExtra("home_action", action))
    }

    private fun heading(title: String) = label(title, 18, 800).apply {
        isAccessibilityHeading = true
        letterSpacing = -.035f
    }

    private fun label(content: String, size: Int, weight: Int, color: Int = navy) =
        TextView(this).apply {
            typeface = Typeface.create(type, weight, false)
            setFontVariationSettings("'wght' $weight")
            textSize = size.toFloat()
            text = content
            setTextColor(color)
            includeFontPadding = false
        }

    private fun View.button(fill: Int, radius: Int, click: () -> Unit) {
        minimumHeight = 48.dp
        background = RippleDrawable(ColorStateList.valueOf(0x25624CE2), shape(fill, radius), null)
        isFocusable = true
        setOnClickListener { click() }
    }

    private fun icon(id: Int, size: Int, tint: Int) = requireNotNull(getDrawable(id)).mutate().apply {
        setTint(tint)
        setBounds(0, 0, size.dp, size.dp)
    }

    private fun shape(fill: Int, radius: Int) = GradientDrawable().apply {
        cornerRadius = radius.dp.toFloat()
        setColor(fill)
    }

    private fun full(top: Int = 0) = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
        topMargin = top.dp
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
}
