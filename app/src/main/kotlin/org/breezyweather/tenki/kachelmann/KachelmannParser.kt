/*
 * This file is part of 白い熊 天気, a fork of Breezy Weather.
 *
 * It is free software: you can redistribute it and/or modify it under the terms of the GNU Lesser
 * General Public License as published by the Free Software Foundation, version 3 of the License.
 */

package org.breezyweather.tenki.kachelmann

import breezyweather.domain.location.model.Location
import breezyweather.domain.weather.model.Precipitation
import breezyweather.domain.weather.model.PrecipitationProbability
import breezyweather.domain.weather.model.Wind
import breezyweather.domain.weather.reference.WeatherCode
import breezyweather.domain.weather.wrappers.CurrentWrapper
import breezyweather.domain.weather.wrappers.DailyWrapper
import breezyweather.domain.weather.wrappers.HalfDayWrapper
import breezyweather.domain.weather.wrappers.HourlyWrapper
import breezyweather.domain.weather.wrappers.TemperatureWrapper
import breezyweather.domain.weather.wrappers.WeatherWrapper
import org.breezyweather.unit.precipitation.Precipitation.Companion.centimeters
import org.breezyweather.unit.precipitation.Precipitation.Companion.millimeters
import org.breezyweather.unit.ratio.Ratio.Companion.percent
import org.breezyweather.unit.speed.Speed
import org.breezyweather.unit.speed.Speed.Companion.kilometersPerHour
import org.breezyweather.unit.speed.Speed.Companion.knots
import org.breezyweather.unit.speed.Speed.Companion.metersPerSecond
import org.breezyweather.unit.speed.Speed.Companion.milesPerHour
import org.breezyweather.unit.temperature.Temperature
import org.breezyweather.unit.temperature.Temperature.Companion.celsius
import org.breezyweather.unit.temperature.Temperature.Companion.fahrenheit
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Date
import kotlin.math.abs
import kotlin.time.Duration.Companion.hours

/**
 * shiroikuma fork: turns what [TenkiKachelmann.EXTRACT_JS] read off Kachelmannwetter's page into
 * weather.
 *
 * - Hours, up to 72: temperature, dew point, mean wind with its direction, gusts, rain, snow and
 *   the weather symbol, from the page's hour-by-hour chart; the chance of precipitation from its
 *   24 hour tiles.
 * - Days, up to 14: the three day panels (high, low, the morning / afternoon / evening symbols,
 *   wind, gusts, the day's total) and the 14-day trend (high and low for ten days, precipitation
 *   and its chance, gusts and sunshine for all fourteen).
 * - Now: the hour nearest to it, as the site forecasts it.
 */
object KachelmannParser {

    private const val SNOW_CM_PER_MM = 0.7 // 7 cm of fresh snow from 10 mm of water

    private val MONTHS = listOf(
        "januar", "februar", "märz", "april", "mai", "juni",
        "juli", "august", "september", "oktober", "november", "dezember"
    )

    private val DIRECTIONS = listOf(
        "n", "nne", "ne", "ene", "e", "ese", "se", "sse",
        "s", "ssw", "sw", "wsw", "w", "wnw", "nw", "nnw"
    )

    private fun JSONArray?.doubleAt(i: Int): Double? =
        this?.takeIf { i < it.length() && !it.isNull(i) }?.optDouble(i)?.takeIf { !it.isNaN() }

    /** "12,5mm", "22km/h", "31°C" → the number. */
    private fun number(text: String?): Double? =
        text?.let { Regex("-?\\d+(?:[.,]\\d+)?").find(it)?.value?.replace(',', '.')?.toDoubleOrNull() }

    /** The site's symbol name, from a name ("rain_night") or an image ("…/sym_rain_night.svg"). */
    private fun symbolName(raw: String?): String? =
        raw?.substringAfterLast('/')?.removePrefix("sym_")?.removeSuffix(".svg")?.lowercase()?.takeIf { it.isNotBlank() }

