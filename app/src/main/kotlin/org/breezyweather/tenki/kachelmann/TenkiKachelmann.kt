/*
 * This file is part of 白い熊 天気, a fork of Breezy Weather.
 *
 * It is free software: you can redistribute it and/or modify it under the terms of the GNU Lesser
 * General Public License as published by the Free Software Foundation, version 3 of the License.
 */

package org.breezyweather.tenki.kachelmann

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import breezyweather.domain.location.model.Location
import org.breezyweather.BreezyWeather
import org.breezyweather.R
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * shiroikuma fork: Kachelmannwetter's forecast page for a place, read the way a person reads it —
 * one page, at the reader's own refresh, in a real browser engine.
 *
 * The site sits behind a browser check that needs JavaScript, so a plain download gets the check
 * and not the page. A browser view runs the check by itself, exactly as Chrome does; nothing here
 * computes or answers it. When even that is refused, the reader opens the page by hand in
 * [TenkiKachelmannActivity] and passes the check there; the cookie it leaves is shared with the
 * hidden view, so the next refreshes go through.
 *
 * The forecast itself is read from the page's own chart data once its scripts have run — the same
 * numbers its charts draw — by [EXTRACT_JS], and turned into weather by [KachelmannParser].
 */
object TenkiKachelmann {

    const val BASE = "https://kachelmannwetter.com/de/wetter"
    private const val GEOCODING = "https://geocoding-api.open-meteo.com/v1/search"
    private const val TIMEOUT_MS = 45_000L
    private const val POLL_MS = 1_500L
    private const val NEAR_KM = 25.0

    /** Why no forecast came, each told apart from the page that did come. */
    class Failure(val kind: Kind, message: String) : Exception(message) {
        enum class Kind { NO_PAGE, CHECK, EDGE_ERROR, NOT_FOUND, NO_FORECAST }
    }

    private fun prefs(context: Context) = context.getSharedPreferences("tenki_kachelmann", Context.MODE_PRIVATE)

    /** The page the reader chose by hand, or found before, for [location]. */
    fun knownUrl(context: Context, location: Location): String? = prefs(context).getString(location.formattedId, null)

    fun setPageUrl(context: Context, formattedId: String, url: String) =
        prefs(context).edit().putString(formattedId, url).apply()

    /** A forecast page, as opposed to the start page or a search. */
    fun isPlacePage(url: String?) = url != null && Regex("/wetter/\\d+-").containsMatchIn(url)

    /** Kachelmannwetter names its pages after GeoNames: 3075663-hodkoviky, accents dropped. */
    private fun slug(name: String) = Normalizer.normalize(name.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(Regex("[^a-z0-9 -]"), "")
        .trim()
        .replace(Regex("[ ]+"), "-")

    private fun km(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = (lat2 - lat1) * 111.2
        val dLon = (lon2 - lon1) * 111.2 * cos(Math.toRadians((lat1 + lat2) / 2))
        return sqrt(dLat * dLat + dLon * dLon)
    }

    /**
     * Finds [location]'s page, on a worker thread: the one known, or else the GeoNames place of the
     * location's name nearest to it, looked up in Open-Meteo's place search (which is GeoNames).
     * Nothing within 25 km means no page rather than a guess.
     */
    fun findPageUrl(context: Context, location: Location): String? {
        knownUrl(context, location)?.let { return it }
        val names = listOfNotNull(location.city, location.district, location.admin3, location.admin2)
            .filter { it.isNotBlank() }
            .distinct()
        for (name in names) {
            val found = try {
                val url = "$GEOCODING?count=20&language=de&format=json&name=" + URLEncoder.encode(name, "UTF-8")
                val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 20_000
                    setRequestProperty("User-Agent", BreezyWeather.instance.userAgent)
                }
                val body = try {
                    connection.inputStream.bufferedReader().use { it.readText() }
                } finally {
                    connection.disconnect()
                }
                val results = JSONObject(body).optJSONArray("results") ?: JSONArray()
                (0 until results.length()).map { results.getJSONObject(it) }
                    .map { it to km(location.latitude, location.longitude, it.getDouble("latitude"), it.getDouble("longitude")) }
                    .filter { it.second <= NEAR_KM }
                    .minByOrNull { it.second }
                    ?.first
            } catch (_: Exception) {
                null
            } ?: continue
            val url = "$BASE/${found.getLong("id")}-${slug(found.getString("name"))}"
            setPageUrl(context, location.formattedId, url)
            return url
        }
        return null
    }

