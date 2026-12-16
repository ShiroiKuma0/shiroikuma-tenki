/*
 * This file is part of 白い熊 天気, a fork of Breezy Weather.
 *
 * It is free software: you can redistribute it and/or modify it under the terms of the GNU Lesser
 * General Public License as published by the Free Software Foundation, version 3 of the License.
 */

package org.breezyweather.ui.main.adapters.main.holder

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.format.DateFormat
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import androidx.core.graphics.ColorUtils
import org.breezyweather.R
import org.breezyweather.common.extensions.formatMeasure
import org.breezyweather.common.extensions.formatTime
import org.breezyweather.tenki.TenkiUiState
import org.breezyweather.tenki.climate.TenkiClimate
import org.breezyweather.unit.formatting.UnitWidth
import org.breezyweather.unit.precipitation.Precipitation.Companion.millimeters
import org.breezyweather.unit.precipitation.PrecipitationUnit
import org.breezyweather.unit.temperature.Temperature.Companion.celsius
import org.breezyweather.unit.temperature.TemperatureUnit
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.time.Duration.Companion.seconds

/**
 * shiroikuma fork: what the year-at-a-glance views draw — the normal, the recent period when there
 * is one, today’s row, and the units the reader has chosen.
 */
class ClimateYearData(
    val normal: TenkiClimate.Table,
    val recent: TenkiClimate.Table?,
    val todayRow: Int,
    val temperatureUnit: TemperatureUnit,
    val precipitationUnit: PrecipitationUnit,
)

private const val ROWS = 366
private const val RAIN_COLOR = 0xFF4FC3F7.toInt()
private const val MAX_DIAMETER_DP = 520f
private const val MIN_SCALE = 0.5f
private const val MAX_SCALE = 3f

private val MONTH_START = intArrayOf(0, 31, 60, 91, 121, 152, 182, 213, 244, 274, 305, 335)
private val MONTH_LENGTH = intArrayOf(31, 29, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)

/** shiroikuma fork: the drawing kit the five views share — sizes, colours, units, month bands. */
abstract class ClimateYearView(context: Context) : View(context) {

    /**
     * shiroikuma fork: the view's height, as a multiple of its first one — pinched up and down and
     * kept per kind ([scaleId]), so every period's copy of the view follows and it survives a
     * restart. Only the height scales; the text keeps its size, so a taller view shows the same
     * things with more room between them.
     */
    var scaleId: String? = null
        set(value) {
            field = value
            scale = value?.let { TenkiClimate.yearScale(context, it) } ?: 1f
        }
    var scale = 1f
        private set

    /** Told after a pinch has stored a new scale, so the other copies on the card can follow. */
    var onScaleChanged: ((Float) -> Unit)? = null

    fun applyScale(value: Float) {
        if (value == scale) return
        scale = value
        requestLayout()
        invalidate()
    }

