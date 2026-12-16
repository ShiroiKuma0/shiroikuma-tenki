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

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.CornerPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import org.breezyweather.R
import kotlin.math.abs

/**
 * shiroikuma fork: the locations as folder tabs across the top of the weather pane, the look of
 * 白い熊 書類管理's tab bar. A border line runs under the background tabs, turns up the left side
 * of the active one, along its top, slants down on its right and runs on under the rest.
 *
 * A tap switches to that location; held, a tab can be carried sideways to reorder the locations
 * (the same order as the list), and held and let go without moving it opens the tab's menu;
 * "+" opens the location search.
 */
class TenkiLocationTabBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : HorizontalScrollView(context, attrs) {

    class Tab(val title: String, val isSelected: Boolean)

    private val row = TabRow(context)

    init {
        isHorizontalScrollBarEnabled = false
        isFillViewport = true
        addView(row, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
    }

    private var downX = 0f
    private var downY = 0f

    /**
     * shiroikuma fork: a row wider than the screen keeps a sideways swipe for itself. Without this
     * the swipe that switches locations took every horizontal drag, and tabs cut off at the edge
     * could not be reached. A drag that turns out vertical goes back to the page.
     */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        val scrollable = canScrollHorizontally(1) || canScrollHorizontally(-1)
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                if (scrollable) parent?.requestDisallowInterceptTouchEvent(true)
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                val dx = kotlin.math.abs(ev.x - downX)
                val dy = kotlin.math.abs(ev.y - downY)
                if (scrollable && dy > dx && dy > 8 * resources.displayMetrics.density) {
                    parent?.requestDisallowInterceptTouchEvent(false)
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    fun setTabs(
        tabs: List<Tab>,
        onSelect: (index: Int) -> Unit,
        onReorder: ((from: Int, to: Int) -> Unit)?,
        onMenu: ((index: Int, anchor: View) -> Unit)?,
        onNew: (() -> Unit)?,
        newDescription: String? = null,
    ) {
        row.rebuild(tabs, onSelect, onReorder, onMenu, onNew, newDescription)
        // Bring the active tab into view once it has been laid out.
        post {
            row.selectedTabView?.let {
                smoothScrollTo((it.left - width / 4).coerceAtLeast(0), 0)
            }
        }
    }

    private class TabRow(context: Context) : LinearLayout(context) {
        private val density = resources.displayMetrics.density
        private val slantPx = 10 * density
        private val activeTopMarginPx = (4 * density).toInt()
        private val inactiveHeightPx = (34 * density).toInt()
        private val touchSlopPx = 8 * density
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * density
            pathEffect = CornerPathEffect(8 * density)
        }
        private val shadedPaint = Paint(borderPaint)

        private var tabCount = 0
        var selectedTabView: View? = null
            private set

        private var onReorder: (Int, Int) -> Unit = { _, _ -> }
        private var onMenu: (Int, View) -> Unit = { _, _ -> }

        // Drag state: the held tab follows the finger; the others make room; release commits.
        private var draggedView: View? = null
        private var dragStartIndex = 0
        private var dragDownRawX = 0f
        private var dragExceededSlop = false

        init {
            orientation = HORIZONTAL
            gravity = Gravity.BOTTOM
            setWillNotDraw(false)
        }

        fun rebuild(
            tabs: List<Tab>,
            onSelect: (Int) -> Unit,
            onReorder: ((Int, Int) -> Unit)?,
            onMenu: ((Int, View) -> Unit)?,
            onNew: (() -> Unit)?,
            newDescription: String? = null,
        ) {
            endDrag()
            this.onReorder = onReorder ?: { _, _ -> }
            this.onMenu = onMenu ?: { _, _ -> }
            removeAllViews()
            tabCount = tabs.size
            selectedTabView = null
            val ui = TenkiUiState.getInstance(context)
            val accent = ui.role(TenkiRole.TAB_LABEL)
            val dimmed = ui.role(TenkiRole.TAB_DIM)
            borderPaint.color = ui.role(TenkiRole.TAB_FRAME)
            shadedPaint.color = ColorUtils.setAlphaComponent(ui.role(TenkiRole.TAB_FRAME), 100)

            tabs.forEachIndexed { index, tab ->
                val view = TextView(context).apply {
                    text = tab.title
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    maxWidth = (200 * density).toInt()
                    gravity = Gravity.CENTER_VERTICAL
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    setTextColor(if (tab.isSelected) accent else dimmed)
                    paint.isFakeBoldText = tab.isSelected
                    setPadding((12 * density).toInt(), 0, (8 * density).toInt(), 0)
                    setOnClickListener { onSelect(index) }
                    // shiroikuma fork: a bar with nothing to reorder or offer keeps its tabs to taps
                    if (onReorder != null || onMenu != null) {
                        setOnLongClickListener { beginDrag(it) }
                        setOnTouchListener { v, event -> onDragTouch(v, event) }
                    }
                }
                val params = LayoutParams(
                    LayoutParams.WRAP_CONTENT,
                    if (tab.isSelected) LayoutParams.MATCH_PARENT else inactiveHeightPx
                )
                params.marginEnd = slantPx.toInt()
                if (tab.isSelected) params.topMargin = activeTopMarginPx
                addView(view, params)
                if (tab.isSelected) selectedTabView = view
            }

            if (onNew == null) {
                invalidate()
                return
            }
            val addButton = ImageButton(context).apply {
                setImageResource(R.drawable.tenki_ic_add)
                imageTintList = ColorStateList.valueOf(accent)
                background = null
                contentDescription = newDescription ?: context.getString(R.string.action_add_new_location)
                setOnClickListener { onNew() }
            }
            addView(
                addButton,
                LayoutParams((40 * density).toInt(), (40 * density).toInt())
                    .apply { marginEnd = (4 * density).toInt() }
            )
            invalidate()
        }

        private fun beginDrag(view: View): Boolean {
            draggedView = view
            dragStartIndex = indexOfChild(view)
            dragExceededSlop = false
            view.alpha = 0.7f
            view.translationZ = 4 * density
            parent?.requestDisallowInterceptTouchEvent(true)
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            return true
        }

        @SuppressLint("ClickableViewAccessibility")
        private fun onDragTouch(view: View, event: MotionEvent): Boolean {
            if (draggedView !== view) {
                if (event.actionMasked == MotionEvent.ACTION_DOWN) dragDownRawX = event.rawX
                return false
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - dragDownRawX
                    if (abs(dx) > touchSlopPx) dragExceededSlop = true
                    view.translationX = dx
                    updateDragShifts(view)
                    invalidate()
                }
                MotionEvent.ACTION_UP -> {
                    val targetIndex = dragTargetIndex(view)
                    val from = dragStartIndex
                    val moved = dragExceededSlop && targetIndex != from
                    val heldStill = !dragExceededSlop
                    endDrag()
                    when {
                        moved -> onReorder(from, targetIndex)
                        heldStill -> onMenu(from, view)
                    }
                }
                MotionEvent.ACTION_CANCEL -> endDrag()
            }
            return true
        }

        private fun dragTargetIndex(dragged: View): Int {
            val draggedCenter = dragged.left + dragged.width / 2f + dragged.translationX
            var index = 0
            for (i in 0 until tabCount) {
                val child = getChildAt(i)
                if (child === dragged) continue
                if ((child.left + child.right) / 2f < draggedCenter) index++
            }
            return index
        }

        private fun updateDragShifts(dragged: View) {
            val targetIndex = dragTargetIndex(dragged)
            val shiftPx = (dragged.width + slantPx).let { if (targetIndex >= dragStartIndex) -it else it }
            for (i in 0 until tabCount) {
                val child = getChildAt(i)
                if (child === dragged) continue
                val between = if (targetIndex >= dragStartIndex) {
                    i in (dragStartIndex + 1)..targetIndex
                } else {
                    i in targetIndex until dragStartIndex
                }
                val translation = if (between) shiftPx else 0f
                if (child.translationX != translation) {
                    child.animate().translationX(translation).setDuration(100).start()
                }
            }
        }

        private fun endDrag() {
            val view = draggedView ?: return
            draggedView = null
            view.alpha = 1f
            view.translationZ = 0f
            for (i in 0 until childCount) {
                val child = getChildAt(i)
                child.animate().cancel()
                child.translationX = 0f
            }
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val bottom = height - borderPaint.strokeWidth / 2
            val endX = width.toFloat()
            val selected = selectedTabView

            // The tabs in the background: their own outlines, shaded.
            for (i in 0 until tabCount) {
                val child = getChildAt(i)
                if (child == null || child === selected) continue
                val left = child.left + child.translationX
                val right = child.right + child.translationX
                val top = child.top.toFloat() + borderPaint.strokeWidth / 2
                val path = Path()
                path.moveTo(left, bottom)
                path.lineTo(left, top)
                path.lineTo(right, top)
                path.lineTo(right + slantPx, bottom)
                canvas.drawPath(path, shadedPaint)
            }

            // The border line, wrapping around the active tab.
            val path = Path()
            if (selected == null) {
                path.moveTo(0f, bottom)
                path.lineTo(endX, bottom)
            } else {
                val left = selected.left + selected.translationX
                val right = selected.right + selected.translationX
                val top = selected.top.toFloat() + borderPaint.strokeWidth / 2
                path.moveTo(0f, bottom)
                path.lineTo(left, bottom)
                path.lineTo(left, top)
                path.lineTo(right, top)
                path.lineTo(right + slantPx, bottom)
                path.lineTo(endX, bottom)
            }
            canvas.drawPath(path, borderPaint)
        }
    }
}
