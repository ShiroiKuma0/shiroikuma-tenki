/*
 * This file is part of 白い熊 天気, a fork of Breezy Weather.
 *
 * It is free software: you can redistribute it and/or modify it under the terms of the GNU Lesser
 * General Public License as published by the Free Software Foundation, version 3 of the License.
 */

package org.breezyweather.tenki

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import org.breezyweather.R
import org.breezyweather.tenki.TenkiRefreshProgress.Status

/**
 * shiroikuma fork: the progress of a refresh started by the pull-down — every step listed with
 * what it fetches, a bar for the whole and a bar under each step still running, the time taken —
 * with Hide, which lets the refresh run on out of sight, and Cancel, which stops it.
 */
class TenkiRefreshDialog(
    context: Context,
    private val onHide: () -> Unit,
    private val onCancel: () -> Unit,
    private val onClose: () -> Unit,
    private val onAction: (key: String) -> Unit = {},
) : Dialog(context) {

    private val ui = TenkiUiState.getInstance(context)
    private val accent = ui.accentColor
    private val dim = ColorUtils.blendARGB(Color.BLACK, accent, 0.55f)

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, context.resources.displayMetrics)

    private val title = text(18f, accent, bold = true)
    private val summary = text(13f, accent)
    private val overall = bar(determinate = true)
    private val rows = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val buttons = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.END
    }
    private var state: TenkiRefreshProgress.State? = null
    private var finishedButtons = false

    private val ticker = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            state?.let { render(it) }
            if (state?.finished == false) ticker.postDelayed(this, 1000)
        }
    }

    init {
        setCancelable(false) // a tap outside is no answer: Hide and Cancel say what happens next
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(18f).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(ui.background)
                cornerRadius = dp(16f)
                setStroke(dp(1.25f).toInt().coerceAtLeast(1), accent)
            }
            addView(title)
            addView(summary, margins(top = 4f))
            addView(overall, margins(top = 10f, height = dp(8f).toInt()))
            // Weighted, so that a list taller than the screen shrinks to the room left over and
            // scrolls, instead of pushing the buttons below it out of the window (seen on the
            // unfolded Fold6 with 34 steps: no Cancel / Hide while running, no Close after).
            addView(
                ScrollView(context).apply { addView(rows) },
                margins(top = 12f).apply { weight = 1f }
            )
            addView(buttons, margins(top = 14f))
        }
        setContentView(
            FrameLayout(context).apply { addView(panel) },
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        setOnDismissListener { ticker.removeCallbacks(tick) }
    }

    override fun onStart() {
        super.onStart()
        val metrics = context.resources.displayMetrics
        window?.setLayout(
            minOf(metrics.widthPixels - dp(32f).toInt(), dp(520f).toInt()),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        ticker.post(tick)
    }

    private fun margins(top: Float = 0f, height: Int = ViewGroup.LayoutParams.WRAP_CONTENT) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height).apply { topMargin = dp(top).toInt() }

    private fun text(size: Float, color: Int, bold: Boolean = false) = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun bar(determinate: Boolean) =
        ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = !determinate
            max = 1000
            progressTintList = ColorStateList.valueOf(accent)
            progressBackgroundTintList = ColorStateList.valueOf(dim)
            indeterminateTintList = ColorStateList.valueOf(accent)
        }

    /** The house pill: outlined, never filled — a thick frame and bold text for the main action. */
    private fun pill(
        label: Int,
        main: Boolean,
        color: Int = accent,
        onClick: () -> Unit,
    ) = TextView(context).apply {
        setText(label)
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        if (main) typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        val h = dp(10f).toInt()
        setPadding(dp(22f).toInt(), h, dp(22f).toInt(), h)
        background = GradientDrawable().apply {
            cornerRadius = dp(24f)
            setColor(Color.TRANSPARENT)
            setStroke(dp(if (main) 3f else 1.25f).toInt().coerceAtLeast(1), color)
        }
        setOnClickListener { onClick() }
    }

    private fun setButtons(finished: Boolean) {
        if (buttons.childCount > 0 && finished == finishedButtons) return
        finishedButtons = finished
        buttons.removeAllViews()
        val gap = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(10f).toInt() }
        if (finished) {
            buttons.addView(pill(R.string.tenki_refresh_close, main = true) { onClose() }, gap)
        } else {
            buttons.addView(pill(
                    R.string.tenki_refresh_cancel,
                    main = false,
                    // A destructive action lends its red to frame and label, still unfilled
                    color = org.breezyweather.tenki.TenkiUiState.getInstance(context).warnColor
                ) { onCancel() }, gap)
            buttons.addView(pill(R.string.tenki_refresh_hide, main = true) { onHide() }, gap)
        }
    }

    private fun seconds(from: Long, to: Long?) =
        context.getString(R.string.tenki_refresh_seconds, ((to ?: System.currentTimeMillis()) - from) / 1000)

    fun render(s: TenkiRefreshProgress.State) {
        state = s
        title.text = context.getString(
            when {
                s.cancelled -> R.string.tenki_refresh_title_cancelled
                s.finished -> R.string.tenki_refresh_title_done
                else -> R.string.tenki_refresh_title
            },
            s.place
        )
        val running = s.items.count { it.status == Status.RUNNING }
        summary.text = buildString {
            append(context.getString(R.string.tenki_refresh_steps, s.completed, s.total))
            if (running > 0) append(" · ").append(context.getString(R.string.tenki_refresh_running, running))
            if (s.failed > 0) append(" · ").append(context.getString(R.string.tenki_refresh_failed_count, s.failed))
            append(" · ").append(seconds(s.startedAt, if (s.finished) s.items.mapNotNull { it.endedAt }.maxOrNull() else null))
        }
        overall.progress = if (s.total == 0) 0 else 1000 * s.completed / s.total

        // One row per step: its mark, its name and what it fetches, its status and time, and a bar
        // under it while it runs. Rebuilt whole: a dozen rows, once a second at most.
        rows.removeAllViews()
        s.items.forEach { item ->
            val color = when (item.status) {
                Status.FAILED -> ui.warnColor
                Status.WAITING, Status.CANCELLED -> dim
                else -> accent
            }
            val line = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            line.addView(
                text(15f, color, bold = true).apply {
                    text = when (item.status) {
                        Status.WAITING -> "○"
                        Status.RUNNING -> "◐"
                        Status.DONE -> "✓"
                        Status.FRESH -> "✓"
                        Status.FAILED -> "✕"
                        Status.CANCELLED -> "–"
                    }
                    minWidth = dp(24f).toInt()
                }
            )
            line.addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(text(14f, color, bold = item.status == Status.RUNNING).apply { text = item.name })
                    item.detail?.let { addView(text(12f, dim).apply { text = it }) }
                    // What the reader can do by hand: a thin pill, opening something (›)
                    item.action?.takeIf { item.status != Status.RUNNING }?.let { label ->
                        addView(
                            TextView(context).apply {
                                text = "$label  ›"
                                setTextColor(accent)
                                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                                setPadding(dp(14f).toInt(), dp(5f).toInt(), dp(14f).toInt(), dp(5f).toInt())
                                background = GradientDrawable().apply {
                                    cornerRadius = dp(20f)
                                    setColor(Color.TRANSPARENT)
                                    setStroke(dp(1.25f).toInt().coerceAtLeast(1), accent)
                                }
                                setOnClickListener { onAction(item.key) }
                            },
                            LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            ).apply { topMargin = dp(5f).toInt() }
                        )
                    }
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            line.addView(
                text(12f, color).apply {
                    gravity = Gravity.END
                    text = buildString {
                        append(
                            context.getString(
                                when (item.status) {
                                    Status.WAITING -> R.string.tenki_refresh_waiting
                                    Status.RUNNING -> R.string.tenki_refresh_downloading
                                    Status.DONE -> R.string.tenki_refresh_item_done
                                    Status.FRESH -> R.string.tenki_refresh_fresh
                                    Status.FAILED -> R.string.tenki_refresh_item_failed
                                    Status.CANCELLED -> R.string.tenki_refresh_item_cancelled
                                }
                            )
                        )
                        item.startedAt?.let { append("\n").append(seconds(it, item.endedAt)) }
                    }
                }
            )
            rows.addView(line, margins(top = 8f))
            if (item.status == Status.RUNNING) {
                rows.addView(bar(determinate = false), margins(top = 2f, height = dp(4f).toInt()))
            }
        }
        setButtons(s.finished)
        if (!s.finished) {
            ticker.removeCallbacks(tick)
            ticker.postDelayed(tick, 1000)
        }
    }
}
