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

package org.breezyweather.ui.common.composables

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import breezyweather.domain.location.model.Location
import breezyweather.domain.source.SourceContinent
import breezyweather.domain.source.SourceFeature
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import org.breezyweather.BreezyWeather
import org.breezyweather.BuildConfig
import org.breezyweather.R
import org.breezyweather.common.extensions.currentLocale
import org.breezyweather.common.source.ConfigurableSource
import org.breezyweather.common.source.HttpSource
import org.breezyweather.common.source.NonFreeNetSource
import org.breezyweather.common.source.RemovedSource
import org.breezyweather.common.source.WeatherSource
import org.breezyweather.common.source.getName
import org.breezyweather.common.utils.helpers.IntentHelper
import org.breezyweather.common.utils.helpers.SnackbarHelper
import org.breezyweather.domain.settings.SettingsManager
import org.breezyweather.domain.source.SelectableSource
import org.breezyweather.domain.source.resourceName
import org.breezyweather.sources.SourceManager
import org.breezyweather.ui.common.widgets.Material3ExpressiveCardListItem
import org.breezyweather.ui.main.MainActivity
import org.breezyweather.ui.settings.preference.composables.EditTextPreferenceView
import org.breezyweather.ui.settings.preference.composables.ListPreferenceView
import org.breezyweather.ui.settings.preference.composables.ListPreferenceViewWithCard
import org.breezyweather.ui.settings.preference.composables.ListPreferenceWithGroupsView
import org.breezyweather.ui.settings.preference.composables.PreferenceView
import org.breezyweather.ui.settings.preference.composables.SectionFooter
import org.breezyweather.ui.settings.preference.composables.SectionHeader
import org.breezyweather.ui.tenki.TextButton
import java.text.Collator

