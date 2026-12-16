/*
 * This file is part of 白い熊 天気, a fork of Breezy Weather.
 *
 * It is free software: you can redistribute it and/or modify it under the terms of the GNU Lesser
 * General Public License as published by the Free Software Foundation, version 3 of the License.
 */

package org.breezyweather.tenki.climate

import android.content.Context
import breezyweather.domain.location.model.Location
import breezyweather.domain.weather.model.Daily
import breezyweather.domain.weather.model.HalfDay
import breezyweather.domain.weather.model.Precipitation
import breezyweather.domain.weather.model.PrecipitationProbability
import breezyweather.domain.weather.model.Temperature
import breezyweather.domain.weather.model.Weather
import breezyweather.domain.weather.model.Wind
import breezyweather.domain.weather.reference.Month
import breezyweather.domain.weather.reference.WeatherCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.breezyweather.BreezyWeather
import org.breezyweather.unit.precipitation.Precipitation.Companion.millimeters
import org.breezyweather.unit.ratio.Ratio.Companion.percent
import org.breezyweather.unit.speed.Speed.Companion.kilometersPerHour
import org.breezyweather.unit.temperature.Temperature.Companion.celsius
import org.breezyweather.unit.temperature.Temperature.Companion.deciCelsius
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.time.Duration.Companion.seconds

/**
 * shiroikuma fork: the long-term averages — what a day of the year is like on average, as opposed
 * to what the forecast says this one will be.
 *
 * The daily averages come from Open-Meteo’s historical archive (ERA5 reanalysis, free, no key):
 * every day since 1991 is fetched ONCE per location, boiled down to one row per day of the year,
 * and only that small table is kept. Climate does not change between refreshes, so the table is
 * fetched again only after a year or when the location moves.
 *
 * Two periods come out of the one download: the WMO standard normal 1991–2020, and the last ten
 * complete years — the pair shows at a glance how far the recent climate has drifted from the
 * normal. The location’s own normals source (monthly, temperatures only) is a third, drawn from
 * data the refresh already holds.
 */
object TenkiClimate {

    /** One day of the year, averaged. All values metric; NaN when no year had a value. */
    class Day(
        val maxC: Double,
        val minC: Double,
        val precipitationMm: Double,
        val rainMm: Double,
        val snowMm: Double, // water equivalent
        val wetChance: Double, // 0..1, share of days with at least 1 mm
        val sunshineS: Double,
        val windKmh: Double,
        val windDegree: Double,
        val cloudCover: Double, // 0..100
    )

    /** One period’s 366 rows, indexed by [dayIndex] (a leap-year calendar, 29 February at 59). */
    class Table(val id: String, val firstYear: Int, val lastYear: Int, val days: List<Day>)

    private class Cache(val latitude: Double, val longitude: Double, val fetchedAt: Long, val tables: List<Table>)

    sealed interface State {
        data object Loading : State
        data class Failed(val message: String?) : State
        data class Ready(val tables: List<Table>) : State
    }

    /**
     * A period is named by its id: "1991-2020" for fixed years, "latest:30" for the newest thirty
     * complete years, which moves on by itself each January. The reader keeps a list of them.
     */
    const val ID_NORMAL = "1991-2020"
    const val ID_RECENT = "latest:10"

    /** The newest thirty complete years — the normal the WMO will name next, already in reach. */
    const val ID_LATEST = "latest:30"

    /** The archive's first year. */
    const val EARLIEST_YEAR = 1940

    private val DEFAULT_PERIODS = listOf(ID_NORMAL, ID_LATEST, ID_RECENT)

    /** The last complete year. */
    fun lastCompleteYear() = Calendar.getInstance().get(Calendar.YEAR) - 1

    /** The years a period id stands for, or null for an id that makes no sense. */
    fun yearsOf(id: String): IntRange? {
        val last = lastCompleteYear()
        return when {
            id.startsWith("latest:") -> id.removePrefix("latest:").toIntOrNull()
                ?.takeIf { it >= 1 }
                ?.let { maxOf(EARLIEST_YEAR, last - it + 1)..last }
            else -> id.split("-").mapNotNull { it.toIntOrNull() }.takeIf { it.size == 2 }
                ?.let { (a, b) -> maxOf(EARLIEST_YEAR, minOf(a, b))..minOf(last, maxOf(a, b)) }
        }?.takeIf { !it.isEmpty() }
    }

