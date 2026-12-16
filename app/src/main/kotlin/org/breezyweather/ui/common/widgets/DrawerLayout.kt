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

package org.breezyweather.ui.common.widgets

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.SystemClock
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.annotation.FloatRange
import androidx.core.content.edit
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isNotEmpty
import org.breezyweather.R
import org.breezyweather.common.extensions.dpToPx
import org.breezyweather.common.extensions.getTabletListAdaptiveWidth
import org.breezyweather.common.extensions.isLandscape
import org.breezyweather.common.extensions.isRtl
import org.breezyweather.tenki.TenkiUiState
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class DrawerLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : ViewGroup(context, attrs, defStyleAttr) {
    private var mDrawer: View? = null
    private var mContent: View? = null
    private val splitPrefs = context.getSharedPreferences("tenki_split", Context.MODE_PRIVATE)
    private var mUnfold: Boolean

    // 0.0 - fold, 1.0 - unfold
    @FloatRange(from = 0.0, to = 1.0)
    private var mProgress: Float
    private var mProgressAnimator: ValueAnimator? = null

    init {
        val a = context.obtainStyledAttributes(attrs, R.styleable.DrawerLayout, defStyleAttr, 0)
        mUnfold = a.getBoolean(R.styleable.DrawerLayout_unfold, false) && context.isLandscape &&
            !splitPrefs.getBoolean(KEY_SPLIT_COLLAPSED, false)
        mProgress = if (mUnfold) 1f else 0f
        a.recycle()
    }

    override fun generateDefaultLayoutParams(): LayoutParams {
        return LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
    }

    override fun generateLayoutParams(attrs: AttributeSet): LayoutParams {
        return LayoutParams(context, attrs)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        if (isNotEmpty()) {
            mDrawer = getChildAt(0)
        }
        if (childCount > 1) {
            mContent = getChildAt(1)
        }
        var lp: LayoutParams
        mDrawer?.let { drawer ->
            lp = drawer.layoutParams
            var width = lp.width
            if (width == LayoutParams.WRAP_CONTENT) {
                width = measuredWidth - context.getTabletListAdaptiveWidth(measuredWidth)
                if (width == 0) {
                    width = LayoutParams.MATCH_PARENT
                } else {
                    val minDrawerWidth = context.dpToPx(MIN_DRAWER_WIDTH_DP.toFloat()).toInt()
                    val maxDrawerWidth = context.dpToPx(MAX_DRAWER_WIDTH_DP.toFloat()).toInt()
                    width = max(width, minDrawerWidth)
                    width = min(width, maxDrawerWidth)
                    // shiroikuma fork: the width the divider was dragged to wins.
                    splitActive = !context.isRtl
                    if (splitActive) width = currentListWidth(measuredWidth, width)
                }
            }
            if (width == LayoutParams.MATCH_PARENT) splitActive = false
            drawer.measure(
                getChildMeasureSpec(widthMeasureSpec, 0, width),
                getChildMeasureSpec(heightMeasureSpec, 0, lp.height)
            )
            mContent?.let { content ->
                lp = content.layoutParams
                if (drawer.measuredWidth == measuredWidth) {
                    content.measure(
                        getChildMeasureSpec(widthMeasureSpec, 0, lp.width),
                        getChildMeasureSpec(heightMeasureSpec, 0, lp.height)
                    )
                } else {
                    val widthUsed = (drawer.measuredWidth * mProgress).toInt()
                    content.measure(
                        getChildMeasureSpec(widthMeasureSpec, widthUsed, lp.width),
                        getChildMeasureSpec(heightMeasureSpec, 0, lp.height)
                    )
                }
            }
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        if (isNotEmpty()) {
            mDrawer = getChildAt(0)
        }
        if (childCount > 1) {
            mContent = getChildAt(1)
        }
        // shiroikuma fork: the location list is a RecyclerView inside Compose, which does not
        // re-measure its rows when only its width changes inside a layout pass. Whenever the pane
        // takes a new width — every step of a drag included — lay its whole tree out once more,
        // right after this pass, so the cards follow the divider live.
        mDrawer?.let { drawer ->
            if (drawer.measuredWidth != lastDrawerWidth) {
                lastDrawerWidth = drawer.measuredWidth
                removeCallbacks(relayoutDrawer)
                post(relayoutDrawer)
            }
        }
        if (context.isRtl) {
            mDrawer?.let { drawer ->
                drawer.layout(
                    (measuredWidth - drawer.measuredWidth * mProgress).toInt(),
                    0,
                    (measuredWidth + drawer.measuredWidth * (1 - mProgress)).toInt(),
                    drawer.measuredHeight
                )
                mContent?.let { content ->
                    content.layout(
                        0,
                        0,
                        drawer.left,
                        content.measuredHeight
                    )
                }
            }
        } else {
            mDrawer?.let { drawer ->
                drawer.layout(
                    (drawer.measuredWidth * (mProgress - 1)).toInt(),
                    0,
                    (drawer.measuredWidth * mProgress).toInt(),
                    drawer.measuredHeight
                )
                mContent?.let { content ->
                    content.layout(
                        drawer.right,
                        0,
                        drawer.right + content.measuredWidth,
                        content.measuredHeight
                    )
                }
            }
        }
    }

    var isUnfold: Boolean
        get() = mUnfold
        set(unfold) {
            if (mUnfold == unfold) {
                return
            }
            mUnfold = unfold
            splitPrefs.edit { putBoolean(KEY_SPLIT_COLLAPSED, !unfold) }
            mProgressAnimator?.let {
                it.cancel()
                mProgressAnimator = null
            }
            mProgressAnimator = generateProgressAnimator(mProgress, if (unfold) 1f else 0f).also { it.start() }
        }

    private fun generateProgressAnimator(from: Float, to: Float): ValueAnimator {
        return ValueAnimator.ofFloat(from, to).apply {
            addUpdateListener { animation: ValueAnimator -> setProgress(animation.animatedValue as Float) }
            duration = (abs(from - to) * 450).toLong()
            interpolator = DecelerateInterpolator(2f)
        }
    }

    private fun setProgress(progress: Float) {
        mProgress = progress
        requestLayout()
    }

    // ---- shiroikuma fork: a pull bar on the divider, as in 白い熊 GNU Jami (2026-12-16) ----------
    // Long-press the divider, or move the bar sideways, and drag: the list pane follows the finger
    // to any width. Dragged to the far left it folds away; the bar then waits at the left edge and
    // pulls it back out. Width and fold are remembered.

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val grabHalfWidth = (20 * density).toInt()
    private val minListWidth = (160 * density).toInt()
    private val minDetailWidth = (300 * density).toInt()
    private val collapseBelow = (96 * density).toInt()
    private val flingVelocity = 1200 * density
    private val handleWidth = 6 * density
    private val handleHeight = 72 * density
    private val dividerWidth = 1.25f * density

    /**
     * The bar is drawn at the very edge while the pane is folded away, but it can be grabbed up to
     * here: the system's back gesture owns the outermost strip on EMUI whatever the exclusion rects
     * say, so a touch just inside the edge has to work too.
     */
    private val foldedBarX = 22 * density

    /** Both panes can stand side by side here (landscape, left to right). Set by onMeasure. */
    private var splitActive = false
    private var splitListDp = splitPrefs.getInt(KEY_SPLIT_LIST_DP, -1)
    private var dragging = false
    private var dragX = 0
    private var pendingGrab = false
    private var pendingHandle = false
    private var downX = 0f
    private var downY = 0f
    private var velocityTracker: VelocityTracker? = null
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val handleRect = RectF()
    private val exclusionRect = Rect()

    init {
        setWillNotDraw(false)
    }

    private fun maxListWidth(total: Int) = max(total - minDetailWidth, minListWidth)

    private fun currentListWidth(total: Int, default: Int): Int = when {
        // Never narrower than the minimum: below it the pane slides out of view instead, so its
        // list is never measured at a sliver's width (it would keep that width afterwards).
        dragging -> dragX.coerceIn(minListWidth, maxListWidth(total))
        splitListDp >= 0 -> (splitListDp * density).toInt().coerceIn(minListWidth, maxListWidth(total))
        else -> default
    }

    private val isFolded: Boolean
        get() = !mUnfold && mProgress == 0f

    /** X of the divider: the right edge of the list pane. */
    private fun dividerX(): Int = mDrawer?.right ?: 0

    private fun handleCenterY(): Float = (dividerTop() + height) / 2f

    /** The divider starts below the status bar. */
    private fun dividerTop(): Int =
        ViewCompat.getRootWindowInsets(this)?.getInsets(WindowInsetsCompat.Type.statusBars())?.top ?: 0

    private fun inGrabZone(x: Float, y: Float): Boolean {
        if (!splitActive) return false
        return if (isFolded) inHandleZone(x, y) else abs(x - dividerX()) <= grabHalfWidth
    }

    /** The bar: on the divider, or at the left edge while the list pane is folded away. */
    private fun inHandleZone(x: Float, y: Float): Boolean {
        if (!splitActive) return false
        if (isFolded) {
            return x <= foldedBarX + grabHalfWidth * 1.5f &&
                abs(y - handleCenterY()) <= handleHeight / 2 + grabHalfWidth
        }
        val cx = dividerX().toFloat()
        return abs(x - cx) <= grabHalfWidth &&
            abs(y - handleCenterY()) <= handleHeight / 2 + grabHalfWidth
    }

    private val grabRunnable = Runnable { startDrag() }

    private fun startDrag() {
        if (!pendingGrab) return
        removeCallbacks(grabRunnable)
        pendingGrab = false
        mProgressAnimator?.cancel()
        mProgressAnimator = null
        dragX = if (isFolded) 0 else dividerX()
        dragging = true
        mUnfold = true
        mProgress = dragProgress()
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        parent?.requestDisallowInterceptTouchEvent(true)
        // Take the gesture away from the pane under the finger, its own long-press included.
        val now = SystemClock.uptimeMillis()
        val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, downX, downY, 0)
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
        requestLayout()
        invalidate()
    }

    private fun endDrag(commit: Boolean) {
        val vx = velocityTracker?.let { it.computeCurrentVelocity(1000); it.xVelocity } ?: 0f
        velocityTracker?.recycle()
        velocityTracker = null
        dragging = false
        if (commit) {
            if (dragX < collapseBelow || (vx < -flingVelocity && dragX < width / 2)) {
                mUnfold = false
                mProgress = 0f
            } else {
                mProgress = 1f
                splitListDp = (dragX.coerceIn(minListWidth, maxListWidth(width)) / density).toInt()
            }
            splitPrefs.edit {
                putInt(KEY_SPLIT_LIST_DP, splitListDp)
                putBoolean(KEY_SPLIT_COLLAPSED, !mUnfold)
            }
        } else {
            mProgress = if (mUnfold) 1f else 0f
        }
        // The list inside (a RecyclerView in Compose) does not re-measure its rows by itself
        // when only its width changed; make every view in the pane lay out again.
        mDrawer?.let { relayoutTree(it) }
        requestLayout()
        invalidate()
    }

    private var lastDrawerWidth = -1
    private val relayoutDrawer = Runnable { mDrawer?.let { relayoutTree(it); it.requestLayout() } }

    /** How far the pane is out while the finger is left of its minimum width. */
    private fun dragProgress(): Float = (dragX.toFloat() / minListWidth).coerceIn(0f, 1f)

    private fun relayoutTree(view: View) {
        view.forceLayout()
        view.invalidate()
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) relayoutTree(view.getChildAt(i))
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                removeCallbacks(grabRunnable)
                if (dragging) endDrag(false)
                pendingGrab = inGrabZone(ev.x, ev.y)
                pendingHandle = inHandleZone(ev.x, ev.y)
                if (pendingGrab) {
                    downX = ev.x
                    downY = ev.y
                    velocityTracker = VelocityTracker.obtain().also { it.addMovement(ev) }
                    // Posted before the panes see the event, so it runs before their own long-press.
                    postDelayed(grabRunnable, ViewConfiguration.getLongPressTimeout().toLong())
                    super.dispatchTouchEvent(ev)
                    return true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragging) {
                    velocityTracker?.addMovement(ev)
                    val x = ev.x.toInt()
                    if (x != dragX) {
                        dragX = x
                        mProgress = dragProgress()
                        requestLayout()
                        invalidate()
                    }
                    return true
                }
                // On the bar a sideways move starts the drag at once; a tap still goes through.
                if (pendingGrab && pendingHandle && abs(ev.x - downX) > touchSlop &&
                    abs(ev.x - downX) > abs(ev.y - downY)
                ) {
                    startDrag()
                    dragX = ev.x.toInt()
                    mProgress = dragProgress()
                    requestLayout()
                    return true
                }
                if (pendingGrab && (abs(ev.x - downX) > touchSlop || abs(ev.y - downY) > touchSlop)) {
                    pendingGrab = false
                    removeCallbacks(grabRunnable)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                // A tap on the bar folds the pane away, or brings it back out, as the ☰ button does.
                if (ev.actionMasked == MotionEvent.ACTION_UP && !dragging && pendingGrab && pendingHandle &&
                    abs(ev.x - downX) <= touchSlop && abs(ev.y - downY) <= touchSlop
                ) {
                    pendingGrab = false
                    removeCallbacks(grabRunnable)
                    velocityTracker?.recycle()
                    velocityTracker = null
                    val cancel = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
                    super.dispatchTouchEvent(cancel)
                    cancel.recycle()
                    isUnfold = isFolded
                    return true
                }
                pendingGrab = false
                removeCallbacks(grabRunnable)
                if (dragging) {
                    velocityTracker?.addMovement(ev)
                    endDrag(ev.actionMasked == MotionEvent.ACTION_UP)
                    return true
                }
                velocityTracker?.recycle()
                velocityTracker = null
            }
            else -> if (dragging) return true
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (!splitActive) return
        handlePaint.color = TenkiUiState.getInstance(context).accentColor
        val folded = isFolded && !dragging
        val x = dividerX().toFloat()
        if (!folded) {
            canvas.drawRect(x - dividerWidth / 2, dividerTop().toFloat(), x + dividerWidth / 2, height.toFloat(), handlePaint)
        }
        // The bar rides the divider; while the list pane is folded away it waits at the left edge.
        val cx = if (folded) handleWidth else x
        val left = max(cx - handleWidth / 2, handleWidth / 2)
        val cy = handleCenterY()
        handleRect.set(left, cy - handleHeight / 2, left + handleWidth, cy + handleHeight / 2)
        canvas.drawRoundRect(handleRect, handleWidth / 2, handleWidth / 2, handlePaint)
        updateGestureExclusion(folded)
    }

    /** Keeps the system's back swipe off the bar while the list pane is folded away. */
    private fun updateGestureExclusion(folded: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        if (folded) {
            val cy = handleCenterY().toInt()
            exclusionRect.set(
                0,
                cy - handleHeight.toInt(),
                (foldedBarX + grabHalfWidth * 1.5f).toInt(),
                cy + handleHeight.toInt()
            )
            systemGestureExclusionRects = listOf(exclusionRect)
        } else if (systemGestureExclusionRects.isNotEmpty()) {
            systemGestureExclusionRects = emptyList()
        }
    }

    companion object {
        private const val KEY_SPLIT_LIST_DP = "list_width_dp"
        private const val KEY_SPLIT_COLLAPSED = "list_folded"
        private const val MIN_DRAWER_WIDTH_DP = 280
        private const val MAX_DRAWER_WIDTH_DP = 320
    }
}