@Composable
fun LocationPreference(
    activity: MainActivity,
    location: Location,
    onClose: ((location: Location?) -> Unit),
    locationExists: ((location: Location) -> Boolean),
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val dialogWeatherSourcesOpenState = remember { mutableStateOf(false) }
    val dialogAdditionalLocationPreferencesOpenState = remember { mutableStateOf(false) }
    val sourcesWithPreferencesScreen = remember { activity.sourceManager.sourcesWithPreferencesScreen(location) }

    Column(
        modifier = modifier.verticalScroll(rememberScrollState())
    ) {
        if (location.isCurrentPosition) {
            val locationSources = activity.sourceManager.getLocationSources()
            SourceView(
                title = stringResource(R.string.settings_location_service),
                iconId = R.drawable.ic_location,
                selectedKey = SettingsManager.getInstance(activity).locationSource,
                sourceList = locationSources.map {
                    Triple(
                        it.id,
                        it.getName(context),
                        it !is RemovedSource &&
                            (it !is ConfigurableSource || it.isConfigured) &&
                            (BuildConfig.FLAVOR != "freenet" || it !is NonFreeNetSource)
                    )
                }.toImmutableList(),
                colors = ListItemDefaults.colors(
                    containerColor = Color.Transparent
                )
            ) { sourceId ->
                SettingsManager.getInstance(activity).locationSource = sourceId
                onClose(null)
            }
        }
        PreferenceView(
            titleId = R.string.settings_weather_sources,
            iconId = R.drawable.ic_factory,
            summaryId = R.string.settings_weather_sources_per_location_summary,
            colors = ListItemDefaults.colors(
                containerColor = Color.Transparent
            )
        ) {
            dialogWeatherSourcesOpenState.value = true
        }
        if (!location.isCurrentPosition || sourcesWithPreferencesScreen.isNotEmpty()) {
            PreferenceView(
                titleId = R.string.settings_per_location,
                iconId = R.drawable.ic_settings,
                summaryId = R.string.settings_per_location_summary,
                colors = ListItemDefaults.colors(
                    containerColor = Color.Transparent
                )
            ) {
                dialogAdditionalLocationPreferencesOpenState.value = true
            }
        }
        PreferenceView(
            titleId = R.string.settings_global,
            iconId = R.drawable.ic_home,
            summaryId = R.string.settings_main_summary,
            colors = ListItemDefaults.colors(
                containerColor = Color.Transparent
            )
        ) {
            IntentHelper.startMainScreenSettingsActivity(activity)
            onClose(null)
        }

        if (dialogWeatherSourcesOpenState.value) {
            SecondarySourcesPreference(
                sourceManager = activity.sourceManager,
                location = location,
                onClose = { newLocation ->
                    if (newLocation != null) {
                        if (location.forecastSource != newLocation.forecastSource) {
                            // Don't save if matches an existing location/forecast source
                            if (locationExists(newLocation)) {
                                SnackbarHelper.showSnackbar(
                                    activity.getString(R.string.location_message_already_exists)
                                )
                                dialogWeatherSourcesOpenState.value = false
                                onClose(null)
                            } else {
                                dialogWeatherSourcesOpenState.value = false
                                onClose(newLocation)
                            }
                        } else {
                            dialogWeatherSourcesOpenState.value = false
                            onClose(newLocation)
                        }
                    } else {
                        dialogWeatherSourcesOpenState.value = false
                    }
                },
                locationExists = locationExists
            )
        }

        if (dialogAdditionalLocationPreferencesOpenState.value) {
            val hasChangedPreferences = remember { mutableStateOf(false) }
            val customName = remember {
                mutableStateOf(location.customName)
            }
            AlertDialogNoPadding(
                title = {
                    Text(
                        text = stringResource(R.string.settings_per_location),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.headlineSmall
                    )
                },
                text = {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                    ) {
                        if (!location.isCurrentPosition) {
                            SectionHeader(title = stringResource(R.string.settings_section_general))
                            EditTextPreferenceView(
                                title = stringResource(R.string.location_custom_name),
                                summary = { _, value ->
                                    value.ifEmpty { location.cityAndDistrict }
                                },
                                content = location.customName.let {
                                    if (it.isNullOrEmpty()) location.cityAndDistrict else it
                                },
                                onValueChanged = {
                                    if (it != location.cityAndDistrict && it != location.customName) {
                                        customName.value = it
                                        hasChangedPreferences.value = true
                                    } else if ((it == location.cityAndDistrict || it.isEmpty()) &&
                                        !location.customName.isNullOrEmpty()
                                    ) {
                                        customName.value = ""
                                        hasChangedPreferences.value = true
                                    }
                                }
                            )
                            SectionFooter()
                        }

                        sourcesWithPreferencesScreen.forEach { preferenceSource ->
                            SectionHeader(title = preferenceSource.name)
                            preferenceSource.PerLocationPreferences(
                                context = activity,
                                location = location,
                                features = persistentListOf() // TODO
                            ) {
                                val newParameters = location.parameters.toMutableMap()
                                newParameters[preferenceSource.id] = buildMap {
                                    if (newParameters.getOrElse(preferenceSource.id) { null } != null) {
                                        putAll(newParameters[preferenceSource.id]!!)
                                    }
                                    putAll(it)
                                }
                                dialogAdditionalLocationPreferencesOpenState.value = false
                                dialogWeatherSourcesOpenState.value = false
                                onClose(
                                    location.copy(
                                        parameters = newParameters,
                                        // TODO: Will trigger a full refresh which we should avoid
                                        // if we only change a secondary weather source
                                        weather = location.weather?.let { weather ->
                                            weather.copy(
                                                base = weather.base.copy(
                                                    refreshTime = null,
                                                    forecastUpdateTime = null,
                                                    currentUpdateTime = null,
                                                    airQualityUpdateTime = null,
                                                    pollenUpdateTime = null,
                                                    minutelyUpdateTime = null,
                                                    alertsUpdateTime = null,
                                                    normalsUpdateTime = null
                                                )
                                            )
                                        }
                                    )
                                )
                            }
                            SectionFooter()
                        }
                    }
                },
                onDismissRequest = {
                    dialogAdditionalLocationPreferencesOpenState.value = false
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (hasChangedPreferences.value) {
                                dialogAdditionalLocationPreferencesOpenState.value = false
                                dialogWeatherSourcesOpenState.value = false
                                onClose(location.copy(customName = customName.value))
                            } else {
                                dialogAdditionalLocationPreferencesOpenState.value = false
                            }
                        }
                    ) {
                        Text(
                            text = stringResource(R.string.action_close),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            )
        }
    }
}

/**
 * In the filter condition, we always take the current source, even if no longer compatible
 * That way, we can show it later as "unavailable" if no longer compatible instead of not having it in the list
 */