    fun fixedId(first: Int, last: Int) = "$first-$last"
    fun latestId(years: Int) = "latest:$years"

    /** The periods the reader keeps, in their order. */
    fun periods(context: Context): List<String> =
        prefs(context).getString("periods", null)
            ?.split(",")?.filter { it.isNotBlank() && yearsOf(it) != null }?.distinct()
            ?: DEFAULT_PERIODS

    fun setPeriods(context: Context, ids: List<String>) =
        prefs(context).edit().putString("periods", ids.distinct().joinToString(",")).apply()

    fun addPeriod(context: Context, id: String) = setPeriods(context, periods(context) + id)

    fun removePeriod(context: Context, id: String) = setPeriods(context, periods(context) - id)

    /** Whether the location's own monthly normals are shown among the averages. */
    fun showsNormals(context: Context) = prefs(context).getBoolean("show_normals", true)

    fun setShowsNormals(context: Context, v: Boolean) = prefs(context).edit().putBoolean("show_normals", v).apply()

    /** A copy of a location carrying averages is told apart by this prefix on its forecast source. */
    const val SOURCE_PREFIX = "tenki_climate:"

    private const val FORMAT_VERSION = 3
    private const val NORMAL_FIRST = 1991
    private const val PACE_MS = 15_000L
    private const val RATE_LIMIT_WAIT_MS = 65_000L
    private const val RATE_LIMIT_RETRIES = 4
    private const val SMOOTHING_HALF_WINDOW = 7 // ±7 days: a 15-day running mean
    private const val WET_DAY_MM = 1.0
    private const val SNOW_CM_PER_MM = 0.7 // Open-Meteo’s own ratio for fresh snow
    private const val REFETCH_AFTER_MS = 365L * 24 * 3600 * 1000
    private const val MOVED_DEGREES = 0.05 // ~5 km: the archive’s grid is coarser than that
    private const val DAYS_EACH_WAY = 365
    private const val ARCHIVE_URL = "https://archive-api.open-meteo.com/v1/archive"

    private val CUMULATIVE = intArrayOf(0, 31, 60, 91, 121, 152, 182, 213, 244, 274, 305, 335)

    /** The row of [month] (1–12) and [day] in the leap-year calendar. */
    fun dayIndex(month: Int, day: Int) = CUMULATIVE[month - 1] + day - 1

    private val memory = ConcurrentHashMap<String, Cache>()
    private val inFlight = ConcurrentHashMap.newKeySet<String>()

    private fun file(context: Context, location: Location) = File(
        File(context.filesDir, "climate"),
        location.formattedId.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".json"
    )

    private fun Cache.fits(location: Location) =
        abs(latitude - location.latitude) < MOVED_DEGREES &&
            abs(longitude - location.longitude) < MOVED_DEGREES &&
            System.currentTimeMillis() - fetchedAt < REFETCH_AFTER_MS

    /** When the saved averages for [location] were downloaded; null when there are none to use. */
    fun fetchedAt(context: Context, location: Location): Long? =
        cached(context, location)?.let { memory[location.formattedId]?.fetchedAt }

    /** What is on hand for [location] right now, without any network: null when a period is missing. */
    fun cached(context: Context, location: Location): List<Table>? {
        val wanted = periods(context)
        // A table stands for the years it was made from: a "latest" period moves on each January
        fun Cache.pick(): List<Table>? = wanted.map { id ->
            val years = yearsOf(id) ?: return null
            tables.firstOrNull { it.id == id && it.firstYear == years.first && it.lastYear == years.last }
                ?: return null
        }
        memory[location.formattedId]?.takeIf { it.fits(location) }?.pick()?.let { return it }
        val stored = try {
            file(context, location).takeIf { it.exists() }?.readText()?.let { readCache(JSONObject(it)) }
        } catch (_: Exception) {
            null
        } ?: return null
        memory[location.formattedId] = stored
        return stored.takeIf { it.fits(location) }?.pick()
    }