    fun code(raw: String?): WeatherCode? {
        val s = symbolName(raw) ?: return null
        return when {
            "thunder" in s || "gewitter" in s -> WeatherCode.THUNDERSTORM
            "hail" in s -> WeatherCode.HAIL
            "sleet" in s || "snowrain" in s || "rainsnow" in s -> WeatherCode.SLEET
            "snow" in s -> WeatherCode.SNOW
            "rain" in s || "shower" in s || "drizzle" in s -> WeatherCode.RAIN
            "fog" in s || "mist" in s -> WeatherCode.FOG
            "haze" in s -> WeatherCode.HAZE
            "wind" in s -> WeatherCode.WIND
            "partly" in s || "mostlysunny" in s || "fair" in s -> WeatherCode.PARTLY_CLOUDY
            "cloud" in s || "overcast" in s -> WeatherCode.CLOUDY
            "sun" in s || "clear" in s -> WeatherCode.CLEAR
            else -> null
        }
    }

    private class Units(json: JSONObject?) {
        val fahrenheit = json?.optString("temp")?.contains("F") == true
        val wind = json?.optString("wind").orEmpty().lowercase()

        fun temperature(v: Double?): Temperature? = v?.let { if (fahrenheit) it.fahrenheit else it.celsius }

        fun speed(v: Double?): Speed? = v?.let {
            when {
                "m/s" in wind -> it.metersPerSecond
                "kn" in wind || "kt" in wind -> it.knots
                "mph" in wind -> it.milesPerHour
                else -> it.kilometersPerHour
            }
        }
    }

    /** The values of one chart series by time, whether drawn as [t, v] or as {x, y}. */
    private fun series(hourly: JSONArray?, name: String): Map<Long, Double> {
        val data = (0 until (hourly?.length() ?: 0)).map { hourly!!.getJSONObject(it) }
            .firstOrNull { it.optString("name") == name }
            ?.optJSONArray("data") ?: return emptyMap()
        return buildMap {
            for (i in 0 until data.length()) {
                when (val point = data.opt(i)) {
                    is JSONArray -> point.doubleAt(1)?.let { put(point.getLong(0), it) }
                    is JSONObject -> if (point.has("x") && !point.isNull("y")) put(point.getLong("x"), point.getDouble("y"))
                }
            }
        }
    }

    /** Local midnight of [day].[month] in [location]'s zone, in the year that puts it nearest now. */
    private fun dayDate(location: Location, day: Int, month: Int): Date {
        val now = Calendar.getInstance(location.timeZone)
        return (-1..1).map { shift ->
            Calendar.getInstance(location.timeZone).apply {
                clear()
                set(now[Calendar.YEAR] + shift, month - 1, day, 0, 0, 0)
            }.time
        }.minBy { abs(it.time - now.timeInMillis) }
    }

