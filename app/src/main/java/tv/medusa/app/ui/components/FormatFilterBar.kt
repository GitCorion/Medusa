package tv.medusa.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import tv.medusa.app.R
import tv.medusa.app.data.local.BUTTON_STYLE_ICONS_ONLY
import tv.medusa.app.data.local.BUTTON_STYLE_TEXT_ONLY
import tv.medusa.app.domain.model.MediaFormatFilter
import tv.medusa.app.ui.theme.TvAccent
import tv.medusa.app.ui.theme.TvChipDefaults
import tv.medusa.app.ui.theme.TvSpacing
import tv.medusa.app.ui.util.handleTouchClick
import tv.medusa.app.ui.theme.TextPrimary

/**
 * Barra universal de filtros de formato (Todo / Películas / Series) con conmutador de vistos.
 * Basada 100% en el estándar canónico [TvChipDefaults]:
 * - Altura: 36dp
 * - Cero bordes en reposo (Anti-slop)
 * - Foco: Borde 1.5dp blanco nítido, escala 1.0f
 * - Tipografía: DM Sans 12sp SemiBold sin font-padding residual
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun FormatFilterBar(
    selected: MediaFormatFilter,
    onSelect: (MediaFormatFilter) -> Unit,
    accentColorKey: String,
    buttonStyleKey: String,
    isMonochrome: Boolean,
    hideWatched: Boolean = false,
    onToggleHideWatched: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = TvSpacing.ScreenSafeHorizontal, vertical = 6.dp),
    modifier: Modifier = Modifier,
    firstFilterFocusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null,
    isPeopleSelected: Boolean = false,
    onSelectPeople: (() -> Unit)? = null
) {
    val focusColor = if (isMonochrome) TextPrimary else TvAccent.getColor(accentColorKey)
    val focusContent = if (isMonochrome) tv.medusa.app.ui.theme.TvPalette.FocusInk else TvAccent.getFocusedContentColor(accentColorKey)

    val showIcons = buttonStyleKey != BUTTON_STYLE_TEXT_ONLY
    val showText = buttonStyleKey != BUTTON_STYLE_ICONS_ONLY

    // Single source of truth for format filter chips.
    // Add, remove, or reorder a filter ONCE here and all 4 themes stay in sync.
    val specs = buildList {
        if (onToggleHideWatched != null) {
            add(
                FormatFilterSpec(
                    key = "hide_watched",
                    label = stringResource(R.string.filter_hide_watched),
                    icon = if (hideWatched) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    isSelected = hideWatched,
                    isFirst = firstFilterFocusRequester != null,
                    isSwitch = true,
                    onClick = onToggleHideWatched
                )
            )
        }
        MediaFormatFilter.entries.forEach { format ->
            add(
                FormatFilterSpec(
                    key = format,
                    label = when (format) {
                        MediaFormatFilter.ALL -> stringResource(R.string.format_all)
                        MediaFormatFilter.MOVIES -> stringResource(R.string.format_movies)
                        MediaFormatFilter.SERIES -> stringResource(R.string.format_series)
                    },
                    icon = when (format) {
                        MediaFormatFilter.ALL -> Icons.Rounded.Apps
                        MediaFormatFilter.MOVIES -> Icons.Rounded.Movie
                        MediaFormatFilter.SERIES -> Icons.Rounded.Tv
                    },
                    isSelected = !isPeopleSelected && selected == format,
                    isFirst = firstFilterFocusRequester != null && onToggleHideWatched == null && format == MediaFormatFilter.ALL,
                    isSwitch = false,
                    onClick = { onSelect(format) }
                )
            )
        }
        if (onSelectPeople != null) {
            add(
                FormatFilterSpec(
                    key = "people",
                    label = stringResource(R.string.format_people),
                    icon = Icons.Rounded.Person,
                    isSelected = isPeopleSelected,
                    isFirst = false,
                    isSwitch = false,
                    onClick = onSelectPeople
                )
            )
        }
    }

    if (!tv.medusa.app.ui.theme.LocalIsAquaTheme.current) {
        // Exact classic row from deb439b
        Row(
            modifier = modifier.padding(contentPadding),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.Start),
            verticalAlignment = Alignment.CenterVertically
        ) {
            specs.forEach { spec ->
                Surface(
                    onClick = spec.onClick,
                    shape = ClickableSurfaceDefaults.shape(shape = TvChipDefaults.Shape),
                    scale = TvChipDefaults.scale(),
                    colors = TvChipDefaults.colors(
                        isSelected = spec.isSelected,
                        isMonochrome = isMonochrome,
                        focusColor = focusColor,
                        focusContent = focusContent
                    ),
                    border = TvChipDefaults.border(),
                    modifier = Modifier
                        .then(if (spec.isFirst && firstFilterFocusRequester != null) Modifier.focusRequester(firstFilterFocusRequester) else Modifier)
                        .then(if (upFocusRequester != null) Modifier.focusProperties { up = upFocusRequester } else Modifier)
                        .handleTouchClick { spec.onClick() }
                        .semantics {
                            if (spec.isSwitch) {
                                role = Role.Switch
                                toggleableState = ToggleableState(spec.isSelected)
                            } else {
                                role = Role.Tab
                                this.selected = spec.isSelected
                            }
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .height(TvChipDefaults.Height)
                            .padding(horizontal = if (!showText) 12.dp else TvChipDefaults.HorizontalPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            FormatFilterItemContent(
                                spec = spec,
                                showIcons = showIcons,
                                showText = showText,
                                isFocused = false,
                                tint = null
                            )
                        }
                    }
                }
            }
        }
        return
    }

    val effectiveShowIcons = if (!showIcons && !showText) true else showIcons
    val iconOnly = effectiveShowIcons && !showText

    Box(modifier = modifier.padding(contentPadding)) {
        LiquidLensBar(
            contentPadding = PaddingValues(4.dp),
            horizontalSpacing = 3.dp,
            lensFollowsActive = true
        ) {
            specs.forEach { spec ->
                LiquidLensItem(
                    key = spec.key,
                    isActive = spec.isSelected,
                    activeColor = focusColor,
                    height = TvChipDefaults.Height,
                    width = if (iconOnly) 40.dp else null,
                    contentPadding = if (iconOnly) PaddingValues(0.dp) else PaddingValues(horizontal = TvChipDefaults.HorizontalPadding),
                    modifier = Modifier
                        .then(if (spec.isFirst && firstFilterFocusRequester != null) Modifier.focusRequester(firstFilterFocusRequester) else Modifier)
                        .then(if (upFocusRequester != null) Modifier.focusProperties { up = upFocusRequester } else Modifier)
                        .handleTouchClick { spec.onClick() }
                        .semantics {
                            if (spec.isSwitch) {
                                role = Role.Switch
                                toggleableState = ToggleableState(spec.isSelected)
                            } else {
                                role = Role.Tab
                                this.selected = spec.isSelected
                            }
                        },
                    onClick = spec.onClick
                ) { tint, focused ->
                    FormatFilterItemContent(
                        spec = spec,
                        showIcons = effectiveShowIcons,
                        showText = showText,
                        isFocused = focused,
                        tint = tint
                    )
                }
            }
        }
    }
}

private data class FormatFilterSpec(
    val key: Any,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val isSelected: Boolean,
    val isFirst: Boolean,
    val isSwitch: Boolean,
    val onClick: () -> Unit
)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun FormatFilterItemContent(
    spec: FormatFilterSpec,
    showIcons: Boolean,
    showText: Boolean,
    isFocused: Boolean,
    tint: Color?
) {
    if (showIcons) {
        if (tint != null) {
            Icon(
                imageVector = spec.icon,
                contentDescription = spec.label,
                tint = tint,
                modifier = Modifier.size(TvChipDefaults.IconSize)
            )
        } else {
            Icon(
                imageVector = spec.icon,
                contentDescription = spec.label,
                modifier = Modifier.size(TvChipDefaults.IconSize)
            )
        }
    }
    if (showText) {
        if (showIcons) Spacer(modifier = Modifier.width(TvChipDefaults.IconSpacing))
        Text(
            text = spec.label,
            color = tint ?: Color.Unspecified,
            style = TvChipDefaults.textStyle,
            fontWeight = if (spec.isSelected || isFocused) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}