internal fun getCompatibleSources(
    sourceManager: SourceManager,
    context: Context,
    location: Location,
    selectedSource: String,
    feature: SourceFeature,
): ImmutableMap<Int, ImmutableList<SelectableSource>> {
    val groupComparator = Comparator<Int> { va1, va2 ->
        if (va1 == R.string.weather_source_recommended && va2 == R.string.weather_source_recommended) {
            0
        } else if (va1 == R.string.weather_source_recommended) {
            -1
        } else if (va2 == R.string.weather_source_recommended) {
            1
        } else if (va1 == SourceContinent.WORLDWIDE.resourceName && va2 == SourceContinent.WORLDWIDE.resourceName) {
            0
        } else if (va1 == SourceContinent.WORLDWIDE.resourceName) {
            -1
        } else if (va2 == SourceContinent.WORLDWIDE.resourceName) {
            1
        } else {
            Collator.getInstance(context.currentLocale)
                .compare(
                    context.getString(va1),
                    context.getString(va2)
                )
        }
    }

    return sourceManager.getSupportedFeatureSources(feature, location, selectedSource)
        .groupBy { it.getGroup(location, feature) }
        .toSortedMap(groupComparator)
        .mapValues { m ->
            m.value
                .let { sources ->
                    // Sort recommended sources by priority, rather than name
                    if (m.key == R.string.weather_source_recommended && feature != SourceFeature.REVERSE_GEOCODING) {
                        sources.sortedByDescending {
                            (it as WeatherSource).getFeaturePriorityForLocation(location, feature)
                        }
                    } else {
                        sources
                    }
                }
                .map {
                    SelectableSource(
                        it.id,
                        it.getName(context, feature, location),
                        it !is RemovedSource &&
                            (it !is ConfigurableSource || it.isConfigured) &&
                            (BuildConfig.FLAVOR != "freenet" || it !is NonFreeNetSource) &&
                            it.isFeatureSupportedForLocation(location, feature),
                        if (it is HttpSource) it.privacyPolicyUrl else null
                    )
                }
                .toImmutableList()
        }.toImmutableMap()
}

