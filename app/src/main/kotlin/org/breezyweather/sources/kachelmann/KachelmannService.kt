/*
 * This file is part of 白い熊 天気, a fork of Breezy Weather.
 *
 * It is free software: you can redistribute it and/or modify it under the terms of the GNU Lesser
 * General Public License as published by the Free Software Foundation, version 3 of the License.
 */

package org.breezyweather.sources.kachelmann

import android.content.Context
import breezyweather.domain.location.model.Location
import breezyweather.domain.source.SourceContinent
import breezyweather.domain.source.SourceFeature
import breezyweather.domain.weather.wrappers.WeatherWrapper
import dagger.hilt.android.qualifiers.ApplicationContext
import io.reactivex.rxjava3.core.Observable
import io.reactivex.rxjava3.schedulers.Schedulers
import org.breezyweather.R
import org.breezyweather.common.source.HttpSource
import org.breezyweather.common.source.WeatherSource
import org.breezyweather.tenki.kachelmann.KachelmannParser
import org.breezyweather.tenki.kachelmann.TenkiKachelmann
import java.io.File
import javax.inject.Inject

/**
 * shiroikuma fork: Kachelmannwetter as a forecast source — hours (up to 72), days (up to 14) and
 * the present hour, read from the place's public forecast page in a browser view, once per
 * refresh. A personal source by design: one page per place, only when the reader refreshes.
 */
class KachelmannService @Inject constructor(
    @ApplicationContext private val context: Context,
) : HttpSource(), WeatherSource {

    override val id = ID
    override val name = "Kachelmannwetter"
    override val continent = SourceContinent.WORLDWIDE
    override val privacyPolicyUrl = "https://kachelmannwetter.com/de/datenschutz"
    override val attributionLinks = mapOf("Kachelmannwetter" to "https://kachelmannwetter.com/")

    private val attribution = "Kachelmannwetter (kachelmannwetter.com). " +
        context.getString(R.string.data_modified, context.getString(R.string.brand_name))

    override val supportedFeatures = mapOf(
        SourceFeature.FORECAST to attribution,
        SourceFeature.CURRENT to attribution
    )

    override fun requestWeather(
        context: Context,
        location: Location,
        requestedFeatures: List<SourceFeature>,
    ): Observable<WeatherWrapper> = Observable.create<WeatherWrapper> { emitter ->
        val url = TenkiKachelmann.findPageUrl(context, location)
        if (url == null) {
            emitter.tryOnError(
                TenkiKachelmann.Failure(
                    TenkiKachelmann.Failure.Kind.NO_PAGE,
                    context.getString(R.string.tenki_kachelmann_no_page)
                )
            )
            return@create
        }
        TenkiKachelmann.fetch(context, location.formattedId, url) { result ->
            result.fold(
                onSuccess = { json ->
                    try {
                        // Kept beside the page: what the parser was given, for reading over adb
                        File(TenkiKachelmann.dir(context), "${safe(location.formattedId)}_last.json").writeText(json)
                        val weather = KachelmannParser.parse(json, location)
                        emitter.onNext(
                            WeatherWrapper(
                                dailyForecast = weather.dailyForecast.takeIf { SourceFeature.FORECAST in requestedFeatures },
                                hourlyForecast = weather.hourlyForecast.takeIf { SourceFeature.FORECAST in requestedFeatures },
                                current = weather.current.takeIf { SourceFeature.CURRENT in requestedFeatures }
                            )
                        )
                        emitter.onComplete()
                    } catch (e: Exception) {
                        android.util.Log.e("Kachelmann", "parse failed for ${location.formattedId}", e)
                        emitter.tryOnError(e)
                    }
                },
                onFailure = { emitter.tryOnError(it) }
            )
        }
    }.subscribeOn(Schedulers.io())

    private fun safe(id: String) = id.replace(Regex("[^A-Za-z0-9._-]"), "_")

    companion object {
        /** Also the key of its row in the refresh dialog, where its by-hand button hangs. */
        const val ID = "kachelmann"
    }
}
