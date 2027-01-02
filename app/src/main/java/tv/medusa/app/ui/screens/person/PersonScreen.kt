package tv.medusa.app.ui.screens.person

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import tv.medusa.app.R
import tv.medusa.app.data.local.BUTTON_STYLE_ICONS_ONLY
import tv.medusa.app.data.local.BUTTON_STYLE_TEXT_ONLY
import tv.medusa.app.ui.components.MediaCard
import tv.medusa.app.ui.components.extractPersonInitials
import tv.medusa.app.ui.theme.AbyssSurfaceElevated
import tv.medusa.app.ui.theme.AbyssVoid
import tv.medusa.app.ui.theme.BorderSubtle
import tv.medusa.app.ui.theme.CalmBringIntoViewSpec
import tv.medusa.app.ui.theme.CinematicTypography
import tv.medusa.app.ui.theme.LocalIsMonochromeTheme
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.theme.TvAccent
import tv.medusa.app.ui.theme.TvChipDefaults
import tv.medusa.app.ui.theme.TvPalette
import tv.medusa.app.ui.theme.TvPill
import tv.medusa.app.ui.theme.TvSpacing
import tv.medusa.app.ui.theme.adaptiveDialogWidth
import tv.medusa.app.util.DeviceUtils
import tv.medusa.app.ui.util.handleTouchClick