    private fun prefs(context: Context) = context.getSharedPreferences("tenki_climate", Context.MODE_PRIVATE)

    /** The averages card's chart height, in dp — its own, starting at the daily forecast's. */
    fun chartHeight(context: Context) = prefs(context).getInt(
        "chart_height",
        org.breezyweather.tenki.TenkiUiState.getInstance(context).dailyChartHeight
    )

    /** Which period the year card draws — one of [periods], the first when the chosen one is gone. */
    fun yearPeriod(context: Context): String {
        val all = periods(context)
        return prefs(context).getString("year_period", null)?.takeIf { it in all } ?: all.firstOrNull() ?: ID_NORMAL
    }

    fun setYearPeriod(context: Context, id: String) = prefs(context).edit().putString("year_period", id).apply()

    /** Which view the year card draws: lines, band, table, ring, calendar, or all of them. */
    fun yearView(context: Context): String = prefs(context).getString("year_view", null) ?: "lines"

    fun setYearView(context: Context, id: String) = prefs(context).edit().putString("year_view", id).apply()

    /** The vertical zoom of one year view (its kind's id), set by a pinch: 1 is its first height. */
    fun yearScale(context: Context, id: String): Float = prefs(context).getFloat("year_scale_$id", 1f)

    fun setYearScale(context: Context, id: String, scale: Float) =
        prefs(context).edit().putFloat("year_scale_$id", scale).apply()

    fun setChartHeight(context: Context, dp: Int) = prefs(context).edit().putInt("chart_height", dp).apply()

    fun isFetching(location: Location) = location.formattedId in inFlight

    private val waiters = ConcurrentHashMap<String, MutableList<() -> Unit>>()
    private val watchers = ConcurrentHashMap<String, MutableList<() -> Unit>>()

    /** Pieces downloaded so far and in all, and the years of the piece now coming, per place. */
    class Progress(val done: Int, val total: Int, val years: String, val paused: Boolean = false)

    private val progress = ConcurrentHashMap<String, Progress>()
    private val errors = ConcurrentHashMap<String, String>()

    fun progressOf(location: Location): Progress? = progress[location.formattedId]

    /** Why the last download for [location] failed, in the words of the exception; null if it did not. */
    fun errorOf(location: Location): String? = errors[location.formattedId]

    /**
     * Fetches the averages for [location] unless they are being fetched already, and calls [done]
     * on the main thread when that fetch ends — however it ends. Several cards can wait on one fetch.
     *
     * The place is marked as being fetched before anything is launched, so a second card bound in
     * the same frame joins this fetch instead of starting one of its own.
     */
    fun ensure(
        activity: Context,
        location: Location,
        onProgress: (() -> Unit)? = null,
        done: () -> Unit,
    ) {
        waiters.getOrPut(location.formattedId) { java.util.Collections.synchronizedList(mutableListOf()) }.add(done)
        onProgress?.let {
            watchers.getOrPut(location.formattedId) { java.util.Collections.synchronizedList(mutableListOf()) }.add(it)
        }
        if (!inFlight.add(location.formattedId)) return
        errors.remove(location.formattedId)
        val context = activity.applicationContext
        // Not the activity's scope: leaving the screen must not throw away a download half done
        kotlinx.coroutines.GlobalScope.launch(Dispatchers.Main) {
            try {
                download(context, location)
            } catch (e: Exception) {
                // The card shows what went wrong, and waits for a tap to ask again. Logged at ERROR
                // level: the one level EMUI keeps, so the reason can be read over adb
                errors[location.formattedId] = e.message ?: e.javaClass.simpleName
                android.util.Log.e("TenkiClimate", "download failed for ${location.formattedId}", e)
            } finally {
                inFlight.remove(location.formattedId)
                progress.remove(location.formattedId)
            }
            watchers.remove(location.formattedId)
            waiters.remove(location.formattedId)?.toList()?.forEach { it() }
        }
    }