@Composable
fun SecondarySourcesPreference(
    sourceManager: SourceManager,
    location: Location,
    onClose: ((location: Location?) -> Unit),
    modifier: Modifier = Modifier,
    locationExists: ((location: Location) -> Boolean)? = null,
    // shiroikuma fork: "hourly" or "daily" opens that picker at once, as a card's "Add a source" does
    openPicker: String? = null,
) {
    val context = LocalContext.current

    val dialogLinkOpenState = remember { mutableStateOf(false) }
    val hasChangedReverseGeocodingSource = remember { mutableStateOf(false) }
    val hasChangedASource = remember { mutableStateOf(false) }
    // shiroikuma fork: forecast takes several sources, drawn stacked in this order, and the hourly
    // and daily charts choose theirs independently. The first HOURLY source is the location's
    // identity source, so that list drives the duplicate check below; the daily one is free.
    val notes = remember(location) { sourceNotes(context, sourceManager, location) }
    val forecastSources = remember { mutableStateOf(location.orderedHourlyForecastSources) }
    val dailyForecastSources = remember { mutableStateOf(location.orderedDailyForecastSources) }
    val isLocationDuplicate = remember { mutableStateOf(false) }
    val currentSource = remember { mutableStateOf(location.currentSource ?: "") }
    val airQualitySource = remember { mutableStateOf(location.airQualitySource ?: "") }
    val pollenSource = remember { mutableStateOf(location.pollenSource ?: "") }
    val minutelySource = remember { mutableStateOf(location.minutelySource ?: "") }
    val alertSource = remember { mutableStateOf(location.alertSource ?: "") }
    val normalsSource = remember { mutableStateOf(location.normalsSource ?: "") }
    val reverseGeocodingSource = remember { mutableStateOf(location.reverseGeocodingSource ?: "") }

    val compatibleForecastSources = getCompatibleSources(
        sourceManager,
        context,
        location,
        forecastSources.value.first(),
        SourceFeature.FORECAST
    )

    val compatibleCurrentSources = getCompatibleSources(
        sourceManager,
        context,
        location,
        currentSource.value,
        SourceFeature.CURRENT
    )
    val compatibleAirQualitySources = getCompatibleSources(
        sourceManager,
        context,
        location,
        airQualitySource.value,
        SourceFeature.AIR_QUALITY
    )
    val compatiblePollenSources = getCompatibleSources(
        sourceManager,
        context,
        location,
        pollenSource.value,
        SourceFeature.POLLEN
    )
    val compatibleMinutelySources = getCompatibleSources(
        sourceManager,
        context,
        location,
        minutelySource.value,
        SourceFeature.MINUTELY
    )
    val compatibleAlertSources = getCompatibleSources(
        sourceManager,
        context,
        location,
        alertSource.value,
        SourceFeature.ALERT
    )
    val compatibleNormalsSources = getCompatibleSources(
        sourceManager,
        context,
        location,
        normalsSource.value,
        SourceFeature.NORMALS
    )

    val compatibleReverseGeocodingSources = if (location.isCurrentPosition || location.needsGeocodeRefresh) {
        getCompatibleSources(
            sourceManager,
            context,
            location,
            reverseGeocodingSource.value,
            SourceFeature.REVERSE_GEOCODING
        )
    } else {
        emptyMap()
    }

    AlertDialogNoPadding(
        modifier = modifier,
        onDismissRequest = {
            onClose(null)
        },
        title = {
            HouseHeading(
                stringResource(R.string.settings_weather_sources),
                R.drawable.tenki_ic_public,
                HouseColors.heavyBlue,
                size = 20
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
            ) {
                if (BuildConfig.FLAVOR == "freenet") {
                    Material3ExpressiveCardListItem(
                        surface = MaterialTheme.colorScheme.secondaryContainer,
                        onSurface = MaterialTheme.colorScheme.onSecondaryContainer,
                        isFirst = true,
                        isLast = true,
                        modifier = Modifier.padding(horizontal = dimensionResource(R.dimen.small_margin))
                    ) {
                        Column(
                            modifier = Modifier.padding(
                                top = dimensionResource(R.dimen.normal_margin),
                                start = dimensionResource(R.dimen.normal_margin),
                                end = dimensionResource(R.dimen.normal_margin)
                            )
                        ) {
                            Text(
                                text = stringResource(R.string.settings_weather_source_freenet_disclaimer),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (BuildConfig.INSTALL_INSTRUCTIONS_LINK.startsWith("https://") &&
                                (
                                    !BuildConfig.INSTALL_INSTRUCTIONS_LINK.contains("breezy", ignoreCase = true) ||
                                        BreezyWeather.instance.isSignedByBreezy ||
                                        BreezyWeather.instance.debugMode
                                    )
                            ) {
                                TextButton(
                                    modifier = Modifier.align(Alignment.CenterHorizontally),
                                    onClick = {
                                        dialogLinkOpenState.value = true
                                    }
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_learn_more)
                                    )
                                }
                            }
                        }
                    }
                }
                if (location.isCurrentPosition && !location.isUsable) {
                    if (BuildConfig.FLAVOR == "freenet") {
                        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.small_margin)))
                    }
                    Material3ExpressiveCardListItem(
                        surface = MaterialTheme.colorScheme.secondaryContainer,
                        onSurface = MaterialTheme.colorScheme.onSecondaryContainer,
                        isFirst = true,
                        isLast = true,
                        modifier = Modifier.padding(horizontal = dimensionResource(R.dimen.small_margin))
                    ) {
                        Text(
                            text = stringResource(R.string.settings_weather_source_current_position_disclaimer),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(dimensionResource(R.dimen.normal_margin))
                        )
                    }
                }
                // shiroikuma fork: several forecast sources, arranged, and the two sets of charts
                // pick theirs separately — a source worth stacking hour by hour is not always one
                // you want deciding the week. A selected source that is no longer compatible is not
                // injected into the list here the way the single-source rows do it — the dialog
                // names it "(unavailable)" in its ordered section, where it can be removed.
                MultiSourceViewWithContinents(
                    title = stringResource(R.string.hourly_forecast),
                    look = featureLook(SourceFeature.FORECAST),
                    note = notes,
                    initiallyOpen = openPicker == "hourly",
                    selectedKeys = forecastSources.value.toImmutableList(),
                    sourceList = compatibleForecastSources
                ) { sources ->
                    if (sources.isNotEmpty()) {
                        if (locationExists != null) {
                            isLocationDuplicate.value = sources.first() != location.forecastSource &&
                                locationExists(location.copy(forecastSource = sources.first()))
                        }
                        forecastSources.value = sources
                        hasChangedASource.value = true
                    }
                }
                if (isLocationDuplicate.value) {
                    Text(
                        text = stringResource(R.string.location_message_already_exists),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = dimensionResource(R.dimen.normal_margin))
                    )
                }
                // The identity source is guaranteed a place in the hourly list, so this one carries
                // no such obligation and may leave it out entirely.
                MultiSourceViewWithContinents(
                    title = stringResource(R.string.daily_forecast),
                    look = featureLook(SourceFeature.FORECAST, daily = true),
                    note = notes,
                    initiallyOpen = openPicker == "daily",
                    selectedKeys = dailyForecastSources.value.toImmutableList(),
                    sourceList = compatibleForecastSources
                ) { sources ->
                    if (sources.isNotEmpty()) {
                        dailyForecastSources.value = sources
                        hasChangedASource.value = true
                    }
                }
                SourceViewWithContinents(
                    title = stringResource(SourceFeature.CURRENT.resourceName),
                    look = featureLook(SourceFeature.CURRENT),
                    note = notes,
                    selectedKey = currentSource.value,
                    sourceList = buildMap {
                        put(
                            null,
                            buildList {
                                if (currentSource.value.isNotEmpty() &&
                                    !compatibleCurrentSources.values.any { l ->
                                        l.any { it.id == currentSource.value }
                                    }
                                ) {
                                    add(
                                        SelectableSource(
                                            currentSource.value,
                                            stringResource(
                                                R.string.settings_weather_source_unavailable,
                                                currentSource.value
                                            ),
                                            false,
                                            null
                                        )
                                    )
                                }
                                add(
                                    SelectableSource(
                                        "",
                                        stringResource(R.string.forecast),
                                        true,
                                        null
                                    )
                                )
                            }.toImmutableList()
                        )
                        putAll(compatibleCurrentSources)
                    }.toImmutableMap(),
                    withState = false
                ) { sourceId ->
                    currentSource.value = sourceId
                    hasChangedASource.value = true
                }
                SourceViewWithContinents(
                    title = stringResource(SourceFeature.AIR_QUALITY.resourceName),
                    look = featureLook(SourceFeature.AIR_QUALITY),
                    note = notes,
                    selectedKey = airQualitySource.value,
                    sourceList = buildMap {
                        put(
                            null,
                            buildList {
                                if (airQualitySource.value.isNotEmpty() &&
                                    !compatibleAirQualitySources.values.any { l ->
                                        l.any { it.id == airQualitySource.value }
                                    }
                                ) {
                                    add(
                                        SelectableSource(
                                            airQualitySource.value,
                                            stringResource(
                                                R.string.settings_weather_source_unavailable,
                                                airQualitySource.value
                                            ),
                                            false,
                                            null
                                        )
                                    )
                                }
                                add(
                                    SelectableSource(
                                        "",
                                        stringResource(R.string.settings_weather_source_none),
                                        true,
                                        null
                                    )
                                )
                            }.toImmutableList()
                        )
                        putAll(compatibleAirQualitySources)
                    }.toImmutableMap(),
                    withState = false
                ) { sourceId ->
                    airQualitySource.value = sourceId
                    hasChangedASource.value = true
                }
                SourceViewWithContinents(
                    title = stringResource(SourceFeature.POLLEN.resourceName),
                    look = featureLook(SourceFeature.POLLEN),
                    note = notes,
                    selectedKey = pollenSource.value,
                    sourceList = buildMap {
                        put(
                            null,
                            buildList {
                                if (pollenSource.value.isNotEmpty() &&
                                    !compatiblePollenSources.values.any { l ->
                                        l.any { it.id == pollenSource.value }
                                    }
                                ) {
                                    add(
                                        SelectableSource(
                                            pollenSource.value,
                                            stringResource(
                                                R.string.settings_weather_source_unavailable,
                                                pollenSource.value
                                            ),
                                            false,
                                            null
                                        )
                                    )
                                }
                                add(
                                    SelectableSource(
                                        "",
                                        stringResource(R.string.settings_weather_source_none),
                                        true,
                                        null
                                    )
                                )
                            }.toImmutableList()
                        )
                        putAll(compatiblePollenSources)
                    }.toImmutableMap(),
                    withState = false
                ) { sourceId ->
                    pollenSource.value = sourceId
                    hasChangedASource.value = true
                }
                SourceViewWithContinents(
                    title = stringResource(SourceFeature.MINUTELY.resourceName),
                    look = featureLook(SourceFeature.MINUTELY),
                    note = notes,
                    selectedKey = minutelySource.value,
                    sourceList = buildMap {
                        put(
                            null,
                            buildList {
                                if (minutelySource.value.isNotEmpty() &&
                                    !compatibleMinutelySources.values.any { l ->
                                        l.any { it.id == minutelySource.value }
                                    }
                                ) {
                                    add(
                                        SelectableSource(
                                            minutelySource.value,
                                            stringResource(
                                                R.string.settings_weather_source_unavailable,
                                                minutelySource.value
                                            ),
                                            false,
                                            null
                                        )
                                    )
                                }
                                add(
                                    SelectableSource(
                                        "",
                                        stringResource(R.string.settings_weather_source_none),
                                        true,
                                        null
                                    )
                                )
                            }.toImmutableList()
                        )
                        putAll(compatibleMinutelySources)
                    }.toImmutableMap(),
                    withState = false
                ) { sourceId ->
                    minutelySource.value = sourceId
                    hasChangedASource.value = true
                }
                SourceViewWithContinents(
                    title = stringResource(SourceFeature.ALERT.resourceName),
                    look = featureLook(SourceFeature.ALERT),
                    note = notes,
                    selectedKey = alertSource.value,
                    sourceList = buildMap {
                        put(
                            null,
                            buildList {
                                if (alertSource.value.isNotEmpty() &&
                                    !compatibleAlertSources.values.any { l ->
                                        l.any { it.id == alertSource.value }
                                    }
                                ) {
                                    add(
                                        SelectableSource(
                                            alertSource.value,
                                            stringResource(
                                                R.string.settings_weather_source_unavailable,
                                                alertSource.value
                                            ),
                                            false,
                                            null
                                        )
                                    )
                                }
                                add(
                                    SelectableSource(
                                        "",
                                        stringResource(R.string.settings_weather_source_none),
                                        true,
                                        null
                                    )
                                )
                            }.toImmutableList()
                        )
                        putAll(compatibleAlertSources)
                    }.toImmutableMap(),
                    withState = false
                ) { sourceId ->
                    alertSource.value = sourceId
                    hasChangedASource.value = true
                }
                SourceViewWithContinents(
                    title = stringResource(SourceFeature.NORMALS.resourceName),
                    look = featureLook(SourceFeature.NORMALS),
                    note = notes,
                    selectedKey = normalsSource.value,
                    sourceList = buildMap {
                        put(
                            null,
                            buildList {
                                if (normalsSource.value.isNotEmpty() &&
                                    !compatibleNormalsSources.values.any { l ->
                                        l.any { it.id == normalsSource.value }
                                    }
                                ) {
                                    add(
                                        SelectableSource(
                                            normalsSource.value,
                                            stringResource(
                                                R.string.settings_weather_source_unavailable,
                                                normalsSource.value
                                            ),
                                            false,
                                            null
                                        )
                                    )
                                }
                                add(
                                    SelectableSource(
                                        "",
                                        stringResource(R.string.settings_weather_source_none),
                                        true,
                                        null
                                    )
                                )
                            }.toImmutableList()
                        )
                        putAll(compatibleNormalsSources)
                    }.toImmutableMap(),
                    withState = false
                ) { sourceId ->
                    normalsSource.value = sourceId
                    hasChangedASource.value = true
                }
                if (location.isCurrentPosition || location.needsGeocodeRefresh) {
                    SourceViewWithContinents(
                        title = stringResource(SourceFeature.REVERSE_GEOCODING.resourceName),
                        look = featureLook(SourceFeature.REVERSE_GEOCODING),
                        note = notes,
                        selectedKey = reverseGeocodingSource.value,
                        sourceList = buildMap {
                            put(
                                null,
                                buildList {
                                    if (reverseGeocodingSource.value.isNotEmpty() &&
                                        !compatibleReverseGeocodingSources.values.any { l ->
                                            l.any { it.id == reverseGeocodingSource.value }
                                        }
                                    ) {
                                        add(
                                            SelectableSource(
                                                reverseGeocodingSource.value,
                                                stringResource(
                                                    R.string.settings_weather_source_unavailable,
                                                    reverseGeocodingSource.value
                                                ),
                                                false,
                                                null
                                            )
                                        )
                                    }
                                    add(
                                        SelectableSource(
                                            "",
                                            stringResource(R.string.settings_weather_source_none),
                                            true,
                                            null
                                        )
                                    )
                                }.toImmutableList()
                            )
                            putAll(compatibleReverseGeocodingSources)
                        }.toImmutableMap(),
                        withState = false
                    ) { sourceId ->
                        reverseGeocodingSource.value = sourceId
                        hasChangedReverseGeocodingSource.value = true
                    }
                }
            }
        },
        confirmButton = {
            HousePill(
                label = stringResource(R.string.action_save),
                main = true,
                color = if (!isLocationDuplicate.value) {
                    androidx.compose.ui.graphics.Color(org.breezyweather.tenki.LocalTenkiUi.current.accentColor)
                } else {
                    HouseColors.off
                },
                onClick = {
                    if (isLocationDuplicate.value) return@HousePill
                    if (hasChangedReverseGeocodingSource.value || hasChangedASource.value) {
                        val newLocation = location.copy(
                            // Reset cityId as they differ from one reverse geocoding source to another
                            cityId = if (hasChangedReverseGeocodingSource.value) "" else location.cityId,
                            forecastSource = forecastSources.value.first(),
                            forecastSources = forecastSources.value,
                            dailyForecastSources = dailyForecastSources.value,
                            currentSource = currentSource.value,
                            airQualitySource = airQualitySource.value,
                            pollenSource = pollenSource.value,
                            minutelySource = minutelySource.value,
                            alertSource = alertSource.value,
                            normalsSource = normalsSource.value,
                            reverseGeocodingSource = reverseGeocodingSource.value,
                            needsGeocodeRefresh = (!location.isCurrentPosition && location.needsGeocodeRefresh) ||
                                (hasChangedReverseGeocodingSource.value && location.isCurrentPosition),
                            // TODO: Will trigger a full refresh which we should avoid
                            // if we only change a secondary weather source
                            weather = location.weather?.let { weather ->
                                weather.copy(
                                    base = weather.base.copy(
                                        refreshTime = null,
                                        forecastUpdateTime = null,
                                        currentUpdateTime = null,
                                        airQualityUpdateTime = null,
                                        pollenUpdateTime = null,
                                        minutelyUpdateTime = null,
                                        alertsUpdateTime = null,
                                        normalsUpdateTime = null
                                    )
                                )
                            }
                        )
                        onClose(newLocation)
                    } else {
                        onClose(location)
                    }
                }
            )
        },
        dismissButton = {
            HousePill(label = stringResource(android.R.string.cancel), main = false, onClick = { onClose(null) })
        }
    )

    if (dialogLinkOpenState.value) {
        AlertDialogLink(
            onClose = { dialogLinkOpenState.value = false },
            linkToOpen = BuildConfig.INSTALL_INSTRUCTIONS_LINK
        )
    }
}