@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PersonScreen(
    personKey: String,
    onDetailMedia: (String) -> Unit,
    onBack: () -> Unit,
    viewModel: PersonViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val isTouchDevice = remember(context) { DeviceUtils.isTouchDevice(context) }
    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }

    var isShowingBioDialog by remember { mutableStateOf(false) }
    var missingLocalHint by remember { mutableStateOf<String?>(null) }
    val favoriteButtonFocusRequester = remember { FocusRequester() }
    val firstLibraryItemFocusRequester = remember { FocusRequester() }

    LaunchedEffect(personKey) {
        viewModel.loadPerson(personKey)
    }

    LaunchedEffect(missingLocalHint) {
        if (missingLocalHint != null) {
            delay(2400)
            missingLocalHint = null
        }
    }

    tv.medusa.app.ui.components.LiquidLensBackdropHost(
        modifier = Modifier
            .fillMaxSize()
            .background(tv.medusa.app.ui.components.medusaScreenBackgroundBrush()),
        backdrop = {
            tv.medusa.app.ui.components.MedusaWaterAtmosphere(
                intensity = 0.90f,
                showBubbles = true,
                showBaseGradient = true
            )
        }
    ) {
        when (val state = uiState) {
            is PersonUiState.Loading -> {
                val isMonochromeLoading = LocalIsMonochromeTheme.current
                val loadingColor = if (isMonochromeLoading) TextPrimary else TvAccent.getColor(tv.medusa.app.ui.theme.LocalAccentColor.current)
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = loadingColor)
                }
            }

            is PersonUiState.Error -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = state.message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { viewModel.loadPerson(personKey, forceRefresh = true) },
                            modifier = Modifier.handleTouchClick { viewModel.loadPerson(personKey, forceRefresh = true) }
                        ) {
                            Text(stringResource(R.string.common_retry))
                        }
                    }
                }
            }

            is PersonUiState.Success -> {
                val detail = state.detail
                val summary = detail.summary
                val isMonochrome = LocalIsMonochromeTheme.current || state.isMonochrome
                val focusColor = if (isMonochrome) TextPrimary else TvAccent.getColor(state.accentColor)
                val focusContent = if (isMonochrome) TvPalette.FocusInk else TvAccent.getFocusedContentColor(state.accentColor)

                var isFavButtonAttached by remember(summary.id) { mutableStateOf(false) }

                LaunchedEffect(summary.id, isFavButtonAttached) {
                    if (isFavButtonAttached) {
                        delay(80)
                        runCatching { favoriteButtonFocusRequester.requestFocus() }
                    }
                }

                CompositionLocalProvider(LocalBringIntoViewSpec provides CalmBringIntoViewSpec) {
                    LazyColumn(
                        contentPadding = PaddingValues(top = 40.dp, bottom = 56.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item(key = "person_hero") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = TvSpacing.ScreenSafeHorizontal),
                                horizontalArrangement = Arrangement.spacedBy(28.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                // Retrato 2:3 con outline puro al 10 %
                                val portraitShape = remember { RoundedCornerShape(12.dp) }
                                Box(
                                    modifier = Modifier
                                        .width(164.dp)
                                        .aspectRatio(2f / 3f)
                                        .clip(portraitShape)
                                        .background(TvPalette.SurfaceCard)
                                        .border(0.75.dp, Color.White.copy(alpha = 0.10f), portraitShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    var isImageError by remember(summary.profileUrl) { mutableStateOf(false) }
                                    if (!isImageError && !summary.profileUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = summary.profileUrl,
                                            contentDescription = summary.name,
                                            contentScale = ContentScale.Crop,
                                            alignment = Alignment.TopCenter,
                                            modifier = Modifier.fillMaxSize(),
                                            onError = { isImageError = true }
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(TvPalette.FallbackGradientTop, TvPalette.FallbackGradientBottom)
                                                    )
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            val initials = remember(summary.name) { extractPersonInitials(summary.name) }
                                            if (initials.isNotEmpty()) {
                                                Text(
                                                    text = initials,
                                                    color = Color.White.copy(alpha = 0.65f),
                                                    fontSize = 36.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Rounded.Person,
                                                    contentDescription = null,
                                                    tint = Color.White.copy(alpha = 0.45f),
                                                    modifier = Modifier.size(48.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = summary.name,
                                        style = MaterialTheme.typography.displayMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )

                                    Spacer(modifier = Modifier.height(10.dp))

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        (detail.knownForDepartment ?: summary.role)?.takeIf { it.isNotBlank() }?.let { dept ->
                                            TvPill(text = dept)
                                        }
                                        detail.birthday?.let { bday ->
                                            val lifeSpan = if (detail.deathday != null) "$bday — ${detail.deathday}" else bday
                                            TvPill(text = lifeSpan)
                                        }
                                        detail.placeOfBirth?.let { place ->
                                            TvPill(text = place)
                                        }
                                    }

                                    detail.biography?.let { bio ->
                                        Spacer(modifier = Modifier.height(14.dp))
                                        Text(
                                            text = bio,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TvPalette.TextSoft,
                                            maxLines = 4,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(18.dp))

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        PersonFavoriteActionButton(
                                            isFavorite = summary.isFavorite,
                                            buttonStyle = state.buttonStyle,
                                            focusColor = focusColor,
                                            focusContent = focusContent,
                                            reduceMotion = reduceMotion,
                                            modifier = Modifier
                                                .onGloballyPositioned { isFavButtonAttached = true }
                                                .focusRequester(favoriteButtonFocusRequester)
                                                .then(
                                                    if (detail.inLibraryCredits.isNotEmpty()) {
                                                        Modifier.focusProperties { down = firstLibraryItemFocusRequester }
                                                    } else Modifier
                                                ),
                                            onClick = { viewModel.toggleFavorite() }
                                        )

                                        if (!detail.biography.isNullOrBlank() && detail.biography.length > 220) {
                                            Button(
                                                onClick = { isShowingBioDialog = true },
                                                contentPadding = TvChipDefaults.ContentPadding,
                                                scale = TvChipDefaults.buttonScale(),
                                                colors = TvChipDefaults.buttonColors(
                                                    isSelected = false,
                                                    isMonochrome = isMonochrome,
                                                    focusColor = focusColor,
                                                    focusContent = focusContent
                                                ),
                                                shape = ButtonDefaults.shape(TvChipDefaults.Shape),
                                                border = TvChipDefaults.buttonBorder(),
                                                modifier = Modifier
                                                    .height(44.dp)
                                                    .handleTouchClick { isShowingBioDialog = true }
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.person_read_bio),
                                                    style = TvChipDefaults.textStyle,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (detail.inLibraryCredits.isNotEmpty()) {
                            item(key = "person_in_library") {
                                Column {
                                    Spacer(modifier = Modifier.height(36.dp))
                                    Text(
                                        text = stringResource(R.string.person_in_library, detail.inLibraryCredits.size),
                                        style = CinematicTypography.SectionTitle,
                                        color = TextPrimary,
                                        modifier = Modifier.padding(horizontal = TvSpacing.ScreenSafeHorizontal)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(TvSpacing.ShelfItemSpacing),
                                        contentPadding = PaddingValues(
                                            start = TvSpacing.ScreenSafeHorizontal,
                                            end = TvSpacing.ScreenSafeHorizontal,
                                            top = 12.dp,
                                            bottom = 20.dp
                                        )
                                    ) {
                                        itemsIndexed(
                                            items = detail.inLibraryCredits,
                                            key = { _, item -> "lib_${item.id}" }
                                        ) { index, item ->
                                            MediaCard(
                                                item = item,
                                                onClick = { onDetailMedia(item.id) },
                                                modifier = if (index == 0) {
                                                    Modifier.focusRequester(firstLibraryItemFocusRequester)
                                                } else Modifier
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (detail.otherCredits.isNotEmpty()) {
                            item(key = "person_other_credits") {
                                Column {
                                    Spacer(modifier = Modifier.height(24.dp))
                                    Text(
                                        text = stringResource(R.string.person_other_credits),
                                        style = CinematicTypography.SectionTitle,
                                        color = TextPrimary,
                                        modifier = Modifier.padding(horizontal = TvSpacing.ScreenSafeHorizontal)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    val hintText = stringResource(R.string.person_not_in_library_hint)
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(TvSpacing.ShelfItemSpacing),
                                        contentPadding = PaddingValues(
                                            start = TvSpacing.ScreenSafeHorizontal,
                                            end = TvSpacing.ScreenSafeHorizontal,
                                            top = 12.dp,
                                            bottom = 20.dp
                                        )
                                    ) {
                                        items(
                                            items = detail.otherCredits,
                                            key = { item -> "other_${item.type}_${item.id}" }
                                        ) { item ->
                                            MediaCard(
                                                item = item,
                                                onClick = { missingLocalHint = "${item.title}: $hintText" },
                                                onLongClick = {}
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (detail.inLibraryCredits.isEmpty() && detail.otherCredits.isEmpty()) {
                            item(key = "person_no_credits") {
                                Text(
                                    text = stringResource(R.string.person_no_credits),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(
                                        horizontal = TvSpacing.ScreenSafeHorizontal,
                                        vertical = 32.dp
                                    )
                                )
                            }
                        }
                    }
                }

                if (isShowingBioDialog && !detail.biography.isNullOrBlank()) {
                    PersonBiographyDialog(
                        name = summary.name,
                        biography = detail.biography,
                        focusColor = focusColor,
                        focusContent = focusContent,
                        onDismiss = { isShowingBioDialog = false }
                    )
                }
            }
        }

        missingLocalHint?.let { hint ->
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 28.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AbyssSurfaceElevated.copy(alpha = 0.96f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(
                    text = hint,
                    color = TextPrimary,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        if (isTouchDevice) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(start = 28.dp, top = 22.dp)
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(0x40000000))
                    .focusProperties { canFocus = false }
                    .handleTouchClick { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.common_back),
                    tint = TextPrimary.copy(alpha = 0.90f),
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PersonFavoriteActionButton(
    isFavorite: Boolean,
    buttonStyle: String,
    focusColor: Color,
    focusContent: Color,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val showIcons = buttonStyle != BUTTON_STYLE_TEXT_ONLY
    val showText = buttonStyle != BUTTON_STYLE_ICONS_ONLY
    val label = if (isFavorite) {
        stringResource(R.string.detail_in_favorites)
    } else {
        stringResource(R.string.detail_add_favorites)
    }

    val padding = when {
        showIcons && !showText -> PaddingValues(horizontal = 13.dp, vertical = 10.dp)
        !showIcons && showText -> PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 10.dp)
        else -> PaddingValues(horizontal = 16.dp, vertical = 10.dp)
    }
    val iconOnly = showIcons && !showText

    tv.medusa.app.ui.components.MedusaThemedButton(
        onClick = onClick,
        isActive = isFavorite,
        activeColor = focusColor,
        aquaHeight = 44.dp,
        aquaWidth = if (iconOnly) 44.dp else null,
        aquaPadding = if (iconOnly) PaddingValues(0.dp) else PaddingValues(horizontal = 16.dp),
        classicContainerColor = if (isFavorite) focusColor.copy(alpha = 0.22f) else TvPalette.GlassRaised,
        classicContentColor = if (isFavorite) focusColor else TextPrimary,
        classicFocusedContainerColor = focusColor,
        classicFocusedContentColor = focusContent,
        classicShape = RoundedCornerShape(10.dp),
        classicPadding = padding,
        classicHeight = 44.dp,
        modifier = modifier.handleTouchClick { onClick() }
    ) { tint, focused, isAqua ->
        if (showIcons) {
            val easing = remember { CubicBezierEasing(0.2f, 0f, 0f, 1f) }
            AnimatedContent(
                targetState = isFavorite,
                transitionSpec = {
                    if (reduceMotion) {
                        fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                    } else {
                        (fadeIn(tween(300, easing = easing)) +
                            scaleIn(
                                initialScale = 0.25f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )) togetherWith
                            (fadeOut(tween(150)) + scaleOut(targetScale = 0.25f, animationSpec = tween(150)))
                    }
                },
                label = "personFavoriteIcon"
            ) { fav ->
                Icon(
                    imageVector = if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        if (showText || !showIcons) {
            if (showIcons) Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                color = tint,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isAqua && (focused || isFavorite)) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PersonBiographyDialog(
    name: String,
    biography: String,
    focusColor: Color,
    focusContent: Color,
    onDismiss: () -> Unit
) {
    val closeFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { closeFocusRequester.requestFocus() }
    }
    BackHandler { onDismiss() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xCC06080E))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .adaptiveDialogWidth(640.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(AbyssVoid.copy(alpha = 0.96f))
                    .border(BorderStroke(0.5.dp, BorderSubtle), RoundedCornerShape(18.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .padding(24.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = biography,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TvPalette.TextSoft,
                            lineHeight = 22.sp
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.colors(
                                containerColor = TvPalette.GlassRaised,
                                contentColor = TextPrimary,
                                focusedContainerColor = focusColor,
                                focusedContentColor = focusContent
                            ),
                            shape = ButtonDefaults.shape(RoundedCornerShape(10.dp)),
                            border = ButtonDefaults.border(border = Border.None, focusedBorder = Border.None),
                            modifier = Modifier
                                .focusRequester(closeFocusRequester)
                                .handleTouchClick { onDismiss() }
                        ) {
                            Text(stringResource(R.string.common_close), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