    private val pinch = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                parent?.requestDisallowInterceptTouchEvent(true)
                return scaleId != null
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val previous = detector.previousSpanY
                if (previous <= 0f) return true
                val next = (scale * detector.currentSpanY / previous).coerceIn(MIN_SCALE, MAX_SCALE)
                if (abs(next - scale) < 0.005f) return true
                applyScale(next)
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                scaleId?.let { TenkiClimate.setYearScale(context, it, scale) }
                onScaleChanged?.invoke(scale)
            }
        }
    )
    private var pinching = false

    @SuppressLint("ClickableViewAccessibility")
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (scaleId != null) {
            pinch.onTouchEvent(event)
            if (event.pointerCount > 1 || pinch.isInProgress) {
                if (!pinching) {
                    pinching = true
                    // The ring's hand lets go when the second finger lands
                    super.dispatchTouchEvent(MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL })
                }
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            if (pinching) {
                if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                    pinching = false
                    parent?.requestDisallowInterceptTouchEvent(false)
                }
                return true
            }
            // The first finger must be claimed, or the second one never reaches this view
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                super.dispatchTouchEvent(event)
                return true
            }
        }
        return super.dispatchTouchEvent(event)
    }

    /** A height in dp, scaled by the pinch. */
    protected fun tall(value: Float) = dp(value) * scale

    var data: ClimateYearData? = null
        set(value) {
            field = value
            requestLayout()
            invalidate()
        }

    protected fun dp(value: Float) = value * resources.displayMetrics.density
    protected fun sp(value: Float) = value * resources.displayMetrics.scaledDensity

    protected val accent get() = TenkiUiState.getInstance(context).accentColor
    protected val dim get() = ColorUtils.blendARGB(Color.BLACK, accent, 0.55f)
    protected val band get() = ColorUtils.setAlphaComponent(accent, 0x1C)
    protected val faint get() = ColorUtils.setAlphaComponent(Color.WHITE, 0x30)

    protected val months: Array<String> = DateFormatSymbols.getInstance(Locale.getDefault()).shortMonths

    protected val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    protected val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    protected val text = Paint(Paint.ANTI_ALIAS_FLAG)
    protected val dash = DashPathEffect(floatArrayOf(dp(5f), dp(4f)), 0f)
    protected val dot = DashPathEffect(floatArrayOf(dp(1.5f), dp(3f)), 0f)

    protected fun ClimateYearData.t(c: Double) = c.celsius.toDouble(temperatureUnit)
    protected fun ClimateYearData.tText(c: Double) =
        c.celsius.formatMeasure(context, temperatureUnit, UnitWidth.NARROW, UnitWidth.NARROW)
    protected fun ClimateYearData.pText(mm: Double) =
        mm.millimeters.formatMeasure(context, precipitationUnit, UnitWidth.NARROW, UnitWidth.NARROW)

    protected fun List<TenkiClimate.Day>.mean(month: Int, of: (TenkiClimate.Day) -> Double) =
        subList(MONTH_START[month], MONTH_START[month] + MONTH_LENGTH[month]).map(of).filter { !it.isNaN() }
            .let { if (it.isEmpty()) Double.NaN else it.average() }

    protected fun List<TenkiClimate.Day>.sum(month: Int, of: (TenkiClimate.Day) -> Double) =
        subList(MONTH_START[month], MONTH_START[month] + MONTH_LENGTH[month]).map(of).filter { !it.isNaN() }.sum()

    /** The text paint set up for one call: size in sp, colour, weight, alignment. */
    protected fun label(sizeSp: Float, color: Int, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) =
        text.apply {
            textSize = sp(sizeSp)
            this.color = color
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            textAlign = align
        }

    /** Draws [s] at most [maxWidth] wide: a value that does not fit is set smaller, never cut. */
    protected fun Canvas.fitText(s: String, x: Float, y: Float, maxWidth: Float, paint: Paint) {
        val size = paint.textSize
        val width = paint.measureText(s)
        if (width > maxWidth && width > 0) paint.textSize = size * maxWidth / width
        drawText(s, x, y, paint)
        paint.textSize = size
    }

    /**
     * The month bands every straight chart shares: every other month shaded, a line where each one
     * starts, its name above, and today as a dashed white line.
     */
    protected fun Canvas.months(d: ClimateYearData, left: Float, right: Float, top: Float, bottom: Float, names: Boolean) {
        val x = { row: Float -> left + (right - left) * row / ROWS }
        for (m in 0 until 12) {
            if (m % 2 == 1) {
                fill.color = band
                drawRect(x(MONTH_START[m].toFloat()), top, x((MONTH_START[m] + MONTH_LENGTH[m]).toFloat()), bottom, fill)
            }
            stroke.color = dim
            stroke.strokeWidth = dp(1f)
            stroke.pathEffect = null
            drawLine(x(MONTH_START[m].toFloat()), top, x(MONTH_START[m].toFloat()), bottom, stroke)
            if (names) {
                val p = label(10f, accent, align = Paint.Align.CENTER)
                fitText(
                    months[m],
                    x(MONTH_START[m] + MONTH_LENGTH[m] / 2f),
                    top - dp(4f),
                    (right - left) / 12f - dp(1f),
                    p
                )
            }
        }
        stroke.color = Color.WHITE
        stroke.strokeWidth = dp(1.5f)
        stroke.pathEffect = dash
        drawLine(x(d.todayRow + 0.5f), top, x(d.todayRow + 0.5f), bottom, stroke)
        stroke.pathEffect = null
    }

    /** A daily series as one line, broken where a day has no value. */
    protected fun Canvas.series(
        values: List<Double>,
        x: (Float) -> Float,
        y: (Double) -> Float,
        color: Int,
        width: Float,
        effect: DashPathEffect? = null,
    ) {
        val path = Path()
        var open = false
        values.forEachIndexed { row, v ->
            if (v.isNaN()) {
                open = false
            } else if (!open) {
                path.moveTo(x(row + 0.5f), y(v))
                open = true
            } else {
                path.lineTo(x(row + 0.5f), y(v))
            }
        }
        stroke.color = color
        stroke.strokeWidth = width
        stroke.pathEffect = effect
        stroke.strokeJoin = Paint.Join.ROUND
        drawPath(path, stroke)
        stroke.pathEffect = null
    }

    /** A temperature scale fitted to [values], in the reader’s unit, on round fives. */
    protected fun ClimateYearData.scale(values: List<Double>): Pair<Double, Double> {
        val v = values.filter { !it.isNaN() }.map { t(it) }
        if (v.isEmpty()) return 0.0 to 1.0
        val lo = floor(v.min() / 5) * 5
        val hi = ceil(v.max() / 5) * 5
        return lo to if (hi > lo) hi else lo + 5
    }

    /** The calendar date of a row, as the locale writes a day and month. */
    protected fun dateOf(row: Int): String {
        val calendar = Calendar.getInstance().apply {
            clear()
            set(2024, Calendar.JANUARY, 1) // a leap year, so the rows map one to one
            add(Calendar.DAY_OF_YEAR, row)
        }
        val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMMd")
        return SimpleDateFormat(pattern, Locale.getDefault()).format(calendar.time)
    }
}

