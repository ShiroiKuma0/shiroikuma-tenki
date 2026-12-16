/*
 * This file is part of 白い熊 天気, a fork of Breezy Weather.
 *
 * It is free software: you can redistribute it and/or modify it under the terms of the GNU Lesser
 * General Public License as published by the Free Software Foundation, version 3 of the License.
 */

package org.breezyweather.tenki.climate

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import org.breezyweather.R
import org.breezyweather.tenki.TenkiUiState

/**
 * shiroikuma fork: adds an averaging period to the averages card — either fixed years (from, to)
 * or the latest so many complete years, which moves on by itself each January.
 */
class TenkiPeriodDialog(
    context: Context,
    private val onAdd: (id: String) -> Unit,
) : Dialog(context) {

    private val ui = TenkiUiState.getInstance(context)
    private val accent = ui.accentColor
    private val dimGold = ColorUtils.blendARGB(Color.BLACK, accent, 0.6f)
    private val last = TenkiClimate.lastCompleteYear()
    private var latest = false

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, context.resources.displayMetrics)

    private fun text(size: Float, color: Int, bold: Boolean = false) = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun picker(min: Int, max: Int, value: Int) = NumberPicker(context).apply {
        minValue = min
        maxValue = max
        this.value = value
        wrapSelectorWheel = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            textColor = accent
            selectionDividerHeight = dp(1.25f).toInt().coerceAtLeast(1)
        }
    }

    /** The house pill: outlined, never filled; [main] gets the thick frame and bold label. */
    private fun pill(label: String, main: Boolean, onClick: () -> Unit) = TextView(context).apply {
        text = label
        setTextColor(accent)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        typeface = if (main) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        gravity = Gravity.CENTER
        val h = dp(9f).toInt()
        setPadding(dp(18f).toInt(), h, dp(18f).toInt(), h)
        background = GradientDrawable().apply {
            cornerRadius = dp(24f)
            setColor(Color.TRANSPARENT)
            setStroke(dp(if (main) 3f else 1.25f).toInt().coerceAtLeast(1), accent)
        }
        setOnClickListener { onClick() }
    }

    private fun labelled(label: Int, picker: NumberPicker) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        addView(text(13f, dimGold, bold = true).apply { setText(label) })
        addView(picker)
    }

    init {
        val from = picker(TenkiClimate.EARLIEST_YEAR, last, 1961)
        val to = picker(TenkiClimate.EARLIEST_YEAR, last, 1990)
        val count = picker(1, last - TenkiClimate.EARLIEST_YEAR + 1, 20)
        val fixedRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(labelled(R.string.tenki_climate_period_from, from))
            addView(
                labelled(R.string.tenki_climate_period_to, to),
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(28f).toInt() }
            )
        }
        val latestRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(labelled(R.string.tenki_climate_period_count, count))
        }
        val warning = text(13f, ui.warnColor)
        val modes = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        fun current() = if (latest) {
            TenkiClimate.latestId(count.value)
        } else {
            TenkiClimate.fixedId(minOf(from.value, to.value), maxOf(from.value, to.value))
        }

        fun refresh() {
            modes.removeAllViews()
            val gap = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(10f).toInt() }
            modes.addView(
                pill(context.getString(R.string.tenki_climate_period_fixed), main = !latest) {
                    latest = false
                    refresh()
                },
                gap
            )
            modes.addView(
                pill(context.getString(R.string.tenki_climate_period_latest_n), main = latest) {
                    latest = true
                    refresh()
                }
            )
            fixedRow.visibility = if (latest) android.view.View.GONE else android.view.View.VISIBLE
            latestRow.visibility = if (latest) android.view.View.VISIBLE else android.view.View.GONE
            val exists = current() in TenkiClimate.periods(context)
            warning.visibility = if (exists) android.view.View.VISIBLE else android.view.View.GONE
            warning.setText(R.string.tenki_climate_period_exists)
        }
        listOf(from, to, count).forEach { it.setOnValueChangedListener { _, _, _ -> refresh() } }

        val buttons = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            addView(pill(context.getString(android.R.string.cancel), main = false) { dismiss() })
            addView(
                pill(context.getString(R.string.tenki_climate_period_add_button), main = true) {
                    val id = current()
                    if (id !in TenkiClimate.periods(context)) {
                        dismiss()
                        onAdd(id)
                    }
                },
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(10f).toInt() }
            )
        }

        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(18f).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(ui.background)
                cornerRadius = dp(16f)
                setStroke(dp(1.25f).toInt().coerceAtLeast(1), accent)
            }
            fun lp(top: Float) = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(top).toInt() }
            addView(text(18f, accent, bold = true).apply { setText(R.string.tenki_climate_period_dialog_title) })
            addView(modes, lp(14f))
            addView(fixedRow, lp(12f))
            addView(latestRow, lp(12f))
            // An explained row: the dim-gold rule at its left says it is a note, not a control
            addView(
                text(13f, dimGold).apply {
                    setText(R.string.tenki_climate_period_note)
                    val rule = dp(2f).toInt()
                    setPadding(dp(10f).toInt(), 0, 0, 0)
                    background = android.graphics.drawable.LayerDrawable(
                        arrayOf(ColorDrawable(dimGold), ColorDrawable(ui.background))
                    ).apply { setLayerInset(1, rule, 0, 0, 0) }
                },
                lp(10f)
            )
            addView(warning, lp(8f))
            addView(buttons, lp(16f))
        }
        setContentView(
            FrameLayout(context).apply { addView(panel) },
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        refresh()
    }

    override fun onStart() {
        super.onStart()
        val metrics = context.resources.displayMetrics
        window?.setLayout(
            minOf(metrics.widthPixels - dp(32f).toInt(), dp(460f).toInt()),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }
}