    private fun startOfDay(location: Location, time: Long): Date = Calendar.getInstance(location.timeZone).apply {
        timeInMillis = time
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.time

    private class Day(val date: Date) {
        var max: Double? = null
        var min: Double? = null
        var dayCode: WeatherCode? = null
        var nightCode: WeatherCode? = null
        var precipitation: Double? = null
        var probability: Double? = null
        var windSpeed: Double? = null
        var windDegree: Double? = null
        var gusts: Double? = null
        var sunshineHours: Double? = null
        var snow = false
    }

    fun parse(json: String, location: Location): WeatherWrapper {
        val o = JSONObject(json)
        val units = Units(o.optJSONObject("units"))
        val hourlyJson = o.optJSONArray("hourly")
        val temperature = series(hourlyJson, "Temperatur")
        val dewPoint = series(hourlyJson, "Taupunkt")
        val wind = series(hourlyJson, "Mittelwind")
        val gusts = series(hourlyJson, "Windböen")
        val rain = series(hourlyJson, "Regen")
        val snow = series(hourlyJson, "Schnee")
        val symbols = o.optJSONArray("symbols")
        val directions = o.optJSONArray("direction")
        val times = temperature.keys.sorted()

        // The tiles name their hour only ("14:00 Uhr"): each is the next chart hour with that hour
        val probabilityAt = mutableMapOf<Long, Double>()
        o.optJSONArray("tiles")?.let { tiles ->
            var from = 0
            for (i in 0 until tiles.length()) {
                val tile = tiles.getJSONObject(i)
                val hour = number(tile.optString("hour"))?.toInt() ?: continue
                val probability = tile.takeIf { !it.isNull("prob") }?.optDouble("prob") ?: continue
                val index = (from until times.size).firstOrNull {
                    Calendar.getInstance(location.timeZone).apply { timeInMillis = times[it] }[Calendar.HOUR_OF_DAY] == hour
                } ?: continue
                probabilityAt[times[index]] = probability
                from = index + 1
            }
        }

        val hourly = times.mapIndexed { i, t ->
            val symbol = symbols?.optString(i)?.takeIf { it.isNotEmpty() && symbols.length() == times.size }
            val rainMm = rain[t]
            val snowCm = snow[t]
            HourlyWrapper(
                date = Date(t),
                isDaylight = symbol?.let { !it.endsWith("_night") },
                weatherCode = code(symbol),
                temperature = TemperatureWrapper(temperature = units.temperature(temperature[t])),
                precipitation = if (rainMm != null || snowCm != null) {
                    Precipitation(
                        total = ((rainMm ?: 0.0) + (snowCm ?: 0.0) / SNOW_CM_PER_MM).millimeters,
                        rain = rainMm?.millimeters,
                        snow = snowCm?.centimeters
                    )
                } else {
                    null
                },
                precipitationProbability = probabilityAt[t]?.let { PrecipitationProbability(total = it.percent) },
                wind = Wind(
                    degree = directions.doubleAt(i)?.takeIf { directions!!.length() == times.size },
                    speed = units.speed(wind[t]),
                    gusts = units.speed(gusts[t])
                ),
                dewPoint = units.temperature(dewPoint[t])
            )
        }

        // ---------------------------------------------------------------- days
        val days = sortedMapOf<Long, Day>()
        fun day(date: Date) = days.getOrPut(date.time) { Day(date) }

        // The 14-day trend: dates as "17.12."
        o.optJSONObject("d14")?.let { d14 ->
            val dates = d14.optJSONArray("dates") ?: JSONArray()
            val maxmin = d14.optJSONArray("maxmin")
            val tmax = (0 until (maxmin?.length() ?: 0)).map { maxmin!!.getJSONObject(it) }
                .firstOrNull { it.optString("name") == "Tmax" }?.optJSONArray("data")
            val tmin = (0 until (maxmin?.length() ?: 0)).map { maxmin!!.getJSONObject(it) }
                .firstOrNull { it.optString("name") == "Tmin" }?.optJSONArray("data")
            val sunRel = d14.optJSONArray("sunRel")
            for (i in 0 until dates.length()) {
                val parts = dates.optString(i).split('.').mapNotNull { it.trim().toIntOrNull() }
                if (parts.size < 2) continue
                val d = day(dayDate(location, parts[0], parts[1]))
                d.max = tmax.doubleAt(i)
                d.min = tmin.doubleAt(i)
                d.precipitation = d14.optJSONArray("rain").doubleAt(i)
                d.probability = d14.optJSONArray("prob").doubleAt(i)
                d.gusts = d14.optJSONArray("gusts").doubleAt(i)
                d.sunshineHours = d14.optJSONArray("sun").doubleAt(i)
                d.snow = d14.optJSONArray("rtype")?.optString(i)?.contains("snow") == true
                // No symbol in the trend: the day's look from its chance of a wet day and its sun
                val wet = (d.probability ?: 0.0) >= 50 && (d.precipitation ?: 0.0) >= 1.0
                val sun = sunRel.doubleAt(i)
                d.dayCode = when {
                    wet -> if (d.snow) WeatherCode.SNOW else WeatherCode.RAIN
                    sun == null -> null
                    sun >= 60 -> WeatherCode.CLEAR
                    sun >= 30 -> WeatherCode.PARTLY_CLOUDY
                    else -> WeatherCode.CLOUDY
                }
                d.nightCode = if (wet) d.dayCode else null
            }
        }

        // The three day panels, "Heute 16.Dezember": the site's own day forecast, so it wins
        o.optJSONArray("days")?.let { panels ->
            for (i in 0 until panels.length()) {
                val p = panels.getJSONObject(i)
                val head = p.optString("head").lowercase()
                val dayOfMonth = Regex("(\\d{1,2})\\.").find(head)?.groupValues?.get(1)?.toIntOrNull() ?: continue
                val month = MONTHS.indexOfFirst { it in head }.takeIf { it >= 0 }?.plus(1) ?: continue
                val d = day(dayDate(location, dayOfMonth, month))
                number(p.optString("max"))?.let { d.max = it }
                number(p.optString("min"))?.let { d.min = it }
                (code(p.optString("afternoon")) ?: code(p.optString("morning")))?.let { d.dayCode = it }
                code(p.optString("evening"))?.let { d.nightCode = it }
                number(p.optString("wind"))?.let { d.windSpeed = it }
                Regex("wi-from-([a-z]+)").find(p.optString("dir"))?.groupValues?.get(1)
                    ?.let { DIRECTIONS.indexOf(it) }?.takeIf { it >= 0 }?.let { d.windDegree = it * 22.5 }
                number(p.optString("gusts"))?.let { d.gusts = it }
                number(p.optString("rain"))?.let { d.precipitation = it }
            }
        }

        // Today and the days the trend leaves out still have their hours: high and low from them
        hourly.groupBy { startOfDay(location, it.date.time).time }.forEach { (start, hours) ->
            val d = days[start] ?: return@forEach
            val temps = hours.mapNotNull { h -> temperature[h.date.time] }
            if (hours.size >= 20 && temps.isNotEmpty()) {
                if (d.max == null) d.max = temps.max()
                if (d.min == null) d.min = temps.min()
            }
        }

        val daily = days.values.map { d ->
            fun half(t: Double?, code: WeatherCode?) = HalfDayWrapper(
                weatherCode = code,
                temperature = TemperatureWrapper(temperature = units.temperature(t)),
                precipitation = d.precipitation?.let { total ->
                    Precipitation(
                        total = (total / 2).millimeters,
                        rain = if (d.snow) null else (total / 2).millimeters
                    )
                },
                precipitationProbability = d.probability?.let { PrecipitationProbability(total = it.percent) },
                wind = if (d.windSpeed != null || d.gusts != null) {
                    Wind(degree = d.windDegree, speed = units.speed(d.windSpeed), gusts = units.speed(d.gusts))
                } else {
                    null
                }
            )
            DailyWrapper(
                date = d.date,
                day = half(d.max, d.dayCode),
                night = half(d.min, d.nightCode ?: d.dayCode),
                sunshineDuration = d.sunshineHours?.hours
            )
        }

        // ---------------------------------------------------------------- now
        val now = System.currentTimeMillis()
        val current = hourly.minByOrNull { abs(it.date.time - now) }
            ?.takeIf { abs(it.date.time - now) <= 90 * 60 * 1000L }
            ?.let { h ->
                CurrentWrapper(
                    weatherCode = h.weatherCode,
                    temperature = h.temperature,
                    wind = h.wind,
                    dewPoint = h.dewPoint
                )
            }

        return WeatherWrapper(
            dailyForecast = daily,
            hourlyForecast = hourly,
            current = current
        )
    }
}
