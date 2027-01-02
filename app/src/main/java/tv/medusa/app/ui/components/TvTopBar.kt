package tv.medusa.app.ui.components

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import tv.medusa.app.data.remote.update.AppUpdateManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowCircleUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tv.medusa.app.ui.theme.AmberCinema
import tv.medusa.app.ui.theme.DmSansFamily
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import tv.medusa.app.ui.util.handleTouchClick
import tv.medusa.app.R
import tv.medusa.app.data.local.BUTTON_STYLE_ICONS_ONLY
import tv.medusa.app.data.local.BUTTON_STYLE_TEXT_ONLY
import tv.medusa.app.data.repository.SyncProgress
import tv.medusa.app.ui.theme.TvAccent
import tv.medusa.app.ui.theme.TvSpacing
import tv.medusa.app.ui.theme.TextPrimary

enum class TvNavTab {
    HOME,
    MEDUSA,
    FAVORITES,
    SEARCH,
    SETTINGS,
    NONE
}

/**
 * Cabecera de navegación universal para Android TV.
 * Mantiene la persistencia del logotipo de Medusa y los accesos rápidos
 * (Inicio, Medusa, Favoritos, Buscar, Ajustes) en todas las pantallas principales.
 */
@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun TvTopBar(
    selectedTab: TvNavTab,
    onNavigateHome: () -> Unit,
    onOpenMedusa: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    accentColorKey: String,
    buttonStyleKey: String,
    isMonochrome: Boolean,
    modifier: Modifier = Modifier,
    syncProgress: SyncProgress? = null,
    localMediaCount: Int = 0,
    unreadRecommendationsCount: Int = 0,
    homeFocusRequester: FocusRequester? = null,
    medusaFocusRequester: FocusRequester? = null,
    favoritesFocusRequester: FocusRequester? = null,
    searchFocusRequester: FocusRequester? = null,
    settingsFocusRequester: FocusRequester? = null,
    onDownFromMedusa: (() -> Unit)? = null,
    onDownNav: (() -> Unit)? = null
) {
    val focusColor = if (isMonochrome) TextPrimary else TvAccent.getColor(accentColorKey)
    val focusContent = if (isMonochrome) tv.medusa.app.ui.theme.TvPalette.FocusInk else TvAccent.getFocusedContentColor(accentColorKey)
    val showTopIcons = buttonStyleKey != BUTTON_STYLE_TEXT_ONLY
    val showTopText = buttonStyleKey != BUTTON_STYLE_ICONS_ONLY
    val autoUpdateInfo by AppUpdateManager.updateInfo.collectAsStateWithLifecycle()
    val hasAvailableUpdate = autoUpdateInfo?.hasUpdate == true

    val navDownModifier = if (onDownNav != null) {
        Modifier.onPreviewKeyEvent { keyEvent ->
            if (keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.DirectionDown) {
                onDownNav()
                true
            } else false
        }
    } else Modifier

    Row(
        modifier = modifier
            .statusBarsPadding()
            .fillMaxWidth()
            .height(76.dp)
            .padding(horizontal = TvSpacing.ScreenSafeHorizontal),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Sección izquierda: Logo Medusa (cristal-agua adaptativo al tema activo)
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            MedusaHeaderLogo(
                contentDescription = stringResource(R.string.app_name),
                isMonochrome = isMonochrome,
                accentColorKey = accentColorKey,
                modifier = Modifier.height(52.dp)
            )
        }

        // Sección central: Estado de sincronización / alertas del sistema
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(horizontal = 16.dp)
        ) {
            if (syncProgress != null && syncProgress.isSyncing) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .background(if (isMonochrome) tv.medusa.app.ui.theme.TvPalette.GlassRaised else focusColor.copy(alpha = 0.20f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    CircularProgressIndicator(
                        color = if (isMonochrome) TextPrimary else focusColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(13.dp)
                    )
                }
            } else if (syncProgress != null && syncProgress.isError && syncProgress.message.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .widthIn(max = 260.dp)
                        .background(Color(0x30EF4444), RoundedCornerShape(16.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = Color(0xFFFCA5A5),
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = syncProgress.message,
                        color = Color(0xFFFEE2E2),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            } else if (unreadRecommendationsCount > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .widthIn(max = 260.dp)
                        .background(
                            if (isMonochrome) tv.medusa.app.ui.theme.TvPalette.GlassRaised else AmberCinema.copy(alpha = 0.18f),
                            RoundedCornerShape(16.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = if (isMonochrome) TextPrimary else AmberCinema,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (unreadRecommendationsCount == 1) {
                            stringResource(R.string.recommendation_topbar_single)
                        } else {
                            stringResource(R.string.recommendation_topbar_plural, unreadRecommendationsCount)
                        },
                        color = TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
        }

        // Single source of truth for top-bar navigation tabs.
        // Add, remove, or reorder a tab ONCE here and all 4 themes stay in sync.
        val tabs = listOf(
            TopBarTabSpec(
                tab = TvNavTab.HOME,
                label = stringResource(R.string.nav_home),
                icon = Icons.Rounded.Home,
                onClick = onNavigateHome,
                focusRequester = homeFocusRequester
            ),
            TopBarTabSpec(
                tab = TvNavTab.MEDUSA,
                label = stringResource(R.string.nav_discover),
                icon = Icons.Rounded.Explore,
                onClick = onOpenMedusa,
                focusRequester = medusaFocusRequester,
                onDownKey = onDownFromMedusa
            ),
            TopBarTabSpec(
                tab = TvNavTab.FAVORITES,
                label = stringResource(R.string.nav_favorites),
                icon = Icons.Rounded.Favorite,
                onClick = onOpenFavorites,
                focusRequester = favoritesFocusRequester
            ),
            TopBarTabSpec(
                tab = TvNavTab.SEARCH,
                label = stringResource(R.string.nav_search),
                icon = Icons.Rounded.Search,
                onClick = onOpenSearch,
                focusRequester = searchFocusRequester
            ),
            TopBarTabSpec(
                tab = TvNavTab.SETTINGS,
                label = stringResource(R.string.nav_settings),
                icon = Icons.Rounded.Tune,
                onClick = onOpenSettings,
                focusRequester = settingsFocusRequester,
                showUpdateBadge = hasAvailableUpdate
            )
        )

        if (!tv.medusa.app.ui.theme.LocalIsAquaTheme.current) {
            // Exact classic Lens Carriage Dock from deb439b + focusRestorer() from origin/main
            var isDockFocused by remember { mutableStateOf(false) }
            val dockBgColor by animateColorAsState(
                targetValue = if (isDockFocused) Color(0xA60A0F1D) else Color(0x8C0A0F1D),
                animationSpec = tween(300),
                label = "dockBg"
            )
            Box(
                modifier = Modifier
                    .onFocusChanged { isDockFocused = it.hasFocus }
                    .background(dockBgColor, RoundedCornerShape(22.dp))
                    .padding(horizontal = 4.dp, vertical = 3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .wrapContentWidth()
                        .focusRestorer()
                ) {
                    tabs.forEach { spec ->
                        val isActive = selectedTab == spec.tab
                        Button(
                            onClick = spec.onClick,
                            scale = ButtonDefaults.scale(scale = 1.0f, focusedScale = 1.0f),
                            modifier = Modifier
                                .then(if (spec.focusRequester != null) Modifier.focusRequester(spec.focusRequester) else Modifier)
                                .then(navDownModifier)
                                .handleTouchClick { spec.onClick() }
                                .then(
                                    if (spec.onDownKey != null) {
                                        Modifier.onKeyEvent { keyEvent ->
                                            if (keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.DirectionDown) {
                                                spec.onDownKey.invoke()
                                                true
                                            } else false
                                        }
                                    } else Modifier
                                ),
                            colors = topBarButtonColors(isActive, isMonochrome, focusColor, focusContent, isDockFocused),
                            shape = ButtonDefaults.shape(shape = RoundedCornerShape(18.dp)),
                            border = topBarButtonBorder(isActive, isMonochrome, focusColor, isDockFocused)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                TopBarTabContent(
                                    spec = spec,
                                    isActive = isActive,
                                    isFocused = false,
                                    showIcons = showTopIcons,
                                    showText = showTopText,
                                    tint = null
                                )
                            }
                        }
                    }
                }
            }
        } else {
            val iconOnly = showTopIcons && !showTopText
            LiquidLensBar(
                contentPadding = PaddingValues(4.dp),
                horizontalSpacing = 3.dp,
                lensFollowsActive = true
            ) {
                tabs.forEach { spec ->
                    val isActive = selectedTab == spec.tab
                    val hasBadge = spec.showUpdateBadge
                    val itemWidth = if (iconOnly && !hasBadge) 42.dp else null
                    val itemPadding = if (iconOnly) {
                        PaddingValues(horizontal = if (hasBadge) 10.dp else 0.dp)
                    } else {
                        PaddingValues(horizontal = 15.dp)
                    }
                    LiquidLensItem(
                        key = spec.tab,
                        isActive = isActive,
                        activeColor = focusColor,
                        height = 40.dp,
                        width = itemWidth,
                        contentPadding = itemPadding,
                        modifier = Modifier
                            .then(if (spec.focusRequester != null) Modifier.focusRequester(spec.focusRequester) else Modifier)
                            .then(navDownModifier)
                            .handleTouchClick { spec.onClick() }
                            .then(
                                if (spec.onDownKey != null) {
                                    Modifier.onKeyEvent { keyEvent ->
                                        if (keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.DirectionDown) {
                                            spec.onDownKey.invoke()
                                            true
                                        } else false
                                    }
                                } else Modifier
                            ),
                        onClick = spec.onClick
                    ) { tint, focused ->
                        TopBarTabContent(
                            spec = spec,
                            isActive = isActive,
                            isFocused = focused,
                            showIcons = showTopIcons,
                            showText = showTopText,
                            tint = tint
                        )
                    }
                }
            }
        }
    }
}

private data class TopBarTabSpec(
    val tab: TvNavTab,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val onClick: () -> Unit,
    val focusRequester: FocusRequester? = null,
    val onDownKey: (() -> Unit)? = null,
    val showUpdateBadge: Boolean = false
)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TopBarTabContent(
    spec: TopBarTabSpec,
    isActive: Boolean,
    isFocused: Boolean,
    showIcons: Boolean,
    showText: Boolean,
    tint: Color?
) {
    if (showIcons) {
        if (tint != null) {
            Icon(
                imageVector = spec.icon,
                contentDescription = spec.label,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Icon(
                imageVector = spec.icon,
                contentDescription = spec.label,
                modifier = Modifier.size(18.dp)
            )
        }
    }
    if (showText) {
        if (showIcons) Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = spec.label,
            color = tint ?: Color.Unspecified,
            fontWeight = if (isActive || isFocused) FontWeight.Bold else FontWeight.SemiBold,
            fontSize = 12.sp,
            lineHeight = 14.sp,
            fontFamily = DmSansFamily,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            maxLines = 1,
            softWrap = false
        )
        if (spec.showUpdateBadge) {
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Rounded.ArrowCircleUp,
                contentDescription = stringResource(R.string.update_badge_content_description),
                tint = AmberCinema,
                modifier = Modifier.size(14.dp)
            )
        }
    } else if (spec.showUpdateBadge) {
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = Icons.Rounded.ArrowCircleUp,
            contentDescription = stringResource(R.string.update_badge_content_description),
            tint = AmberCinema,
            modifier = Modifier.size(14.dp)
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun topBarButtonColors(
    isActive: Boolean,
    isMonochrome: Boolean,
    focusColor: Color,
    focusContent: Color,
    isDockFocused: Boolean = true
) = ButtonDefaults.colors(
    containerColor = if (isActive) {
        if (isMonochrome) Color(0x30FFFFFF) else focusColor.copy(alpha = 0.20f)
    } else Color.Transparent,
    contentColor = if (isActive) {
        if (isMonochrome) TextPrimary else focusColor
    } else tv.medusa.app.ui.theme.TvPalette.TextSecondaryCool,
    focusedContainerColor = focusColor,
    focusedContentColor = focusContent
)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun topBarButtonBorder(
    isActive: Boolean,
    isMonochrome: Boolean,
    focusColor: Color,
    isDockFocused: Boolean = true
) = ButtonDefaults.border(
    border = Border.None,
    focusedBorder = Border.None
)
