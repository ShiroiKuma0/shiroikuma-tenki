/*
 * This file is part of Breezy Weather.
 *
 * Breezy Weather is free software: you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as published by the
 * Free Software Foundation, version 3 of the License.
 *
 * Breezy Weather is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY
 * or FITNESS FOR A PARTICULAR PURPOSE. See the GNU Lesser General Public
 * License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with Breezy Weather. If not, see <https://www.gnu.org/licenses/>.
 */

package org.breezyweather.tenki

import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.graphics.ColorUtils

/**
 * shiroikuma fork: a View-world popup menu in the settled black-yellow menu look — every action row
 * an outlined pill (1.25 dp) spanning the menu, its icon inside at the left coloured by what the
 * row does, a › at the right when the row opens something, a destructive row in the warning colour.
 */
object TenkiPillMenu {

    class Item(
        val label: String,
        @DrawableRes val icon: Int,
        /** The icon's colour role; the accent when null. */
        val iconColor: Int? = null,
        val opensSomething: Boolean = false,
        val destructive: Boolean = false,
        /** Shown dimmed to 38 %, and does nothing. */
        val enabled: Boolean = true,
        /** A clear line above this row, starting a new group. */
        val groupStart: Boolean = false,
        val onClick: () -> Unit,
    )

    fun show(anchor: View, items: List<Item>) {
        val context = anchor.context
        val ui = TenkiUiState.getInstance(context)
        val density = context.resources.displayMetrics.density
        fun dp(v: Float) = (v * density).toInt()

        var popup: PopupWindow? = null
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8f), dp(5f), dp(8f), dp(5f))
            background = GradientDrawable().apply {
                setColor(ui.role(TenkiRole.MENU_GROUND))
                setStroke(dp(1.25f).coerceAtLeast(1), ui.role(TenkiRole.MENU_FRAME))
                cornerRadius = dp(14f).toFloat()
            }
        }
        items.forEach { item ->
            val rowColor = if (item.destructive) ui.role(TenkiRole.DELETE) else ui.role(TenkiRole.MENU_LABEL)
            val iconColor = if (item.destructive) ui.role(TenkiRole.DELETE) else (item.iconColor ?: ui.role(TenkiRole.MENU_LABEL))
            val pill = GradientDrawable().apply {
                setColor(ui.role(TenkiRole.MENU_GROUND))
                setStroke(dp(1.25f).coerceAtLeast(1), rowColor)
                cornerRadius = dp(100f).toFloat()
            }
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(44f)
                setPadding(dp(14f), 0, dp(14f), 0)
                background = RippleDrawable(
                    ColorStateList.valueOf(ColorUtils.setAlphaComponent(rowColor, 77)),
                    pill,
                    null
                )
                isClickable = item.enabled
                if (item.enabled) {
                    setOnClickListener {
                        popup?.dismiss()
                        item.onClick()
                    }
                } else {
                    alpha = 0.38f
                }
            }
            if (item.groupStart && column.childCount > 0) {
                column.addView(
                    View(context).apply { setBackgroundColor(ui.role(TenkiRole.MENU_DIVIDER)) },
                    LinearLayout.LayoutParams(dp(240f), dp(1f).coerceAtLeast(1)).apply {
                        topMargin = dp(5f)
                        bottomMargin = dp(5f)
                    }
                )
            }
            row.addView(
                ImageView(context).apply {
                    setImageResource(item.icon)
                    imageTintList = ColorStateList.valueOf(iconColor)
                },
                LinearLayout.LayoutParams(dp(22f), dp(22f)).apply { marginEnd = dp(12f) }
            )
            row.addView(
                TextView(context).apply {
                    text = item.label
                    setTextColor(rowColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    maxLines = 1
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            if (item.opensSomething) {
                row.addView(
                    TextView(context).apply {
                        text = "›"
                        setTextColor(rowColor)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                    },
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginStart = dp(8f) }
                )
            }
            column.addView(
                row,
                LinearLayout.LayoutParams(dp(240f), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(3f)
                    bottomMargin = dp(3f)
                }
            )
        }
        popup = PopupWindow(
            column,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
            elevation = dp(6f).toFloat()
            isOutsideTouchable = true
            showAsDropDown(anchor, 0, dp(4f))
        }
    }
}