/** 1.1 — the year’s highs and lows as two lines, the recent period dotted over them. */
class ClimateLineView(context: Context) : ClimateYearView(context) {

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), tall(210f).roundToInt())
    }

    override fun onDraw(canvas: Canvas) {
        val d = data ?: return
        val left = dp(34f)
        val right = width - dp(8f)
        val top = dp(18f)
        val bottom = height - dp(28f)
        val all = d.normal.days.flatMap { listOf(it.maxC, it.minC) } +
            d.recent?.days.orEmpty().flatMap { listOf(it.maxC, it.minC) }
        val (lo, hi) = d.scale(all)
        val x = { row: Float -> left + (right - left) * row / ROWS }
        val y = { c: Double -> (bottom - (d.t(c) - lo) / (hi - lo) * (bottom - top)).toFloat() }
        val yUnit = { v: Double -> (bottom - (v - lo) / (hi - lo) * (bottom - top)).toFloat() }

        canvas.months(d, left, right, top, bottom, names = true)
        var v = lo
        while (v <= hi + 0.01) {
            stroke.color = faint
            stroke.strokeWidth = dp(0.75f)
            canvas.drawLine(left, yUnit(v), right, yUnit(v), stroke)
            canvas.drawText(
                "${v.roundToInt()}°",
                left - dp(4f),
                yUnit(v) + sp(4f),
                label(10f, accent, align = Paint.Align.RIGHT)
            )
            v += 5
        }
        d.recent?.let { recent ->
            canvas.series(recent.days.map { it.maxC }, x, y, accent, dp(1.5f), dot)
            canvas.series(recent.days.map { it.minC }, x, y, RAIN_COLOR, dp(1.5f), dot)
        }
        canvas.series(d.normal.days.map { it.maxC }, x, y, accent, dp(2.5f))
        canvas.series(d.normal.days.map { it.minC }, x, y, RAIN_COLOR, dp(2.5f))

        // The key, under the chart
        val keyY = height - dp(8f)
        var kx = left
        fun key(color: Int, effect: DashPathEffect?, name: String) {
            stroke.color = color
            stroke.strokeWidth = dp(2.5f)
            stroke.pathEffect = effect
            canvas.drawLine(kx, keyY - sp(4f), kx + dp(18f), keyY - sp(4f), stroke)
            stroke.pathEffect = null
            val p = label(11f, accent)
            canvas.drawText(name, kx + dp(22f), keyY, p)
            kx += dp(30f) + p.measureText(name)
        }
        key(accent, null, context.getString(R.string.tenki_climate_high))
        key(RAIN_COLOR, null, context.getString(R.string.tenki_climate_low))
        d.recent?.let {
            key(accent, dot, context.getString(R.string.tenki_climate_last_years, it.lastYear - it.firstYear + 1))
        }
    }
}

