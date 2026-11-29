package com.harmotube.android

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.widget.SwitchCompat

/** Presentation only: preference persistence and playback callbacks stay with the host. */
class SettingsPage(context: Context, close: () -> Unit) : LinearLayout(context) {
    private val ink = Color.rgb(242, 243, 249)
    private val secondary = Color.rgb(181, 186, 202)
    private val accent = Color.rgb(182, 192, 255)
    private val body = LinearLayout(context).apply { orientation = VERTICAL }
    private var group = body
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun label(value: String, size: Float, color: Int = ink) = TextView(context).apply {
        text = value; textSize = size; setTextColor(color)
    }
    private fun surface() = GradientDrawable().apply {
        setColor(Color.rgb(30, 33, 43)); cornerRadius = dp(20).toFloat()
    }
    init {
        orientation = VERTICAL; setBackgroundColor(Color.rgb(16, 18, 25))
        val header = LinearLayout(context).apply {
            isBaselineAligned = false
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(8), dp(16), dp(8))
        }
        header.addView(ImageButton(context).apply {
            setImageResource(R.drawable.ic_settings_back)
            imageTintList = ColorStateList.valueOf(ink)
            scaleType = ImageView.ScaleType.CENTER
            setPadding(0, 0, 0, 0)
            contentDescription = "Back to YouTube"
            background = RippleDrawable(ColorStateList.valueOf(0x336C7BCE), null, null)
            setOnClickListener { close() }
        }, LayoutParams(dp(48), dp(48)))
        header.addView(label("Settings", 24f).apply {
            includeFontPadding = false
            setTypeface(null, Typeface.BOLD)
        })
        addView(header)
        body.setPadding(dp(20), 0, dp(20), dp(32))
        body.addView(label("Make GeckoTube yours", 14f, secondary).apply { setPadding(0, dp(4), 0, dp(12)) })
        addView(ScrollView(context).apply { isFillViewport = true; addView(body) }, LayoutParams(-1, 0, 1f))
    }
    fun section(title: String, collapsed: Boolean = false) {
        val heading = label(if (collapsed) "$title  +" else title, 15f, accent).apply {
            setTypeface(null, Typeface.BOLD); setPadding(dp(4), dp(22), dp(4), dp(12))
            minHeight = dp(48)
        }
        body.addView(heading)
        val card = LinearLayout(context).apply {
            orientation = VERTICAL; background = surface(); setPadding(dp(16), dp(4), dp(16), dp(4))
            visibility = if (collapsed) View.GONE else View.VISIBLE
        }
        body.addView(card, LayoutParams(-1, -2))
        if (collapsed) {
            heading.contentDescription = "$title, collapsed"
            heading.setOnClickListener {
                val open = card.visibility != View.VISIBLE
                card.visibility = if (open) View.VISIBLE else View.GONE
                heading.text = if (open) "$title  −" else "$title  +"
                heading.contentDescription = "$title, ${if (open) "expanded" else "collapsed"}"
            }
        }
        group = card
    }
    private fun textBlock(title: String, summary: String) = LinearLayout(context).apply {
        orientation = VERTICAL; setPadding(0, dp(12), dp(12), dp(12))
        addView(label(title, 16f))
        if (summary.isNotEmpty()) addView(label(summary, 13f, secondary).apply { setPadding(0, dp(5), 0, 0) })
    }
    fun toggle(title: String, summary: String, checked: Boolean, changed: (Boolean) -> Unit) {
        val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(64) }
        row.addView(textBlock(title, summary), LayoutParams(0, -2, 1f))
        val control = SwitchCompat(context).apply {
            contentDescription = "$title. $summary"; isChecked = checked
            minimumWidth = dp(48); minimumHeight = dp(48)
            thumbTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(accent, secondary))
            setOnCheckedChangeListener { _, value -> changed(value) }
        }
        row.addView(control); row.setOnClickListener { control.toggle() }
        group.addView(row)
    }
    fun action(title: String, summary: String, action: () -> Unit) {
        val row = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(56)
            background = RippleDrawable(ColorStateList.valueOf(0x336C7BCE), null, null)
            isFocusable = true; setOnClickListener { action() }
        }
        row.addView(textBlock(title, summary), LayoutParams(0, -2, 1f))
        row.addView(label("›", 24f, accent)); group.addView(row)
    }
    fun note(text: String) { group.addView(label(text, 13f, secondary).apply { setPadding(0, dp(12), 0, dp(12)) }) }
}
