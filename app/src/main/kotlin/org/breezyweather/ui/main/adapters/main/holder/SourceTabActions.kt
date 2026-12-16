/*
 * This file is part of 白い熊 天気, a fork of Breezy Weather.
 *
 * It is free software: you can redistribute it and/or modify it under the terms of the GNU Lesser
 * General Public License as published by the Free Software Foundation, version 3 of the License.
 */

package org.breezyweather.ui.main.adapters.main.holder

import breezyweather.domain.location.model.Location
import org.breezyweather.R
import org.breezyweather.common.activities.BreezyActivity
import org.breezyweather.common.utils.helpers.SnackbarHelper
import org.breezyweather.tenki.TenkiPillMenu
import org.breezyweather.ui.main.MainActivity

/**
 * shiroikuma fork: what the source tabs of the hourly and daily cards do when held — carried to
 * another place they rearrange the location's sources for that card, held still they offer to
 * remove the source or to add another.
 *
 * The hourly list carries the location's main source, which names the location and feeds the
 * header: it stays first, and it is not removed here. Changing it is the sources dialog's job,
 * since it means a refresh.
 */
internal object SourceTabActions {

    private val GREEN get() = org.breezyweather.tenki.TenkiRole.ICON_ADD.current()

    class Actions(
        val onReorder: (List<String>) -> Boolean,
        val menu: (SourceViewMode.Source) -> List<TenkiPillMenu.Item>,
        val onNew: () -> Unit,
    )

    fun forecast(activity: BreezyActivity, location: Location, daily: Boolean): Actions? {
        val main = activity as? MainActivity ?: return null
        val id = location.formattedId
        val current = if (daily) location.orderedDailyForecastSources else location.orderedHourlyForecastSources

        fun save(sources: List<String>) = main.tenkiChangeSources(id) {
            if (daily) it.copy(dailyForecastSources = sources) else it.copy(forecastSources = sources)
        }

        val add = { main.tenkiOpenSourcePicker(id, if (daily) "daily" else "hourly") }
        return Actions(
            onNew = add,
            onReorder = { order ->
                if (!daily && order.firstOrNull() != location.forecastSource) {
                    SnackbarHelper.showSnackbar(activity.getString(R.string.tenki_sources_main_stays_first))
                    false
                } else {
                    save(order)
                    true
                }
            },
            menu = { source ->
                buildList {
                    val isMain = !daily && source.id == location.forecastSource
                    if (current.size > 1 && !isMain) {
                        add(
                            TenkiPillMenu.Item(
                                label = activity.getString(R.string.tenki_sources_remove),
                                icon = R.drawable.tenki_ic_delete,
                                destructive = true
                            ) { save(current - source.id) }
                        )
                    }
                    add(
                        TenkiPillMenu.Item(
                            label = activity.getString(R.string.tenki_sources_add),
                            icon = R.drawable.tenki_ic_add,
                            iconColor = GREEN,
                            opensSomething = true
                        ) { add() }
                    )
                }
            }
        )
    }
}