@Composable
fun SourceView(
    title: String,
    selectedKey: String,
    sourceList: ImmutableList<Triple<String, String, Boolean>>,
    @DrawableRes iconId: Int? = null,
    enabled: Boolean = true,
    card: Boolean = false,
    isFirst: Boolean = false,
    isLast: Boolean = false,
    colors: ListItemColors = ListItemDefaults.colors(),
    withState: Boolean = true,
    onValueChanged: (String) -> Unit,
) {
    // TODO: Reduce redundancy
    if (card) {
        ListPreferenceViewWithCard(
            title = title,
            iconId = iconId,
            selectedKey = selectedKey,
            valueArray = sourceList.map { it.first }.toTypedArray(),
            nameArray = sourceList.map { it.second }.toTypedArray(),
            enableArray = sourceList.map { it.third }.toTypedArray(),
            summary = { _, value ->
                sourceList.firstOrNull { it.first == value }?.second
            },
            onValueChanged = { sourceId ->
                onValueChanged(sourceId)
            },
            enabled = enabled,
            colors = colors,
            isFirst = isFirst,
            isLast = isLast,
            withState = withState
        )
    } else {
        ListPreferenceView(
            title = title,
            iconId = iconId,
            selectedKey = selectedKey,
            valueArray = sourceList.map { it.first }.toTypedArray(),
            nameArray = sourceList.map { it.second }.toTypedArray(),
            enableArray = sourceList.map { it.third }.toTypedArray(),
            summary = { _, value ->
                sourceList.firstOrNull { it.first == value }?.second
            },
            onValueChanged = { sourceId ->
                onValueChanged(sourceId)
            },
            enabled = enabled,
            colors = colors,
            withState = withState
        )
    }
}

