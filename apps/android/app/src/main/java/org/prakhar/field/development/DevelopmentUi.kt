package org.prakhar.field.development

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.prakhar.field.ink
import org.prakhar.field.lime
import org.prakhar.field.soft
import java.time.LocalDate
import kotlin.math.roundToInt

internal val surface = Color.rgb(22, 37, 39)
internal val border = Color.rgb(48, 72, 73)
internal val cyan = Color.rgb(126, 222, 236)
internal val amber = Color.rgb(249, 201, 132)

internal class DevelopmentUi(private val context: Context) {
    fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).roundToInt()

    fun column(): LinearLayout = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    fun panel(color: Int = surface, radius: Int = 20, lineColor: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        lineColor?.let { setStroke(dp(1), it) }
    }

    fun text(value: String, size: Int, color: Int = Color.WHITE, bold: Boolean = false): TextView =
        TextView(context).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            setLineSpacing(dp(3).toFloat(), 1f)
            if (bold) setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        }

    fun button(
        title: String,
        selected: Boolean = false,
        color: Int = Color.WHITE,
        action: () -> Unit,
    ): Button = Button(context).apply {
        text = title
        textSize = 14f
        isAllCaps = false
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(if (selected) ink else color)
        minHeight = dp(48)
        minimumHeight = dp(48)
        setPadding(dp(8), dp(6), dp(8), dp(6))
        background = RippleDrawable(ColorStateList.valueOf(0x4496c6b5),
            panel(if (selected) lime else surface, 13, if (selected) null else border), null)
        setOnClickListener { action() }
    }

    fun row(vararg views: Pair<View, Float>): LinearLayout = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        views.forEachIndexed { index, (view, weight) ->
            addView(view, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight).also {
                if (index != 0) it.marginStart = dp(8)
            })
        }
    }

    fun LinearLayout.place(view: View, margin: Int = 10) {
        addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(margin)
        })
    }

    fun LinearLayout.caption(value: String, color: Int = soft) = place(text(value, 13, color))
    fun LinearLayout.heading(value: String) = place(text(value, 22, bold = true))
    fun LinearLayout.copy(value: String) = place(text(value, 16))
    fun LinearLayout.card(title: String, render: LinearLayout.() -> Unit) {
        val section = column().apply {
            background = panel(lineColor = border)
            setPadding(dp(15), dp(12), dp(15), dp(15))
            if (title.isNotEmpty()) place(text(title, 18, bold = true), 0)
            render()
        }
        place(section, 14)
    }

    fun form(title: String, fields: List<Field>, submit: (Map<String, String>) -> String?) {
        val column = column().apply { setPadding(dp(18), dp(6), dp(18), dp(16)) }
        val values = fields.associate { field ->
            with(column) { place(text(field.label, 14, soft, true), 9) }
            val input = if (field.options.isNotEmpty() || field.date) {
                var current = field.initial.ifBlank { field.options.keys.firstOrNull().orEmpty() }
                fun caption() = field.options[current] ?: current
                val button = button(caption().ifEmpty { "Choose" }) {}
                button.gravity = Gravity.START or Gravity.CENTER_VERTICAL
                button.contentDescription = "${field.label}, ${button.text}"
                button.setOnClickListener {
                    fun select(value: String) {
                        current = value
                        button.text = caption()
                        button.contentDescription = "${field.label}, ${button.text}"
                    }
                    if (field.date) {
                        val day = runCatching { LocalDate.parse(current) }.getOrDefault(LocalDate.now())
                        DatePickerDialog(context, { _, y, m, d -> select(LocalDate.of(y, m + 1, d).toString()) },
                            day.year, day.monthValue - 1, day.dayOfMonth).show()
                    } else {
                        val keys = field.options.keys.toTypedArray()
                        AlertDialog.Builder(context).setTitle(field.label)
                            .setSingleChoiceItems(field.options.values.toTypedArray(), keys.indexOf(current)) { dialog, index ->
                                select(keys[index])
                                dialog.dismiss()
                            }.setNegativeButton("Cancel", null).show()
                    }
                }
                with(column) { place(button, 4) }
                val read: () -> String = { current }
                read
            } else {
                val fieldView = EditText(context).apply {
                    contentDescription = field.label
                    hint = field.placeholder.ifEmpty { field.label }
                    setText(field.initial)
                    setHintTextColor(soft)
                    setTextColor(Color.WHITE)
                    textSize = 16f
                    maxLines = if (field.multiline) 4 else 1
                    filters = arrayOf(InputFilter.LengthFilter(500))
                    inputType = if (field.number) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                    else InputType.TYPE_CLASS_TEXT or
                        (if (field.multiline) InputType.TYPE_TEXT_FLAG_MULTI_LINE else InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    minHeight = dp(48)
                    background = panel(lineColor = border, radius = 9)
                }
                with(column) { place(fieldView, 4) }
                val read: () -> String = { fieldView.text.toString().trim() }
                read
            }
            field.key to input
        }
        val error = text("", 14, amber, true).also { it.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        with(column) { place(error, 12) }
        val dialog = AlertDialog.Builder(context).setTitle(title).setView(ScrollView(context).apply {
            isFillViewport = false
            addView(column)
        }).setNegativeButton("Cancel", null).setPositiveButton("Save", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val failure = submit(values.mapValues { it.value.invoke() })
                if (failure == null) dialog.dismiss() else error.text = failure
            }
        }
        dialog.show()
    }
}

internal data class Field(
    val key: String,
    val label: String,
    val initial: String = "",
    val placeholder: String = "",
    val options: Map<String, String> = emptyMap(),
    val date: Boolean = false,
    val number: Boolean = false,
    val multiline: Boolean = false,
)

internal fun choices(vararg values: String) = values.associateWith { it }
