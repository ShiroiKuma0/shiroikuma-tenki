/*
 * This file is part of 白い熊 天気, a fork of Breezy Weather.
 *
 * It is free software: you can redistribute it and/or modify it under the terms of the GNU Lesser
 * General Public License as published by the Free Software Foundation, version 3 of the License.
 */

package org.breezyweather.tenki

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import androidx.core.graphics.ColorUtils

/**
 * shiroikuma fork: the house switch for the View world — an outlined pill, never filled, with a
 * solid dot inside: at the right in the accent when on, at the left in the dim accent when off.
 */
class TenkiSwitchView(context: Context) : View(context) {

    var isChecked = false
        set(value) {
            field = value
            invalidate()
        }

    var onChange: ((Boolean) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        isClickable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension((40 * density).toInt(), (24 * density).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val ui = TenkiUiState.getInstance(context)
        val color = ui.role(if (isChecked) TenkiRole.SWITCH_ON else TenkiRole.SWITCH_OFF)
        val stroke = 2 * density
        val rect = RectF(stroke / 2, stroke / 2, width - stroke / 2, height - stroke / 2)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke
        paint.color = color
        canvas.drawRoundRect(rect, rect.height() / 2, rect.height() / 2, paint)
        paint.style = Paint.Style.FILL
        val radius = rect.height() / 2 - 3.5f * density
        val cx = if (isChecked) rect.right - rect.height() / 2 else rect.left + rect.height() / 2
        canvas.drawCircle(cx, rect.centerY(), radius, paint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        isChecked = !isChecked
        onChange?.invoke(isChecked)
        return true
    }
}