/** 1.2 — the range from low to high as one band with its middle, and the rain per day under it. */
class ClimateBandView(context: Context) : ClimateYearView(context) {

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), tall(236f).roundToInt())
    }

    override fun onDraw(canvas: Canvas) {
        val d = data ?: return
        val days = d.normal.days
        val left = dp(34f)
        val right = width - dp(8f)
        val top = dp(18f)
        val bottom = dp(160f)
        val rainTop = bottom + dp(10f)
        val rainBottom = height - dp(4f)
        val (lo, hi) = d.scale(days.flatMap { listOf(it.maxC, it.minC) })
        val x = { row: Float -> left + (right - left) * row / ROWS }
        val y = { c: Double -> (bottom - (d.t(c) - lo) / (hi - lo) * (bottom - top)).toFloat() }
        val yUnit = { v: Double -> (bottom - (v - lo) / (hi - lo) * (bottom - top)).toFloat() }

        canvas.months(d, left, right, top, bottom, names = true)
        canvas.months(d, left, right, rainTop, rainBottom, names = false)
        var v = lo
        while (v <= hi + 0.01) {
            canvas.drawText(
                "${v.roundToInt()}°",
                left - dp(4f),
                yUnit(v) + sp(4f),
                label(10f, accent, align = Paint.Align.RIGHT)
            )
            v += 5
        }

        // The band: along the highs, back along the lows
        val path = Path()
        days.forEachIndexed { row, day ->
            if (!day.maxC.isNaN()) {
                if (path.isEmpty) path.moveTo(x(row + 0.5f), y(day.maxC)) else path.lineTo(x(row + 0.5f), y(day.maxC))
            }
        }
        days.indices.reversed().forEach { row ->
            if (!days[row].minC.isNaN()) path.lineTo(x(row + 0.5f), y(days[row].minC))
        }
        path.close()
        fill.color = ColorUtils.setAlphaComponent(accent, 0x90)
        canvas.drawPath(path, fill)
        canvas.series(days.map { (it.maxC + it.minC) / 2 }, x, y, accent, dp(2f))

        // Rain per day, on a scale of its own
        val maxRain = days.maxOf { if (it.precipitationMm.isNaN()) 0.0 else it.precipitationMm }.coerceAtLeast(0.1)
        fill.color = RAIN_COLOR
        val column = (right - left) / ROWS
        days.forEachIndexed { row, day ->
            if (!day.precipitationMm.isNaN() && day.precipitationMm > 0) {
                val h = (day.precipitationMm / maxRain * (rainBottom - rainTop - sp(12f))).toFloat()
                canvas.drawRect(x(row.toFloat()), rainBottom - h, x(row.toFloat()) + column + 0.5f, rainBottom, fill)
            }
        }
        canvas.drawText(
            context.getString(R.string.tenki_climate_rain_scale, context.getString(R.string.tenki_climate_rain_per_day), d.pText(maxRain)),
            left + dp(4f),
            rainTop + sp(11f),
            label(10f, Color.WHITE)
        )
    }
}

/** 1.3 — twelve boxes of numbers: high, low, rain per month, rainy days, sunshine per day. */
class ClimateTableView(context: Context) : ClimateYearView(context) {

