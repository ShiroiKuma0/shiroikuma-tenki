/*
 * This file is part of 白い熊 天気, a fork of Breezy Weather.
 *
 * It is free software: you can redistribute it and/or modify it under the terms of the GNU Lesser
 * General Public License as published by the Free Software Foundation, version 3 of the License.
 */

package org.breezyweather.ui.common.widgets.trend

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.RecyclerView
import breezyweather.domain.location.model.Location
import org.breezyweather.tenki.TenkiUiState
import java.util.Calendar

/**
 * shiroikuma fork: where the weeks, the weekends, the months and the years of a daily chart turn.
 *
 * A line in front of the column that starts each: a thin faint one in front of Saturday, a dim one
 * in front of Monday (the week runs Monday to Sunday, as ISO counts it), the accent in front of the
 * 1st of a month, and a thick accent one in front of 1 January. Drawn over the columns, so it reads
 * whatever the column banding underneath. A month line carries the month's name, and a year line
 * the year, set along the line on a dark plate.
 */
class DayDividerDecoration(private val location: Location) : RecyclerView.ItemDecoration() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val calendar = Calendar.getInstance(location.timeZone)
    private val months = java.text.DateFormatSymbols.getInstance().shortMonths
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val platePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(0xC0, 0, 0, 0)
    }

    override fun onDrawOver(c: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        val days = location.weather?.dailyForecast ?: return
        val density = parent.resources.displayMetrics.density
        val accent = TenkiUiState.getInstance(parent.context).accentColor
        val dim = ColorUtils.blendARGB(Color.BLACK, accent, 0.55f)
        val faint = ColorUtils.setAlphaComponent(accent, 0x55)
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            val position = parent.getChildAdapterPosition(child)
            if (position <= 0) continue // nothing in front of the first column to split it from
            val day = days.getOrNull(position) ?: continue
            calendar.time = day.date
            val (color, width) = when {
                calendar[Calendar.DAY_OF_YEAR] == 1 -> accent to 3.5f
                calendar[Calendar.DAY_OF_MONTH] == 1 -> accent to 2f
                calendar[Calendar.DAY_OF_WEEK] == Calendar.MONDAY -> dim to 1.5f
                calendar[Calendar.DAY_OF_WEEK] == Calendar.SATURDAY -> faint to 0.75f
                else -> continue
            }
            paint.color = color
            paint.strokeWidth = width * density
            val x = child.left + child.translationX
            c.drawLine(x, 0f, x, parent.height.toFloat(), paint)
            val label = when {
                calendar[Calendar.DAY_OF_YEAR] == 1 -> calendar[Calendar.YEAR].toString()
                calendar[Calendar.DAY_OF_MONTH] == 1 -> months[calendar[Calendar.MONTH]]
                else -> null
            } ?: continue
            textPaint.color = accent
            textPaint.textSize = 11f * parent.resources.displayMetrics.scaledDensity
            val half = textPaint.measureText(label) / 2f + 3f * density
            val metrics = textPaint.fontMetrics
            val textHeight = metrics.descent - metrics.ascent
            // Along the line, just after it, reading upwards, a third of the way down the chart
            val cy = parent.height * 0.36f
            val cx = x + textHeight / 2f + 3f * density
            val baseline = cy - (metrics.ascent + metrics.descent) / 2f
            c.save()
            c.rotate(-90f, cx, cy)
            c.drawRoundRect(
                cx - half,
                baseline + metrics.ascent - 1f * density,
                cx + half,
                baseline + metrics.descent + 1f * density,
                3f * density,
                3f * density,
                platePaint
            )
            c.drawText(label, cx, baseline, textPaint)
            c.restore()
        }
    }
}