    fun dir(context: Context) = File(context.getExternalFilesDir(null), "kachelmann").apply { mkdirs() }

    /** Writes the page's HTML for [formattedId], over the last one of its [kind]: read over adb. */
    fun save(context: Context, formattedId: String, html: String, kind: String): File {
        val safe = formattedId.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(dir(context), "${safe}_$kind.html").apply { writeText(html) }
    }

    /** The engine's own user agent, less the two marks of an app's embedded view. */
    fun userAgent(view: WebView): String =
        view.settings.userAgentString.replace("; wv", "").replace(Regex("Version/\\d+\\.\\d+ "), "")

    @SuppressLint("SetJavaScriptEnabled")
    fun configure(view: WebView) {
        view.settings.javaScriptEnabled = true
        view.settings.domStorageEnabled = true
        view.settings.userAgentString = userAgent(view)
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, true)
    }

    /** How many hour tiles the page shows: nought on anything but a forecast page. */
    const val COUNT_JS = "document.querySelectorAll('div.nexthours-hour').length"

    const val HTML_JS = "document.documentElement.outerHTML"

    /** "ok" with the forecast on the page, "end" on a page that will not become one, else "wait". */
    private const val STATE_JS = "(function(){if(document.querySelectorAll('div.nexthours-hour').length>0)" +
        "return 'ok';if(document.readyState!=='complete')return 'wait';var h=document.documentElement.outerHTML;" +
        "if(h.indexOf('Not Found (#404)')>=0||h.indexOf('errors.edgesuite.net')>=0)return 'end';return 'wait';})()"

    /**
     * Everything the forecast needs, from the page's own chart data and its tiles and panels, as
     * one JSON string. Each part is read on its own, so a part the page lacks leaves only a gap.
     */
    const val EXTRACT_JS = """(function(){
var o={};
function ser(a){return (a||[]).map(function(s){return {name:s.name,data:s.data};});}
function txt(e){return e?e.textContent.replace(/\s+/g,' ').trim():null;}
try{o.hourly=ser(hclanding_data_temp);}catch(e){}
try{o.symbols=hccompact_data_symbols;}catch(e){}
try{o.direction=hccompact_data_direction;}catch(e){}
try{o.units={temp:hccompact_units['temp'],wind:hccompact_units['wind'],rain:hccompact_units['rain'],snow:hccompact_units['snow']};}catch(e){}
try{o.d14={dates:hc_data_14days_xaxis,maxmin:ser(hc_data_14days_maxmin),rain:hc_data_14days_rain,prob:hc_data_14days_prob,gusts:hc_data_14days_gusts,sun:hc_data_14days_sun,sunRel:hc_data_14days_sun_rel,rtype:hc_data_14days_rtype};}catch(e){}
o.tiles=[].map.call(document.querySelectorAll('div.nexthours-hour'),function(t){
 var r=t.querySelector('.fc-rain');var c=r?(r.getAttribute('data-content')||''):'';
 var m=c.match(/0,1mm = (\d+)%/);var s=t.querySelector('.fc-symbol img');
 return {hour:txt(t.querySelector('.fc-hours')),prob:m?+m[1]:null,sym:s?s.getAttribute('src'):null};});
o.days=[].map.call(document.querySelectorAll('div.nextdays'),function(d){
 function sym(c){var i=d.querySelector('.'+c+' img');return i?i.getAttribute('src'):null;}
 var w={};[].forEach.call(d.querySelectorAll('.fc-rain'),function(f){
  var t=f.getAttribute('title')||'';var sp=f.querySelector('span');
  if(t.indexOf('Wind aus')===0){w.wind=txt(f);w.dir=sp?sp.className:'';}
  else if(t.indexOf('Böen')>=0){w.gusts=txt(f);}
  else if(t.indexOf('Niederschlag')>=0){w.rain=txt(f);}});
 return {head:txt(d.querySelector('.panel-heading')),morning:sym('wsymbol-morning'),afternoon:sym('wsymbol-afternoon'),
  evening:sym('wsymbol-evening'),max:txt(d.querySelector('.day-temp-max .day-fc-temp')),
  min:txt(d.querySelector('.day-temp-min .day-fc-temp')),wind:w.wind,dir:w.dir,gusts:w.gusts,rain:w.rain};});
var l=document.querySelector('link[rel=canonical]');o.url=l?l.href:location.href;
return JSON.stringify(o);})()"""

    /** Decodes what evaluateJavascript hands back: a JSON string literal. */
    fun unquote(value: String?): String? =
        value?.takeIf { it != "null" }?.let { JSONArray("[$it]").getString(0) }

    /** What came instead of the forecast, told by the page itself. */
    private fun failureOf(context: Context, html: String?): Failure {
        val page = html.orEmpty()
        return when {
            "bm-verify" in page || "_abck" in page && "nexthours" !in page ->
                Failure(Failure.Kind.CHECK, context.getString(R.string.tenki_kachelmann_err_check))
            "errors.edgesuite.net" in page || "<title>Error</title>" in page ->
                Failure(Failure.Kind.EDGE_ERROR, context.getString(R.string.tenki_kachelmann_err_edge))
            "Not Found (#404)" in page ->
                Failure(Failure.Kind.NOT_FOUND, context.getString(R.string.tenki_kachelmann_err_404))
            else -> Failure(Failure.Kind.NO_FORECAST, context.getString(R.string.tenki_kachelmann_err_nothing))
        }
    }

    /**
     * Loads [url] in a hidden view and hands the extracted forecast JSON to [done] on the main
     * thread, once — or the reason it could not. The page is kept as well, for reading over adb.
     */
    fun fetch(context: Context, formattedId: String, url: String, done: (Result<String>) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        main.post {
            val view = WebView(context.applicationContext)
            configure(view)
            val started = System.currentTimeMillis()
            var finished = false
            fun end(result: Result<String>) {
                if (finished) return
                finished = true
                CookieManager.getInstance().flush()
                view.stopLoading()
                view.destroy()
                done(result)
            }
            // The check's page reloads itself into the real one: ask now and then whether the
            // forecast is there, rather than trusting any one page-finished event
            val poll = object : Runnable {
                override fun run() {
                    if (finished) return
                    view.evaluateJavascript(STATE_JS) { raw ->
                        val state = unquote(raw)
                        when {
                            state == "ok" -> view.evaluateJavascript(HTML_JS) { html ->
                                unquote(html)?.let { save(context, formattedId, it, "last") }
                                view.evaluateJavascript(EXTRACT_JS) { json ->
                                    val data = unquote(json)
                                    end(
                                        if (data != null) {
                                            Result.success(data)
                                        } else {
                                            Result.failure(failureOf(context, null))
                                        }
                                    )
                                }
                            }
                            state == "end" || System.currentTimeMillis() - started > TIMEOUT_MS -> view.evaluateJavascript(HTML_JS) { raw ->
                                // Kept as well: what came instead is what tells us why
                                val html = unquote(raw)
                                html?.let { save(context, formattedId, it, "failed") }
                                end(Result.failure(failureOf(context, html)))
                            }
                            else -> main.postDelayed(this, POLL_MS)
                        }
                    }
                }
            }
            view.webViewClient = object : WebViewClient() {}
            view.loadUrl(url)
            main.postDelayed(poll, POLL_MS)
        }
    }
}