/**
 * @param sourceList Key is a @StringRes
 *
 * shiroikuma fork: an explained row in the overview and the house picker (variant 2.3), in place
 * of upstream's list preference and its radio dialog.
 */
@Composable
fun SourceViewWithContinents(
    title: String,
    selectedKey: String,
    sourceList: ImmutableMap<Int?, ImmutableList<SelectableSource>>,
    modifier: Modifier = Modifier,
    @DrawableRes iconId: Int? = null,
    enabled: Boolean = true,
    colors: ListItemColors = ListItemDefaults.colors(
        containerColor = Color.Transparent
    ),
    withState: Boolean = true,
    look: FeatureLook = featureLook(null),
    note: (String, Boolean) -> SourceNote? = { _, _ -> null },
    onValueChanged: (String) -> Unit,
) {
    val context = LocalContext.current
    val open = remember { mutableStateOf(false) }
    val names = sourceList.values.flatten().associate { it.id to it.displayName }
    FeatureRow(
        title = title,
        look = look,
        // An empty key is "None" (or "the forecast's own"): no source counted, its name said instead
        sources = if (selectedKey.isEmpty()) emptyList() else listOf(names[selectedKey] ?: selectedKey),
        emptyText = names[""] ?: "",
        enabled = enabled,
        onClick = { open.value = true }
    )
    if (open.value) {
        TenkiSourcePicker(
            title = title,
            look = look,
            groups = sourceList.entries.associate { (k, v) -> k?.let { context.getString(it) } to v.toList() },
            selected = listOf(selectedKey),
            multi = false,
            note = note,
            nameOf = { names[it] ?: it },
            recommendedHeading = stringResource(R.string.weather_source_recommended),
            onChange = { ids ->
                ids.firstOrNull()?.let { onValueChanged(it) }
                open.value = false
            },
            onClose = { open.value = false }
        )
    }
}