    private val rowHeight get() = tall(22f)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (dp(8f) + rowHeight * 6 + dp(24f)).roundToInt())
    }

    override fun onDraw(canvas: Canvas) {
        val d = data ?: return
        val days = d.normal.days
        val left = dp(6f)
        val boxWidth = (width - 2 * left) / 12f
        val todayMonth = MONTH_START.indexOfLast { it <= d.todayRow }
        val boxBottom = dp(4f) + rowHeight * 6 + dp(4f)

        for (m in 0 until 12) {
            val bx = left + m * boxWidth
            stroke.color = if (m == todayMonth) accent else dim
            stroke.strokeWidth = if (m == todayMonth) dp(2.5f) else dp(1f)
            canvas.drawRoundRect(RectF(bx + dp(1.5f), dp(2f), bx + boxWidth - dp(1.5f), boxBottom), dp(4f), dp(4f), stroke)

            val sunshine = days.mean(m) { it.sunshineS } / 3600
            val values = listOf(
                months[m] to accent,
                d.tText(days.mean(m) { it.maxC }) to accent,
                d.tText(days.mean(m) { it.minC }) to RAIN_COLOR,
                d.pText(days.sum(m) { it.precipitationMm }) to RAIN_COLOR,
                days.sum(m) { it.wetChance }.roundToInt().toString() to RAIN_COLOR,
                (if (sunshine.isNaN()) "–" else String.format(Locale.getDefault(), "%.1f", sunshine)) to accent
            )
            values.forEachIndexed { r, (s, color) ->
                canvas.fitText(
                    s,
                    bx + boxWidth / 2,
                    dp(4f) + rowHeight * (r + 0.72f),
                    boxWidth - dp(5f),
                    label(12f, color, bold = r == 0, align = Paint.Align.CENTER)
                )
            }
        }
        canvas.fitText(
            context.getString(R.string.tenki_climate_table_rows),
            left,
            height - dp(8f),
            width - 2 * left,
            label(11f, Color.WHITE)
        )
    }
}

/**
 * 1.4 — the year as a ring, December running on into January. The temperature band round the
 * outside, the rain as petals in the middle, today as a dashed line — and a yellow hand that starts
 * on today and follows the finger round the ring, its day’s values boxed underneath.
 */
class ClimateRingView(context: Context) : ClimateYearView(context) {

    /** The day the hand points at; null until the hand is moved, which means today. */
    var selectedRow: Int? = null

    /** Shown alone on the screen: the ring takes all the room it is given. */
    var fullscreen = false

    private val lineHeight get() = sp(if (fullscreen) 21f else 17f)
    private val boxHeight get() = dp(12f) + lineHeight * 6
    private val boxWidth get() = dp(if (fullscreen) 240f else 196f)

    private var cx = 0f
    private var cy = 0f
    private var radius = 0f

    /** The vertical radius over the horizontal one: 1 for a circle, more once pinched past the width. */
    private var stretch = 1f

