/*
 * 白い熊 天気 (shiroikuma-tenki) fork: the same knobs, applied to the View world.
 * SPDX-License-Identifier: LGPL-3.0-only
 */

package org.breezyweather.tenki

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.cardview.widget.CardView
import androidx.core.widget.ImageViewCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip

/**
 * A good part of this app is still XML views — the locations list, the snackbar, the weather cards —
 * and `BreezyWeatherTheme` cannot reach any of it. These helpers paint those views from the very
 * same [TenkiUiState] the Compose side reads, so one slider moves both worlds.
 *
 * Every helper is a no-op when the 白い熊 天気 UI is switched off, leaving upstream's look intact.
 */
object TenkiViewTheme {

    /**
     * shiroikuma fork: a chooser's list in the house menu look — each value an outlined pill on
     * the ground, the one in use in the thick frame and bold; the list itself framed like a menu.
     */
    fun pillSpinner(spinner: androidx.appcompat.widget.AppCompatSpinner, items: Array<String>) {
        val context = spinner.context
        val ui = TenkiUiState.getInstance(context)
        val density = context.resources.displayMetrics.density
        fun dp(v: Float) = (v * density).toInt()
        spinner.setPopupBackgroundDrawable(
            GradientDrawable().apply {
                setColor(ui.background)
                setStroke(dp(1.25f).coerceAtLeast(1), ui.accentColor)
                cornerRadius = dp(14f).toFloat()
            }
        )
        spinner.adapter = object : android.widget.ArrayAdapter<String>(
            context,
            android.R.layout.simple_spinner_item,
            items
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                (super.getView(position, convertView, parent) as TextView).apply { setTextColor(ui.accentColor) }

            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                val chosen = position == spinner.selectedItemPosition
                val label = TextView(context).apply {
                    text = items[position]
                    setTextColor(ui.accentColor)
                    textSize = 16f
                    maxLines = 1
                    if (chosen) setTypeface(typeface, android.graphics.Typeface.BOLD)
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    minHeight = dp(44f)
                    setPadding(dp(16f), 0, dp(16f), 0)
                    background = GradientDrawable().apply {
                        setColor(ui.background)
                        setStroke(dp(if (chosen) 3f else 1.25f).coerceAtLeast(1), ui.accentColor)
                        cornerRadius = dp(100f).toFloat()
                    }
                }
                return android.widget.FrameLayout(context).apply {
                    setPadding(dp(8f), dp(3f), dp(8f), dp(3f))
                    addView(label, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                }
            }
        }
    }


    fun state(context: Context): TenkiUiState = TenkiUiState.getInstance(context)

    fun isEnabled(context: Context): Boolean = state(context).enabled

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    /**
     * The locations list row: black ground, yellow title, dimmed-yellow body, yellow icons, and the
     * house outline on the card — which is also the affordance that says the row can be pressed.
     */
    fun paintLocationCard(
        context: Context,
        card: MaterialCardView?,
        item: View?,
        titles: List<TextView?> = emptyList(),
        bodies: List<TextView?> = emptyList(),
        icons: List<ImageView?> = emptyList(),
        alerted: Boolean = false,
    ) {
        val ui = state(context)
        if (!ui.enabled) return

        item?.setBackgroundColor(ui.surface)
        card?.apply {
            setCardBackgroundColor(ui.surface)
            // A location with a weather alert keeps its mark: the frame in the warning red
            strokeColor = if (alerted) ui.role(TenkiRole.DELETE) else ui.borderColor
            strokeWidth = dp(context, ui.borderWidth)
            radius = dp(context, ui.cornerRadius).toFloat()
        }
        titles.forEach { it?.setTextColor(ui.textColor) }
        bodies.forEach { it?.setTextColor(ui.textDimColor) }
        icons.forEach { icon ->
            icon?.let { ImageViewCompat.setImageTintList(it, ColorStateList.valueOf(ui.iconColor)) }
        }
    }

    /**
     * A weather card on the main screen. Material tints a card's surface by its elevation, which on
     * black comes out a washed grey — so the elevation goes to 0 and the ground is set outright,
     * leaving pure black with the house outline.
     */
    fun paintMainCard(context: Context, card: MaterialCardView?, alert: Boolean = false) {
        val ui = state(context)
        if (!ui.enabled || card == null) return
        card.apply {
            elevation = 0f
            // The alert card's layout tints it Material pink; the tint would win over the ground
            backgroundTintList = null
            setCardBackgroundColor(ui.surface)
            // The alert card stays a warning: framed in red, at least 2 dp even with borders off
            strokeColor = if (alert) ui.role(TenkiRole.DELETE) else ui.borderColor
            strokeWidth = dp(context, if (alert) maxOf(ui.borderWidth, 2) else ui.borderWidth)
            radius = dp(context, ui.cornerRadius).toFloat()
        }
    }