    /** One stretch of years from the archive — a request that the server answers in seconds. */
    private fun downloadYears(location: Location, first: Int, last: Int): JSONObject {
        val url = ARCHIVE_URL +
            "?latitude=" + String.format(Locale.US, "%.4f", location.latitude) +
            "&longitude=" + String.format(Locale.US, "%.4f", location.longitude) +
            "&start_date=$first-01-01&end_date=$last-12-31" +
            "&daily=" + SERIES.joinToString(",") +
            "&timezone=auto"
        var failure: Exception? = null
        repeat(2) { // once more on a failure: the archive is slow on a cold place, rarely down
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 120_000
                setRequestProperty("User-Agent", BreezyWeather.instance.userAgent)
            }
            try {
                // Over the free tier's quota: asking again at once only digs deeper — the caller waits
                if (connection.responseCode == 429) throw RateLimited()
                if (connection.responseCode != 200) throw IllegalStateException("HTTP ${connection.responseCode}")
                return JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).getJSONObject("daily")
            } catch (e: RateLimited) {
                throw e
            } catch (e: Exception) {
                failure = e
            } finally {
                connection.disconnect()
            }
        }
        throw failure!!
    }

    /** HTTP 429: the archive's per-minute quota is spent for now. */
    private class RateLimited : Exception("HTTP 429")

    /**
     * A stretch already downloaded. Kept: a retry resumes after it, and any period the reader adds
     * later is worked out from the pieces on disk.
     */
    private fun partFile(context: Context, location: Location, first: Int, last: Int) = File(
        File(context.filesDir, "climate/parts"),
        "${location.formattedId}_" +
            String.format(Locale.US, "%.2f_%.2f", location.latitude, location.longitude) +
            "_${first}_$last.json"
    )

    /**
     * Downloads, reduces and stores the averages for [location], on the IO dispatcher.
     *
     * In five-year stretches rather than one request for all of them: a place the archive has not
     * served lately took over two minutes to answer in one piece (Saba, 16 December 2026), past any
     * sensible timeout — in stretches each answer comes in seconds.
     */
    private suspend fun download(context: Context, location: Location): List<Table> = withContext(Dispatchers.IO) {
        val lastYear = lastCompleteYear()
        val wanted = periods(context)
        val earliest = wanted.mapNotNull { yearsOf(it)?.first }.minOrNull() ?: NORMAL_FIRST
        // Pieces line up on 1991 whatever is asked for, so the ones on disk keep fitting
        val firstChunk = NORMAL_FIRST + Math.floorDiv(minOf(earliest, NORMAL_FIRST) - NORMAL_FIRST, CHUNK_YEARS) * CHUNK_YEARS
        val merged = JSONObject().apply {
            put("time", JSONArray())
            SERIES.forEach { put(it, JSONArray()) }
        }
        var first = firstChunk
        val total = (lastYear - firstChunk) / CHUNK_YEARS + 1
        var done = 0
        var fetchedAny = false
        while (first <= lastYear) {
            val last = minOf(first + CHUNK_YEARS - 1, lastYear)
            progress[location.formattedId] = Progress(done, total, "$first–$last")
            withContext(Dispatchers.Main) { watchers[location.formattedId]?.toList()?.forEach { it() } }
            val saved = partFile(context, location, first, last)
            val part = if (saved.exists()) {
                JSONObject(saved.readText())
            } else {
                // The free archive counts a long, many-variable request as many calls, and allows
                // 600 a minute: a five-year stretch costs about 120, so seven in a row ran into
                // HTTP 429 on the last (Madeira, 16 December 2026). Paced, and on a 429 we wait out
                // the minute and go on from the stretch that was refused.
                if (fetchedAny) delay(PACE_MS)
                var attempt = 0
                var result: JSONObject? = null
                while (result == null) {
                    try {
                        result = downloadYears(location, first, last)
                    } catch (e: RateLimited) {
                        if (++attempt > RATE_LIMIT_RETRIES) {
                            throw IllegalStateException("$first–$last: HTTP 429", e)
                        }
                        progress[location.formattedId] = Progress(done, total, "$first–$last", paused = true)
                        withContext(Dispatchers.Main) { watchers[location.formattedId]?.toList()?.forEach { it() } }
                        delay(RATE_LIMIT_WAIT_MS)
                        progress[location.formattedId] = Progress(done, total, "$first–$last")
                        withContext(Dispatchers.Main) { watchers[location.formattedId]?.toList()?.forEach { it() } }
                    } catch (e: Exception) {
                        throw IllegalStateException("$first–$last: ${e.message ?: e.javaClass.simpleName}", e)
                    }
                }
                fetchedAny = true
                saved.parentFile?.mkdirs()
                saved.writeText(result.toString())
                result
            }
            done++
            (listOf("time") + SERIES).forEach { key ->
                val from = part.optJSONArray(key) ?: JSONArray()
                val to = merged.getJSONArray(key)
                for (i in 0 until from.length()) to.put(from.opt(i))
            }
            first = last + 1
        }
        val tables = wanted.mapNotNull { id -> yearsOf(id)?.let { reduce(merged, id, it.first, it.last) } }
        // The pieces stay: a period added later is worked out from them, with no download at all
        val cache = Cache(location.latitude, location.longitude, System.currentTimeMillis(), tables)
        memory[location.formattedId] = cache
        file(context, location).apply {
            parentFile?.mkdirs()
            val part = File(parentFile, "$name.part")
            part.writeText(writeCache(cache).toString())
            part.renameTo(this)
        }
        tables
    }

    private const val CHUNK_YEARS = 5
    private val SERIES = listOf(
        "temperature_2m_max",
        "temperature_2m_min",
        "precipitation_sum",
        "rain_sum",
        "snowfall_sum",
        "sunshine_duration",
        "wind_speed_10m_mean",
        "wind_direction_10m_dominant",
        "cloud_cover_mean"
    )

    // ---------------------------------------------------------------------------------------------
    // Reduction: 35 years of days → 366 smoothed rows

    private const val N = 366

    private class Sums {
        val sum = Array(9) { DoubleArray(N) }
        val count = Array(9) { IntArray(N) }
        val wet = IntArray(N)
        val windSin = DoubleArray(N)
        val windCos = DoubleArray(N)
    }

    private fun JSONArray.at(i: Int) = if (isNull(i)) Double.NaN else optDouble(i, Double.NaN)

    private fun reduce(daily: JSONObject, id: String, firstYear: Int, lastYear: Int): Table {
        val time = daily.getJSONArray("time")
        val series = listOf(
            "temperature_2m_max",
            "temperature_2m_min",
            "precipitation_sum",
            "rain_sum",
            "snowfall_sum",
            "sunshine_duration",
            "wind_speed_10m_mean",
            "cloud_cover_mean"
        ).map { daily.optJSONArray(it) ?: JSONArray() }
        val direction = daily.optJSONArray("wind_direction_10m_dominant") ?: JSONArray()

        val s = Sums()
        for (i in 0 until time.length()) {
            val date = time.getString(i) // yyyy-MM-dd
            val year = date.substring(0, 4).toInt()
            if (year < firstYear || year > lastYear) continue
            val row = dayIndex(date.substring(5, 7).toInt(), date.substring(8, 10).toInt())
            series.forEachIndexed { v, array ->
                val value = array.at(i)
                if (!value.isNaN()) {
                    s.sum[v][row] += value
                    s.count[v][row]++
                }
            }
            val precipitation = series[2].at(i)
            if (!precipitation.isNaN() && precipitation >= WET_DAY_MM) s.wet[row]++
            val degree = direction.at(i)
            if (!degree.isNaN()) {
                s.windSin[row] += sin(Math.toRadians(degree))
                s.windCos[row] += cos(Math.toRadians(degree))
            }
        }

        // A running mean across the year’s end, so that 1 January leans on late December too:
        // the table is a circle, and the chart scrolls through the turn of the year without a seam
        fun window(row: Int, block: (Int) -> Unit) {
            for (d in -SMOOTHING_HALF_WINDOW..SMOOTHING_HALF_WINDOW) block(Math.floorMod(row + d, N))
        }

        val days = (0 until N).map { row ->
            fun mean(v: Int): Double {
                var sum = 0.0
                var count = 0
                window(row) {
                    sum += s.sum[v][it]
                    count += s.count[v][it]
                }
                return if (count == 0) Double.NaN else sum / count
            }
            var wet = 0
            var precipitationDays = 0
            var sinSum = 0.0
            var cosSum = 0.0
            window(row) {
                wet += s.wet[it]
                precipitationDays += s.count[2][it]
                sinSum += s.windSin[it]
                cosSum += s.windCos[it]
            }
            Day(
                maxC = mean(0),
                minC = mean(1),
                precipitationMm = mean(2),
                rainMm = mean(3),
                snowMm = mean(4) / SNOW_CM_PER_MM, // cm of snow → mm of water: 0.7 cm fall from 1 mm
                wetChance = if (precipitationDays == 0) Double.NaN else wet.toDouble() / precipitationDays,
                sunshineS = mean(5),
                windKmh = mean(6),
                windDegree = (Math.toDegrees(atan2(sinSum, cosSum)) + 360.0) % 360.0,
                cloudCover = mean(7)
            )
        }
        return Table(id, firstYear, lastYear, days)
    }

    // ---------------------------------------------------------------------------------------------
    // Storage

    private fun Double.json(): Any = if (isNaN()) JSONObject.NULL else (this * 100.0).roundToInt() / 100.0

    private fun JSONArray.num(i: Int) = if (isNull(i)) Double.NaN else getDouble(i)

    private fun writeCache(cache: Cache) = JSONObject().apply {
        put("version", FORMAT_VERSION)
        put("latitude", cache.latitude)
        put("longitude", cache.longitude)
        put("fetchedAt", cache.fetchedAt)
        put(
            "tables",
            JSONArray().apply {
                cache.tables.forEach { table ->
                    put(
                        JSONObject().apply {
                            put("id", table.id)
                            put("firstYear", table.firstYear)
                            put("lastYear", table.lastYear)
                            put(
                                "days",
                                JSONArray().apply {
                                    table.days.forEach { d ->
                                        put(
                                            JSONArray().apply {
                                                listOf(
                                                    d.maxC, d.minC, d.precipitationMm, d.rainMm, d.snowMm,
                                                    d.wetChance, d.sunshineS, d.windKmh, d.windDegree, d.cloudCover
                                                ).forEach { put(it.json()) }
                                            }
                                        )
                                    }
                                }
                            )
                        }
                    )
                }
            }
        )
    }

    /** The ids the tables had before periods could be chosen (6.2.2+024 to +030). */
    private val OLD_IDS = mapOf("era5_1991_2020" to ID_NORMAL, "era5_latest30" to ID_LATEST, "era5_recent" to ID_RECENT)

    private fun readCache(json: JSONObject): Cache? {
        // Version 2 holds the same three tables under the old names: kept, so nobody downloads again
        if (json.optInt("version") !in 2..FORMAT_VERSION) return null
        val tables = json.getJSONArray("tables")
        return Cache(
            latitude = json.getDouble("latitude"),
            longitude = json.getDouble("longitude"),
            fetchedAt = json.getLong("fetchedAt"),
            tables = (0 until tables.length()).map { t ->
                val table = tables.getJSONObject(t)
                val days = table.getJSONArray("days")
                Table(
                    id = table.getString("id").let { OLD_IDS[it] ?: it },
                    firstYear = table.getInt("firstYear"),
                    lastYear = table.getInt("lastYear"),
                    days = (0 until days.length()).map { i ->
                        val r = days.getJSONArray(i)
                        Day(
                            r.num(0), r.num(1), r.num(2), r.num(3), r.num(4),
                            r.num(5), r.num(6), r.num(7), r.num(8), r.num(9)
                        )
                    }
                )
            }.takeIf { list -> list.all { it.days.size == N } } ?: return null
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Drawing: a table becomes a location whose daily forecast is the averages

    /** The calendar days from a year back to a year ahead of today, local midnight each. */
    private fun axis(location: Location): List<Pair<Date, Int>> {
        val calendar = Calendar.getInstance(location.timeZone).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -DAYS_EACH_WAY)
        }
        return (0..2 * DAYS_EACH_WAY).map {
            val entry = calendar.time to dayIndex(calendar[Calendar.MONTH] + 1, calendar[Calendar.DAY_OF_MONTH])
            calendar.add(Calendar.DAY_OF_YEAR, 1)
            entry
        }
    }

    private fun Double.orNull() = takeIf { !it.isNaN() }

    private fun code(day: Day): WeatherCode? {
        val wet = day.wetChance.orNull() ?: return null
        if (wet >= 0.5) {
            val share = day.snowMm.orNull()?.let { snow ->
                day.precipitationMm.orNull()?.takeIf { it > 0 }?.let { snow / it }
            } ?: 0.0
            return when {
                share >= 0.6 -> WeatherCode.SNOW
                share >= 0.25 -> WeatherCode.SLEET
                else -> WeatherCode.RAIN
            }
        }
        val cloud = day.cloudCover.orNull() ?: return null
        return when {
            cloud < 35 -> WeatherCode.CLEAR
            cloud < 70 -> WeatherCode.PARTLY_CLOUDY
            else -> WeatherCode.CLOUDY
        }
    }

    /**
     * [location] with its daily forecast replaced by [table]’s averages, a year each way of today.
     *
     * The precipitation is split evenly between the two halves of the day, so that the day’s total
     * reads as the average; the chance of precipitation is the share of days that had at least 1 mm.
     */
    fun asLocation(location: Location, table: Table): Location {
        val days = axis(location).map { (date, row) ->
            val d = table.days[row]
            val code = code(d)
            fun half(temperature: Double) = HalfDay(
                weatherCode = code,
                temperature = temperature.orNull()?.let { Temperature(temperature = it.celsius) },
                precipitation = d.precipitationMm.orNull()?.let { total ->
                    Precipitation(
                        total = (total / 2).millimeters,
                        rain = d.rainMm.orNull()?.let { (it / 2).millimeters },
                        snow = d.snowMm.orNull()?.let { (it / 2).millimeters }
                    )
                },
                precipitationProbability = d.wetChance.orNull()?.let {
                    PrecipitationProbability(total = (it * 100).roundToInt().percent)
                },
                wind = d.windKmh.orNull()?.let { Wind(degree = d.windDegree.orNull(), speed = it.kilometersPerHour) }
            )
            Daily(
                date = date,
                day = half(d.maxC),
                night = half(d.minC),
                sunshineDuration = d.sunshineS.orNull()?.seconds
            )
        }
        return location.copy(
            forecastSource = SOURCE_PREFIX + table.id,
            weather = Weather(dailyForecast = days)
        )
    }

    /**
     * The location’s own monthly normals, day by day: each month’s value placed on its middle day
     * and joined to its neighbours by straight lines, round the year’s end as well. Temperatures only
     * — that is all a normals source gives. Null when the year is not complete.
     */
    fun normalsAsLocation(location: Location): Location? {
        val normals = location.weather?.normals ?: return null
        val months = Month.entries.map { normals[it] }
        if (months.any { it?.daytimeTemperature == null || it.nighttimeTemperature == null }) return null
        // In the unit’s storage unit, tenths of a degree Celsius
        val high = months.map { it!!.daytimeTemperature!!.value.toDouble() }
        val low = months.map { it!!.nighttimeTemperature!!.value.toDouble() }
        val lengths = intArrayOf(31, 29, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
        val middles = (0 until 12).map { CUMULATIVE[it] + (lengths[it] - 1) / 2.0 }

        fun interpolate(values: List<Double>, row: Int): Double {
            // The month whose middle is at or before this row, round the circle
            var m = middles.indexOfLast { it <= row }
            val start = if (m < 0) middles[11] - N else middles[m]
            if (m < 0) m = 11
            val next = (m + 1) % 12
            val end = if (next == 0) middles[0] + N else middles[next]
            val t = (row - start) / (end - start)
            return values[m] + (values[next] - values[m]) * t
        }

        val days = axis(location).map { (date, row) ->
            Daily(
                date = date,
                day = HalfDay(temperature = Temperature(temperature = interpolate(high, row).deciCelsius)),
                night = HalfDay(temperature = Temperature(temperature = interpolate(low, row).deciCelsius))
            )
        }
        return location.copy(
            forecastSource = SOURCE_PREFIX + "normals",
            weather = Weather(dailyForecast = days)
        )
    }
}