    private fun baseDiameter(w: Int) = min(w - dp(48f), dp(MAX_DIAMETER_DP))
    private fun verticalDiameter(w: Int) = baseDiameter(w) * scale
    private fun horizontalDiameter(w: Int) = min(verticalDiameter(w), w - dp(48f))

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        if (fullscreen && MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            setMeasuredDimension(w, MeasureSpec.getSize(heightMeasureSpec))
            return
        }
        // As wide as the card allows: the key sits over the ring, not under it. A pinch past the
        // width goes on in height only, so the ring becomes an upright oval
        setMeasuredDimension(w, (verticalDiameter(w) + dp(48f)).roundToInt())
    }

    private fun angleOf(row: Float) = (-PI / 2 + 2 * PI * row / ROWS).toFloat()

    override fun onDraw(canvas: Canvas) {
        val d = data ?: return
        val days = d.normal.days
        val row = selectedRow ?: d.todayRow
        radius = (if (fullscreen) min(width, height) - dp(56f) else horizontalDiameter(width)) / 2
        stretch = if (fullscreen || radius <= 0f) 1f else verticalDiameter(width) / 2 / radius
        cx = width / 2f
        cy = if (fullscreen) height / 2f else dp(24f) + radius * stretch
        val inner = radius * 0.5f
        val outer = radius * 0.95f
        val (lo, hi) = d.scale(days.flatMap { listOf(it.maxC, it.minC) })
        val r = { c: Double -> (inner + (d.t(c) - lo) / (hi - lo) * (outer - inner)).toFloat() }
        val rUnit = { v: Double -> (inner + (v - lo) / (hi - lo) * (outer - inner)).toFloat() }
        fun px(a: Float, rr: Float) = cx + rr * cos(a)
        fun py(a: Float, rr: Float) = cy + rr * stretch * sin(a)

        // Temperature circles and the month spokes
        var v = lo
        stroke.strokeWidth = dp(0.75f)
        while (v <= hi + 0.01) {
            stroke.color = faint
            canvas.drawOval(cx - rUnit(v), cy - rUnit(v) * stretch, cx + rUnit(v), cy + rUnit(v) * stretch, stroke)
            canvas.drawText(
                "${v.roundToInt()}°",
                cx + dp(3f),
                cy - rUnit(v) * stretch - dp(2f),
                label(9f, dim)
            )
            v += 5
        }
        for (m in 0 until 12) {
            val a = angleOf(MONTH_START[m].toFloat())
            stroke.color = dim
            stroke.strokeWidth = dp(1f)
            canvas.drawLine(cx, cy, px(a, radius), py(a, radius), stroke)
            val mid = angleOf(MONTH_START[m] + MONTH_LENGTH[m] / 2f)
            canvas.drawText(
                months[m],
                px(mid, radius + dp(14f)),
                py(mid, radius + dp(14f)) + sp(4f),
                label(11f, accent, align = Paint.Align.CENTER)
            )
        }

        // Rain petals, from the centre out to at most four tenths of the ring
        val maxRain = days.maxOf { if (it.precipitationMm.isNaN()) 0.0 else it.precipitationMm }.coerceAtLeast(0.1)
        stroke.color = ColorUtils.setAlphaComponent(RAIN_COLOR, 0xC0)
        stroke.strokeWidth = (2 * PI * radius * 0.4 / ROWS).toFloat().coerceAtLeast(dp(1f))
        days.forEachIndexed { i, day ->
            if (!day.precipitationMm.isNaN() && day.precipitationMm > 0) {
                val a = angleOf(i + 0.5f)
                val len = (day.precipitationMm / maxRain * radius * 0.42).toFloat()
                canvas.drawLine(cx, cy, px(a, len), py(a, len), stroke)
            }
        }

        // The temperature band
        val path = Path()
        days.forEachIndexed { i, day ->
            if (day.maxC.isNaN()) return@forEachIndexed
            val a = angleOf(i + 0.5f)
            if (path.isEmpty) path.moveTo(px(a, r(day.maxC)), py(a, r(day.maxC))) else path.lineTo(px(a, r(day.maxC)), py(a, r(day.maxC)))
        }
        path.close()
        val low = Path()
        days.forEachIndexed { i, day ->
            if (day.minC.isNaN()) return@forEachIndexed
            val a = angleOf(i + 0.5f)
            if (low.isEmpty) low.moveTo(px(a, r(day.minC)), py(a, r(day.minC))) else low.lineTo(px(a, r(day.minC)), py(a, r(day.minC)))
        }
        low.close()
        val ring = Path(path).apply {
            fillType = Path.FillType.EVEN_ODD
            addPath(low)
        }
        fill.color = ColorUtils.setAlphaComponent(accent, 0x90)
        canvas.drawPath(ring, fill)
        stroke.strokeWidth = dp(2f)
        stroke.color = accent
        canvas.drawPath(path, stroke)
        stroke.color = RAIN_COLOR
        canvas.drawPath(low, stroke)

        // Today, dashed; the hand, solid yellow with a knob, wherever the finger left it
        val today = angleOf(d.todayRow + 0.5f)
        stroke.color = Color.WHITE
        stroke.strokeWidth = dp(1.5f)
        stroke.pathEffect = dash
        canvas.drawLine(cx, cy, px(today, radius), py(today, radius), stroke)
        stroke.pathEffect = null
        val hand = angleOf(row + 0.5f)
        stroke.color = accent
        stroke.strokeWidth = dp(3f)
        canvas.drawLine(cx, cy, px(hand, radius + dp(2f)), py(hand, radius + dp(2f)), stroke)
        fill.color = accent
        canvas.drawCircle(px(hand, radius + dp(2f)), py(hand, radius + dp(2f)), dp(6f), fill)

        // The boxed key: the hand’s day and its values, in the corner across from the hand, so it
        // never hides the part of the year being read — it moves over as the hand goes round
        val day = days[row]
        val handRight = cos(hand) > 0f
        val handDown = sin(hand) > 0f
        val left = if (handRight) dp(4f) else width - dp(4f) - boxWidth
        val top = if (handDown) dp(4f) else height - dp(4f) - boxHeight
        val box = RectF(left, top, left + boxWidth, top + boxHeight)
        fill.color = ColorUtils.setAlphaComponent(Color.BLACK, 0xE0)
        canvas.drawRoundRect(box, dp(8f), dp(8f), fill)
        stroke.color = accent
        stroke.strokeWidth = dp(1.25f)
        canvas.drawRoundRect(box, dp(8f), dp(8f), stroke)
        val text = if (fullscreen) 14f else 12f
        var ly = box.top + dp(4f) + lineHeight * 0.85f
        canvas.drawText(dateOf(row), box.left + dp(10f), ly, label(text + 1f, accent, bold = true))
        val rows = listOf(
            context.getString(R.string.tenki_climate_high) to
                (if (day.maxC.isNaN()) "–" else d.tText(day.maxC)),
            context.getString(R.string.tenki_climate_low) to
                (if (day.minC.isNaN()) "–" else d.tText(day.minC)),
            context.getString(R.string.tenki_climate_rain_per_day) to
                (if (day.precipitationMm.isNaN()) "–" else d.pText(day.precipitationMm)),
            context.getString(R.string.tenki_climate_rainy_chance) to
                (if (day.wetChance.isNaN()) "–" else "${(day.wetChance * 100).roundToInt()} %"),
            context.getString(R.string.tenki_climate_sunshine) to
                (if (day.sunshineS.isNaN()) "–" else day.sunshineS.seconds.formatTime(context))
        )
        rows.forEach { (name, value) ->
            ly += lineHeight
            canvas.drawText(name, box.left + dp(10f), ly, label(text, accent))
            canvas.drawText(value, box.right - dp(10f), ly, label(text, accent, bold = true, align = Paint.Align.RIGHT))
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (data == null || radius <= 0f) return false
        val dx = event.x - cx
        val dy = (event.y - cy) / stretch
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // Only a touch on the ring takes the hand; the rest of the card still scrolls the page
                if (hypot(dx, dy) > radius + dp(24f)) return false
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> Unit
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
            else -> return true
        }
        val degrees = (Math.toDegrees(atan2(dy, dx).toDouble()) + 90 + 360) % 360
        val row = (degrees / 360 * ROWS).toInt().coerceIn(0, ROWS - 1)
        if (row != selectedRow) {
            selectedRow = row
            invalidate()
        }
        return true
    }
}