    /**
     * A tag chip — the Conditions / Air quality / Wind row over a trend card.
     *
     * Unselected: black with a yellow outline and yellow text. Selected: reversed, yellow ground
     * with black text, which is the only state difference that survives a two-colour palette.
     */
    fun paintChip(context: Context, chip: Chip?, checked: Boolean) {
        val ui = state(context)
        if (!ui.enabled || chip == null) return
        chip.apply {
            chipBackgroundColor =
                ColorStateList.valueOf(if (checked) ui.accentColor else ui.background)
            setTextColor(if (checked) ui.background else ui.textColor)
            chipStrokeColor = ColorStateList.valueOf(ui.borderColor)
            chipStrokeWidth = dp(context, if (ui.borderWidth > 0) ui.borderWidth else 1).toFloat()
            // The tick would be black-on-yellow noise: the reversal already says "selected".
            isCheckedIconVisible = false
            rippleColor = ColorStateList.valueOf(ui.accentColor)
        }
    }

    /**
     * A trend card's tab button — the Conditions / Air quality / Wind row. These are
     * `MaterialButton`s in a `MaterialButtonGroup`, not chips, and they flip between checked and
     * unchecked without rebinding, so the colours have to be **state lists** rather than flat values.
     *
     * Unchecked: black with a yellow outline and yellow text. Checked: reversed — yellow ground,
     * black text — which is the only state difference a two-colour palette can carry.
     */
    fun paintTabButton(context: Context, button: MaterialButton?) {
        val ui = state(context)
        if (!ui.enabled || button == null) return

        val checkedState = intArrayOf(android.R.attr.state_checked)
        val anyState = intArrayOf()
        val grounds = ColorStateList(
            arrayOf(checkedState, anyState),
            intArrayOf(ui.accentColor, ui.background)
        )
        val marks = ColorStateList(
            arrayOf(checkedState, anyState),
            intArrayOf(ui.background, ui.textColor)
        )
        button.apply {
            backgroundTintList = grounds
            setTextColor(marks)
            iconTint = marks
            strokeColor = ColorStateList.valueOf(ui.borderColor)
            strokeWidth = dp(context, if (ui.borderWidth > 0) ui.borderWidth else 1)
            rippleColor = ColorStateList.valueOf(ui.accentColor)
        }
    }

    /**
     * The snackbar ("flash"): upstream paints it with the *inverse* surface, which on our black
     * ground is a light-grey slab with black text. Black ground, yellow text, yellow outline — and
     * the outline is drawn on the CardView itself so it survives the card's own corner radius.
     */
    fun paintSnackbar(context: Context, root: View?) {
        val ui = state(context)
        if (!ui.enabled || root == null) return

        val card = root.findFirstCardView()
        card?.apply {
            setCardBackgroundColor(ui.background)
            radius = dp(context, ui.cornerRadius).toFloat()
            foreground = if (ui.borderWidth > 0) {
                GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(context, ui.cornerRadius).toFloat()
                    setStroke(dp(context, ui.borderWidth), ui.borderColor)
                    setColor(android.graphics.Color.TRANSPARENT)
                }
            } else {
                null
            }
        }
        root.findViewById<TextView>(org.breezyweather.R.id.snackbar_text)?.setTextColor(ui.textColor)
        root.findViewById<TextView>(org.breezyweather.R.id.snackbar_action)?.setTextColor(ui.accentColor)
    }

    private fun View.findFirstCardView(): CardView? {
        if (this is CardView) return this
        if (this is ViewGroup) {
            for (index in 0 until childCount) {
                getChildAt(index).findFirstCardView()?.let { return it }
            }
        }
        return null
    }

    /**
     * The long-press label of every view under [root] that has one, in the house look. The
     * system's own tooltip cannot be restyled by an app (its attributes are private), so the text is
     * taken off the view and shown by [flashLabel] instead. Call it again after views are added; a
     * view that already answers a long press of its own keeps it.
     */
    fun houseTooltips(root: View) {
        if (android.os.Build.VERSION.SDK_INT < 26 || !state(root.context).enabled) return
        fun walk(view: View) {
            val text = view.tooltipText
            if (!text.isNullOrEmpty()) {
                view.tooltipText = null
                view.setOnLongClickListener {
                    flashLabel(it, text)
                    true
                }
            }
            if (view is android.view.ViewGroup) for (i in 0 until view.childCount) walk(view.getChildAt(i))
        }
        walk(root)
    }

    /** A short label by [anchor], black with the accent frame, gone after a moment. */
    fun flashLabel(anchor: View, text: CharSequence) {
        val context = anchor.context
        val ui = state(context)
        val label = android.widget.TextView(context).apply {
            this.text = text
            setTextColor(ui.role(TenkiRole.MENU_LABEL))
            textSize = 14f
            setPadding(dp(context, 12), dp(context, 6), dp(context, 12), dp(context, 6))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(ui.role(TenkiRole.MENU_GROUND))
                setStroke(dp(context, 1).coerceAtLeast(1), ui.role(TenkiRole.MENU_FRAME))
                cornerRadius = dp(context, 12).toFloat()
            }
        }
        val popup = android.widget.PopupWindow(
            label,
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
            false
        )
        anchor.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        popup.showAsDropDown(anchor, 0, dp(context, 4))
        anchor.postDelayed({ runCatching { popup.dismiss() } }, 1500)
    }
}