/** What the picker says under each source: what it offers here, or why it cannot be chosen. */
internal fun sourceNotes(
    context: Context,
    sourceManager: SourceManager,
    location: Location,
): (String, Boolean) -> SourceNote? = { id, usable ->
    val source = sourceManager.getSource(id)
    when {
        source is org.breezyweather.common.source.ConfigurableSource && !source.isConfigured ->
            SourceNote(context.getString(R.string.tenki_sources_note_key), SourceNote.Kind.NEEDS_KEY)
        !usable -> SourceNote(context.getString(R.string.tenki_sources_note_not_here), SourceNote.Kind.NOT_HERE)
        source is org.breezyweather.common.source.FeatureSource -> source.supportedFeatures.keys
            .filter { source.isFeatureSupportedForLocation(location, it) }
            .sortedBy { it.ordinal }
            .joinToString(context.getString(R.string.dot_separator)) {
                context.getString(
                    when (it) {
                        SourceFeature.FORECAST -> R.string.tenki_feature_short_forecast
                        SourceFeature.CURRENT -> R.string.tenki_feature_short_current
                        SourceFeature.AIR_QUALITY -> R.string.tenki_feature_short_air
                        SourceFeature.POLLEN -> R.string.tenki_feature_short_pollen
                        SourceFeature.MINUTELY -> R.string.tenki_feature_short_minutely
                        SourceFeature.ALERT -> R.string.tenki_feature_short_alert
                        SourceFeature.NORMALS -> R.string.tenki_feature_short_normals
                        SourceFeature.REVERSE_GEOCODING -> R.string.tenki_feature_short_geocoding
                    }
                )
            }
            .takeIf { it.isNotEmpty() }
            ?.let { SourceNote(it, SourceNote.Kind.USABLE) }
        else -> null
    }
}
