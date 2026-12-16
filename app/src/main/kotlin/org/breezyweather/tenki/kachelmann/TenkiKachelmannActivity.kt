/*
 * This file is part of 白い熊 天気, a fork of Breezy Weather.
 *
 * It is free software: you can redistribute it and/or modify it under the terms of the GNU Lesser
 * General Public License as published by the Free Software Foundation, version 3 of the License.
 */

package org.breezyweather.tenki.kachelmann

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.breezyweather.R
import org.breezyweather.tenki.TenkiUiState

/**
 * shiroikuma fork: Kachelmannwetter's page in a visible browser view — the manual way past the
 * site's browser check, and the way to choose which of its pages belongs to a place. The cookies
 * are the app's own, shared with the hidden view that reads the page at each refresh.
 */
class TenkiKachelmannActivity : Activity() {

    private lateinit var web: WebView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = TenkiUiState.getInstance(this)
        val accent = ui.accentColor
        val formattedId = intent.getStringExtra(EXTRA_ID) ?: return finish()
        val place = intent.getStringExtra(EXTRA_PLACE).orEmpty()
        val density = resources.displayMetrics.density
        fun dp(v: Float) = (v * density).toInt()

        web = WebView(this)
        TenkiKachelmann.configure(web)
        val status = TextView(this).apply {
            setTextColor(accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(14f), dp(6f), dp(14f), dp(2f))
        }
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                status.text = getString(
                    if (TenkiKachelmann.isPlacePage(url)) R.string.tenki_kachelmann_page_ready else R.string.tenki_kachelmann_pick_page,
                    place
                )
            }
        }

        fun pill(label: Int, main: Boolean, onClick: () -> Unit) = TextView(this).apply {
            setText(label)
            setTextColor(accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = if (main) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            gravity = Gravity.CENTER
            setPadding(dp(20f), dp(9f), dp(20f), dp(9f))
            background = GradientDrawable().apply {
                cornerRadius = dp(24f).toFloat()
                setColor(Color.TRANSPARENT)
                setStroke(dp(if (main) 3f else 1.25f).coerceAtLeast(1), accent)
            }
            setOnClickListener { onClick() }
        }

        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(dp(12f), dp(6f), dp(12f), dp(10f))
            addView(pill(R.string.tenki_refresh_close, main = false) { finish() })
            addView(
                pill(R.string.tenki_kachelmann_use_page, main = true) { usePage(formattedId) },
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(10f) }
            )
        }
        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(ui.background)
                fitsSystemWindows = true
                addView(status)
                addView(web, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
                addView(buttons)
            }
        )
        web.loadUrl(intent.getStringExtra(EXTRA_URL) ?: TenkiKachelmann.BASE)
    }

    /** Keeps the page now showing as this place's page, and its HTML beside the others. */
    private fun usePage(formattedId: String) {
        val url = web.url
        if (!TenkiKachelmann.isPlacePage(url)) {
            Toast.makeText(this, R.string.tenki_kachelmann_not_a_place, Toast.LENGTH_LONG).show()
            return
        }
        // Only a page with a forecast on it: a "Not Found" at a place's address is no page
        web.evaluateJavascript(TenkiKachelmann.COUNT_JS) { count ->
            if ((count?.toIntOrNull() ?: 0) == 0) {
                Toast.makeText(this, R.string.tenki_kachelmann_not_a_place, Toast.LENGTH_LONG).show()
                return@evaluateJavascript
            }
            TenkiKachelmann.setPageUrl(this, formattedId, url!!)
            web.evaluateJavascript(TenkiKachelmann.HTML_JS) { html ->
                TenkiKachelmann.unquote(html)?.let { TenkiKachelmann.save(this, formattedId, it, "manual") }
                android.webkit.CookieManager.getInstance().flush()
                Toast.makeText(this, R.string.tenki_kachelmann_saved, Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }

    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_ID = "formattedId"
        private const val EXTRA_PLACE = "place"
        private const val EXTRA_URL = "url"

        fun start(context: Context, formattedId: String, place: String, url: String?) {
            context.startActivity(
                Intent(context, TenkiKachelmannActivity::class.java)
                    .putExtra(EXTRA_ID, formattedId)
                    .putExtra(EXTRA_PLACE, place)
                    .putExtra(EXTRA_URL, url)
            )
        }
    }
}
