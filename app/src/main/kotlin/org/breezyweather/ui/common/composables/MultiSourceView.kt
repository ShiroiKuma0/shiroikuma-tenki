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

import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import org.breezyweather.R
import org.breezyweather.domain.source.SelectableSource

/**
 * shiroikuma fork: pick SEVERAL sources for one feature and arrange the order they are drawn in.
 *
 * The single-source counterpart is [SourceViewWithContinents], which this deliberately mirrors —
 * same grouped list, same SelectableSource(id, name, isAvailable) shape — so the two rows read as one family
 * in the "Weather sources" dialog. The difference is the ordered section on top: the list is the
 * order the charts get stacked in on the main view, first one being the location's main source.
 *
 * @param sourceList key is a @StringRes group heading, exactly as [getCompatibleSources] returns it
 * @param onValuesChanged never called with an empty list — a feature always keeps one source
 */
@Composable
fun MultiSourceViewWithContinents(
    title: String,
    selectedKeys: ImmutableList<String>,
    sourceList: ImmutableMap<Int, ImmutableList<SelectableSource>>>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ListItemColors = ListItemDefaults.colors(containerColor = Color.Transparent),
    initiallyOpen: Boolean = false,
    look: FeatureLook = featureLook(null),
    note: (String, Boolean) -> SourceNote? = { _, _ -> null },
    onValuesChanged: (List<String>) -> Unit,
) {
    val context = LocalContext.current
    val dialogOpenState = remember { mutableStateOf(initiallyOpen) }

    // Every source we know a name for, so a selected-but-no-longer-compatible one still reads
    // as its name rather than its bare id.
    val namesById = sourceList.values.flatten().associate { it.id to it.displayName }
    val nameOf: (String) -> String = { id ->
        namesById[id] ?: context.getString(R.string.settings_weather_source_unavailable, id)
    }

    // shiroikuma fork: an explained row in the overview, and the house picker (variant 2.3)
    FeatureRow(
        title = title,
        look = look,
        sources = selectedKeys.map { nameOf(it) },
        emptyText = "",
        enabled = enabled,
        onClick = { dialogOpenState.value = true }
    )

    if (dialogOpenState.value) {
        val recommended = stringResource(R.string.weather_source_recommended)
        TenkiSourcePicker(
            title = title,
            look = look,
            groups = sourceList.entries.associate { (k, v) -> context.getString(k) as String? to v.toList() },
            selected = selectedKeys,
            multi = true,
            note = note,
            nameOf = nameOf,
            recommendedHeading = recommended,
            onChange = { if (it.isNotEmpty()) onValuesChanged(it) },
            onClose = { dialogOpenState.value = false }
        )
    }
}