/**
 * 1.5 — the calendar as a heat map: a row per month, a column per day, coloured by the mean
 * temperature; a blue dot sized by the day’s rain. A full key underneath for both.
 */
class ClimateHeatmapView(context: Context) : ClimateYearView(context) {

    private val cellHeight get() = tall(20f)
    private val keyHeight get() = dp(66f)

    private val stops get() = intArrayOf(0xFF0A2A3A.toInt(), 0xFF2A6F6F.toInt(), dim, accent)

    private fun colorAt(t: Float): Int {
        val s = stops
        val f = (t.coerceIn(0f, 1f) * (s.size - 1))
        val i = f.toInt().coerceAtMost(s.size - 2)
        return ColorUtils.blendARGB(s[i], s[i + 1], f - i)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            MeasureSpec.getSize(widthMeasureSpec),
            (cellHeight * 12 + dp(20f) + keyHeight).roundToInt()
        )
    }

    override fun onDraw(canvas: Canvas) {
        val d = data ?: return
        val days = d.normal.days
        val left = dp(36f)
        val right = width - dp(8f)
        val cellWidth = (right - left) / 31f
        val mean = days.map { (it.maxC + it.minC) / 2 }
        val valid = mean.filter { !it.isNaN() }
        val lo = valid.minOrNull() ?: 0.0
        val hi = (valid.maxOrNull() ?: 1.0).let { if (it > lo) it else lo + 1 }
        val maxRain = days.maxOf { if (it.precipitationMm.isNaN()) 0.0 else it.precipitationMm }.coerceAtLeast(0.1)
        val maxDot = min(cellWidth, cellHeight) * 0.46f
        fun dotRadius(mm: Double) = (sqrt(mm / maxRain) * maxDot).toFloat()

        for (m in 0 until 12) {
            val top = m * cellHeight
            canvas.fitText(months[m], left - dp(4f), top + cellHeight * 0.7f, left - dp(6f), label(10f, accent, align = Paint.Align.RIGHT))
            for (day in 0 until MONTH_LENGTH[m]) {
                val row = MONTH_START[m] + day
                val x = left + day * cellWidth
                if (!mean[row].isNaN()) {
                    fill.color = colorAt(((mean[row] - lo) / (hi - lo)).toFloat())
                    canvas.drawRect(x, top, x + cellWidth, top + cellHeight, fill)
                }
                val rain = days[row].precipitationMm
                if (!rain.isNaN() && rain > 0.05) {
                    val rr = dotRadius(rain)
                    fill.color = RAIN_COLOR
                    canvas.drawCircle(x + cellWidth / 2, top + cellHeight / 2, rr, fill)
                    stroke.color = Color.BLACK
                    stroke.strokeWidth = dp(0.75f)
                    canvas.drawCircle(x + cellWidth / 2, top + cellHeight / 2, rr, stroke)
                }
                if (row == d.todayRow) {
                    stroke.color = Color.WHITE
                    stroke.strokeWidth = dp(2f)
                    canvas.drawRect(x + dp(1f), top + dp(1f), x + cellWidth - dp(1f), top + cellHeight - dp(1f), stroke)
                }
            }
        }
        // The weeks of the month, and the day numbers under them
        stroke.color = Color.BLACK
        stroke.strokeWidth = dp(2f)
        for (w in intArrayOf(7, 14, 21, 28)) {
            canvas.drawLine(left + w * cellWidth, 0f, left + w * cellWidth, cellHeight * 12, stroke)
        }
        for (n in intArrayOf(1, 8, 15, 22, 29)) {
            canvas.drawText(
                n.toString(),
                left + (n - 0.5f) * cellWidth,
                cellHeight * 12 + sp(13f),
                label(10f, accent, align = Paint.Align.CENTER)
            )
        }

        // The key: the colour scale with its temperatures, then the dot sizes with their rain
        val keyTop = cellHeight * 12 + dp(22f)
        canvas.drawText(context.getString(R.string.tenki_climate_mean_temperature), left, keyTop + sp(10f), label(10f, Color.WHITE))
        val barTop = keyTop + sp(14f)
        val barRight = left + (right - left) * 0.55f
        fill.shader = LinearGradient(left, 0f, barRight, 0f, stops, null, Shader.TileMode.CLAMP)
        canvas.drawRect(left, barTop, barRight, barTop + dp(10f), fill)
        fill.shader = null
        listOf(0f, 0.5f, 1f).forEach { f ->
            val c = lo + (hi - lo) * f
            canvas.drawText(
                d.tText(c),
                left + (barRight - left) * f,
                barTop + dp(10f) + sp(13f),
                label(10f, accent, align = if (f == 0f) Paint.Align.LEFT else if (f == 1f) Paint.Align.RIGHT else Paint.Align.CENTER)
            )
        }

        val dotsLeft = barRight + dp(18f)
        canvas.drawText(context.getString(R.string.tenki_climate_rain_per_day), dotsLeft, keyTop + sp(10f), label(10f, Color.WHITE))
        val samples = listOf(maxRain * 0.1, maxRain * 0.4, maxRain)
        val slot = (right - dotsLeft) / samples.size
        samples.forEachIndexed { i, mm ->
            val dx = dotsLeft + slot * (i + 0.5f)
            val dyc = barTop + dp(5f)
            fill.color = RAIN_COLOR
            canvas.drawCircle(dx, dyc, dotRadius(mm), fill)
            canvas.fitText(d.pText(mm), dx, barTop + dp(10f) + sp(13f), slot - dp(2f), label(10f, accent, align = Paint.Align.CENTER))
        }
    }
}
