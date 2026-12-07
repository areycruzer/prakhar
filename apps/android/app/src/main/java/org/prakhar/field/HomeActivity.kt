package org.prakhar.field

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.InputMethodManager
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.widget.doAfterTextChanged
import kotlin.math.roundToInt
import org.prakhar.field.assessment.AssessmentActivity
import org.prakhar.field.development.DevelopmentActivity
import org.prakhar.field.sports.SportsActivity
import org.prakhar.field.sports.sports

class HomeActivity : ComponentActivity() {
    private val navy = Color.rgb(23, 23, 45)
    private val violet = Color.rgb(80, 61, 181)
    private val lavender = Color.rgb(237, 233, 255)
    private val muted = Color.rgb(95, 93, 114)
    private val type by lazy { resources.getFont(R.font.manrope) }
    private val scale get() = resources.configuration.fontScale
    private val Int.dp get() = (this * resources.displayMetrics.density).roundToInt()

    private var saveDraft: ((Bundle) -> Unit)? = null
    private val exitEditor = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            val profile = PersonalProfile.load(this@HomeActivity)
            if (profile == null) finish() else showHome(profile)
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        onBackPressedDispatcher.addCallback(this, exitEditor)
        val profile = PersonalProfile.load(this)
        if (profile == null || state?.getBoolean("editing") == true) editProfile(profile, state)
        else showHome(profile)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        saveDraft?.invoke(outState)
        super.onSaveInstanceState(outState)
    }

    private fun editProfile(profile: PersonalProfile?, state: Bundle? = null) {
        exitEditor.isEnabled = true
        val preferred: Collection<String> = state?.getStringArrayList("picks") ?: profile?.sportIds.orEmpty()
        val selected = sports.mapNotNullTo(linkedSetOf()) { it.id.takeIf(preferred::contains) }
        val body = column().apply { setPadding(20.dp, 18.dp, 20.dp, 12.dp) }
        val scroll = ScrollView(this).apply { addView(body) }
        val brand = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(mark(), LinearLayout.LayoutParams(40.dp, 40.dp))
            addView(label("Prakhar", 21, 800), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                marginStart = 9.dp
            })
            if (profile != null) addView(label("Cancel", 14, 750, violet).apply {
                gravity = Gravity.CENTER
                setPadding(12.dp, 0, 12.dp, 0)
                button(lavender, 14) { showHome(profile) }
            })
        }
        body.addView(brand, full())
        body.addView(label(if (profile == null) "Set up your profile" else "Edit profile", 26, 800).apply {
            isAccessibilityHeading = true
            letterSpacing = -.04f
        }, full(18))
        body.addView(label("Choose what you train in. Your profile stays on this phone.", 13, 550, muted), full(4))

        fun field(title: String, initial: String, example: String, maxLength: Int): EditText {
            val caption = label(title, 13, 750)
            body.addView(caption, full(14))
            val entry = EditText(this).apply {
                id = View.generateViewId()
                isSaveEnabled = false
                setSingleLine()
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
                textSize = 16f
                filters = arrayOf(InputFilter.LengthFilter(maxLength))
                setTextColor(navy)
                setHintTextColor(muted)
                hint = example
                contentDescription = title
                setText(initial)
                background = shape(Color.WHITE, 13)
                setPadding(14.dp, 8.dp, 14.dp, 8.dp)
                minimumHeight = 50.dp
            }
            caption.labelFor = entry.id
            body.addView(entry, full(5))
            return entry
        }
        val name = field("Your name", state?.getString("name") ?: profile?.name.orEmpty(), "Name or nickname", 50)
        val goal = field("Training goal (optional)", state?.getString("goal") ?: profile?.goal.orEmpty(),
            "e.g. Improve my footwork", 120)
        goal.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        val count = label("", 13, 700, violet).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        val submit = label(if (profile == null) "Create profile" else "Save changes", 15, 800).apply {
            gravity = Gravity.CENTER
            setPadding(12.dp, 12.dp, 12.dp, 12.dp)
            button(getColor(R.color.home_lime), 15) {
                val saved = PersonalProfile.save(this@HomeActivity, name.text.toString(), goal.text.toString(), selected)
                showHome(saved)
            }
        }
        val selectAll = label("", 13, 750, violet).apply {
            gravity = Gravity.CENTER
            setPadding(14.dp, 0, 14.dp, 0)
        }
        body.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(heading("My sports"), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(selectAll)
        }, full(16))
        val checkboxes = linkedMapOf<String, CheckBox>()
        fun updateSubmit() {
            count.text = when {
                name.text.isBlank() -> "Enter your name to continue"
                selected.isEmpty() -> "Choose at least one sport"
                else -> "${selected.size} of ${sports.size} sports selected"
            }
            submit.isEnabled = selected.isNotEmpty() && name.text.isNotBlank()
            submit.alpha = if (submit.isEnabled) 1f else .55f
        }
        fun refresh() {
            updateSubmit()
            selectAll.text = if (selected.size == sports.size) "Clear all" else "Select all"
            checkboxes.forEach { (id, box) ->
                box.isChecked = id in selected
                box.background = shape(if (box.isChecked) lavender else Color.WHITE, 13)
                box.setTextColor(if (box.isChecked) violet else navy)
            }
        }
        fun hideKeyboard() {
            currentFocus?.clearFocus()
            getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(body.windowToken, 0)
        }
        selectAll.button(lavender, 14) {
            hideKeyboard()
            if (selected.size == sports.size) selected.clear() else sports.forEach { selected.add(it.id) }
            refresh()
        }
        val columns = if (resources.configuration.screenWidthDp >= 350 && scale <= 1.2f) 2 else 1
        sports.chunked(columns).forEach { pair ->
            val row = LinearLayout(this).apply { isBaselineAligned = false }
            pair.forEachIndexed { index, sport ->
                val box = CheckBox(this).apply {
                    text = sport.name
                    textSize = 14f
                    typeface = type
                    setFontVariationSettings("'wght' 700")
                    minHeight = 51.dp
                    buttonTintList = ColorStateList.valueOf(violet)
                    setPadding(5.dp, 8.dp, 5.dp, 8.dp)
                    setOnClickListener {
                        hideKeyboard()
                        if (isChecked) selected.add(sport.id) else selected.remove(sport.id)
                        refresh()
                    }
                }
                checkboxes[sport.id] = box
                row.addView(box, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply {
                    if (index > 0) marginStart = 8.dp
                })
            }
            body.addView(row, full(8))
        }
        name.doAfterTextChanged { updateSubmit() }
        refresh()
        val footer = column().apply {
            setPadding(20.dp, 8.dp, 20.dp, 12.dp)
            addView(count, full())
            addView(submit, full(7))
        }
        val content = column().apply {
            addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(footer, full())
        }
        setContentView(FrameLayout(this).apply {
            val available = if (resources.configuration.screenWidthDp > 640) 640.dp else MATCH_PARENT
            addView(content, FrameLayout.LayoutParams(available, MATCH_PARENT, Gravity.CENTER_HORIZONTAL))
        })
        saveDraft = { bundle ->
            bundle.putBoolean("editing", true)
            bundle.putString("name", name.text.toString())
            bundle.putString("goal", goal.text.toString())
            bundle.putStringArrayList("picks", ArrayList(selected))
            bundle.putInt("offset", scroll.scrollY)
        }
        scroll.post { scroll.scrollTo(0, state?.getInt("offset") ?: 0) }
    }

    private fun showHome(profile: PersonalProfile) {
        saveDraft = null
        exitEditor.isEnabled = false
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(window.decorView.windowToken, 0)
        val chosen = profile.disciplines
        val primary = chosen.first()
        val hasCourt = "badminton" in profile.sportIds
        val width = resources.configuration.screenWidthDp
        val side = if (width < 360) 14 else 20
        val wide = width >= 680 && scale <= 1.3f
        val page = column().apply {
            setPadding(side.dp, 10.dp, side.dp, 24.dp)
            addView(header(), full())
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(label("Hi, ${profile.name}", 20, 800).apply {
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(label("Edit profile", 13, 750, violet).apply {
                    gravity = Gravity.CENTER
                    setPadding(12.dp, 0, 12.dp, 0)
                    button(Color.TRANSPARENT, 12) { editProfile(profile) }
                })
            }, full(5))
        }
        val sections = LinearLayout(this).apply {
            orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        }
        val start = column().apply {
            addView(hero(hasCourt), full(4))
            addView(heading("Quick start"), full(20))
            addView(shortcuts("Import clip", R.drawable.home_file_video, "import",
                if (hasCourt) "AR court" else primary.name,
                if (hasCourt) R.drawable.home_scan_line else R.drawable.home_trophy,
                if (hasCourt) "ar" else primary.id), full(10))
            addView(shortcuts("Squat check", R.drawable.home_person_standing, "squat",
                "Samarth", R.drawable.home_accessibility, "samarth"), full(9))
        }
        val workspace = column().apply {
            addView(heading("Training"), full(if (wide) 12 else 20))
            addView(destination("My progress", profile.goal.ifBlank { "Saved sessions and movement trends" },
                R.drawable.home_scan_line) {
                startActivity(Intent().setClassName(this@HomeActivity, "org.prakhar.field.PersonalProgressActivity"))
            }, full(10))
            val summary = when {
                chosen.size == sports.size -> "All ${chosen.size} sports"
                chosen.size <= 3 -> chosen.joinToString(" · ") { it.name }
                else -> "${chosen.size} selected sports"
            }
            addView(destination("Sports", summary, R.drawable.home_trophy) {
                startActivity(Intent(this@HomeActivity, SportsActivity::class.java))
            }, full(10))
            if (hasCourt) addView(destination(primary.exercise, primary.name, R.drawable.home_person_standing) {
                openLab(primary.id)
            }, full(8))
            addView(destination("Athletes", "Coach roster and training records", R.drawable.home_users_round) {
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

    private fun mark() = ImageView(this).apply {
        setImageResource(R.drawable.prakhar_mark)
        background = shape(getColor(R.color.home_lime), 12)
        setPadding(5.dp, 5.dp, 5.dp, 5.dp)
    }

    private fun header() = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(mark(), LinearLayout.LayoutParams(40.dp, 40.dp))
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

    private fun hero(hasCourt: Boolean) = object : FrameLayout(this@HomeActivity) {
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
            if (hasCourt) {
                setImageResource(R.drawable.home_badminton)
                scaleType = ImageView.ScaleType.CENTER_CROP
            } else {
                setImageResource(R.drawable.prakhar_mark)
                setColorFilter(Color.rgb(118, 92, 222))
                scaleType = ImageView.ScaleType.FIT_END
            }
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
        if (sports.any { it.id == action }) {
            startActivity(Intent(this, SportsActivity::class.java).putExtra("sport_id", action))
        } else {
            startActivity(Intent(this, MainActivity::class.java).putExtra("home_action", action))
        }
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
