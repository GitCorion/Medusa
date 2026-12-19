package tv.medusa.app.ui.components

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tv.medusa.app.R
import tv.medusa.app.data.local.BUTTON_STYLE_TEXT_ONLY
import tv.medusa.app.data.remote.medusa.RecommendationCreateResponseDto
import tv.medusa.app.data.remote.medusa.RecommendationTargetDto
import tv.medusa.app.data.remote.medusa.RecommendationTargetsResponseDto
import tv.medusa.app.ui.theme.LocalButtonStyle
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.theme.TvAccent
import tv.medusa.app.ui.theme.TvChipDefaults
import tv.medusa.app.ui.theme.TvPalette
import tv.medusa.app.ui.theme.TvPill
import tv.medusa.app.ui.util.handleTouchClick

/**
 * Escena TV-first para recomendar un título de Jellyfin a otros usuarios del servidor.
 * Sustituye el antiguo formulario web centrado por una escena escénica integrada sobre el
 * backdrop del contenido: selección directa de usuarios con avatares, notas rápidas en un click
 * y campo de texto bajo demanda.
 */
@Composable
fun RecommendMediaDialog(
    itemId: String,
    itemTitle: String,
    accentColorKey: String,
    isMonochrome: Boolean,
    onLoadTargets: suspend () -> Result<RecommendationTargetsResponseDto>,
    onSendRecommendation: suspend (toUserIds: List<String>, note: String?) -> Result<RecommendationCreateResponseDto>,
    onDismiss: () -> Unit,
    backdropUrl: String? = null,
    posterUrl: String? = null,
    overview: String? = null
) {
    val focusColor = if (isMonochrome) TextPrimary else TvAccent.getColor(accentColorKey)
    val focusContent = if (isMonochrome) TvPalette.FocusInk else TvAccent.getFocusedContentColor(accentColorKey)

    TvCinematicSceneOverlay(
        onDismiss = onDismiss,
        backdropUrl = backdropUrl ?: posterUrl,
        suppressInitialSelectRelease = false,
        actionsWidth = 430.dp,
        leftContent = {
            RecommendLeftIdentity(
                itemTitle = itemTitle,
                posterUrl = posterUrl,
                overview = overview,
                focusColor = focusColor
            )
        },
        rightContent = {
            RecommendRightPanel(
                itemId = itemId,
                accentColorKey = accentColorKey,
                isMonochrome = isMonochrome,
                focusColor = focusColor,
                focusContent = focusContent,
                onLoadTargets = onLoadTargets,
                onSendRecommendation = onSendRecommendation,
                onSuccess = onDismiss,
                onBackStep = null
            )
        }
    )
}

@Composable
internal fun RecommendLeftIdentity(
    itemTitle: String,
    posterUrl: String?,
    overview: String?,
    focusColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        if (!posterUrl.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .width(120.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(TvPalette.SurfaceCard)
            ) {
                AsyncImage(
                    model = posterUrl,
                    contentDescription = itemTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TvPill(
                text = stringResource(R.string.recommend_dialog_eyebrow).uppercase(),
                containerColor = focusColor.copy(alpha = 0.20f),
                textColor = TextPrimary
            )
            Text(
                text = itemTitle,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    lineHeight = 32.sp
                ),
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.recommend_dialog_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }
    }

    overview?.trim()?.takeIf { it.isNotBlank() }?.let { cleanOverview ->
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = cleanOverview,
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
            color = TvPalette.TextMuted,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun RecommendRightPanel(
    itemId: String,
    accentColorKey: String,
    isMonochrome: Boolean,
    focusColor: Color,
    focusContent: Color,
    onLoadTargets: suspend () -> Result<RecommendationTargetsResponseDto>,
    onSendRecommendation: suspend (toUserIds: List<String>, note: String?) -> Result<RecommendationCreateResponseDto>,
    onSuccess: () -> Unit,
    onBackStep: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var targets by remember { mutableStateOf<List<RecommendationTargetDto>>(emptyList()) }
    var isLoadingTargets by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var selectedUserIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var noteText by remember { mutableStateOf("") }
    var showCustomNoteInput by remember { mutableStateOf(false) }
    var isSending by remember { mutableStateOf(false) }

    val firstFocusRequester = remember { FocusRequester() }
    val backFocusRequester = remember { FocusRequester() }
    val noteFocusRequester = remember { FocusRequester() }
    var isNoteFocused by remember { mutableStateOf(false) }

    LaunchedEffect(itemId) {
        isLoadingTargets = true
        loadError = null
        val result = onLoadTargets()
        result.onSuccess { response ->
            targets = response.users
        }.onFailure { err ->
            loadError = err.localizedMessage
        }
        isLoadingTargets = false
        delay(60)
        runCatching {
            if (targets.isNotEmpty()) {
                firstFocusRequester.requestFocus()
            } else if (onBackStep != null) {
                backFocusRequester.requestFocus()
            }
        }
    }

    LaunchedEffect(showCustomNoteInput) {
        if (showCustomNoteInput) {
            delay(50)
            runCatching { noteFocusRequester.requestFocus() }
        }
    }

    val quickChips = listOf(
        "" to stringResource(R.string.recommend_dialog_chip_none),
        stringResource(R.string.recommend_dialog_chip_must_watch) to stringResource(R.string.recommend_dialog_chip_must_watch),
        stringResource(R.string.recommend_dialog_chip_love_it) to stringResource(R.string.recommend_dialog_chip_love_it),
        stringResource(R.string.recommend_dialog_chip_weekend) to stringResource(R.string.recommend_dialog_chip_weekend),
        stringResource(R.string.recommend_dialog_chip_your_style) to stringResource(R.string.recommend_dialog_chip_your_style),
        stringResource(R.string.recommend_dialog_chip_masterpiece) to stringResource(R.string.recommend_dialog_chip_masterpiece),
        stringResource(R.string.recommend_dialog_chip_binge) to stringResource(R.string.recommend_dialog_chip_binge),
        stringResource(R.string.recommend_dialog_chip_together) to stringResource(R.string.recommend_dialog_chip_together),
        stringResource(R.string.recommend_dialog_chip_entertaining) to stringResource(R.string.recommend_dialog_chip_entertaining),
        stringResource(R.string.recommend_dialog_chip_night_plan) to stringResource(R.string.recommend_dialog_chip_night_plan)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (onBackStep != null) {
            TvSceneActionRow(
                label = stringResource(R.string.common_back),
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                focusColor = focusColor,
                focusContent = focusContent,
                onClick = onBackStep,
                modifier = Modifier.focusRequester(backFocusRequester)
            )
        }

        when {
            isLoadingTargets -> {
                Text(
                    text = stringResource(R.string.recommend_dialog_loading_users),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
            loadError != null -> {
                Text(
                    text = loadError ?: stringResource(R.string.recommend_error_send),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TvPalette.SemanticError,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
            targets.isEmpty() -> {
                Text(
                    text = stringResource(R.string.recommend_dialog_no_users),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 250.dp)
                ) {
                    itemsIndexed(targets, key = { _, u -> u.id }) { index, user ->
                        val isSelected = selectedUserIds.contains(user.id)
                        val displayName = user.name.ifBlank { user.id }
                        val toggleUser: () -> Unit = {
                            selectedUserIds = if (selectedUserIds.contains(user.id)) {
                                selectedUserIds - user.id
                            } else {
                                selectedUserIds + user.id
                            }
                        }
                        RecommendUserRow(
                            name = displayName,
                            isSelected = isSelected,
                            focusColor = focusColor,
                            focusContent = focusContent,
                            onClick = toggleUser,
                            modifier = if (index == 0) Modifier.focusRequester(firstFocusRequester) else Modifier
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.recommend_dialog_note_label),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = TextSecondary
                )

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(quickChips) { (value, label) ->
                        val active = !showCustomNoteInput && noteText == value
                        val selectChip: () -> Unit = {
                            showCustomNoteInput = false
                            noteText = value
                        }
                        Button(
                            onClick = selectChip,
                            colors = TvChipDefaults.buttonColors(
                                isSelected = active,
                                isMonochrome = isMonochrome,
                                focusColor = focusColor,
                                focusContent = focusContent
                            ),
                            border = TvChipDefaults.buttonBorder(),
                            shape = ButtonDefaults.shape(TvChipDefaults.Shape),
                            contentPadding = TvChipDefaults.ContentPadding,
                            scale = TvChipDefaults.buttonScale(),
                            modifier = Modifier
                                .height(TvChipDefaults.Height)
                                .handleTouchClick(onClick = selectChip)
                        ) {
                            Text(
                                text = label,
                                style = TvChipDefaults.textStyle,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    item {
                        val isCustomActive = showCustomNoteInput ||
                            (noteText.isNotBlank() && quickChips.none { it.first == noteText })
                        val openCustom: () -> Unit = {
                            showCustomNoteInput = !showCustomNoteInput
                        }
                        Button(
                            onClick = openCustom,
                            colors = TvChipDefaults.buttonColors(
                                isSelected = isCustomActive,
                                isMonochrome = isMonochrome,
                                focusColor = focusColor,
                                focusContent = focusContent
                            ),
                            border = TvChipDefaults.buttonBorder(),
                            shape = ButtonDefaults.shape(TvChipDefaults.Shape),
                            contentPadding = TvChipDefaults.ContentPadding,
                            scale = TvChipDefaults.buttonScale(),
                            modifier = Modifier
                                .height(TvChipDefaults.Height)
                                .handleTouchClick(onClick = openCustom)
                        ) {
                            val showChipIcons = LocalButtonStyle.current != BUTTON_STYLE_TEXT_ONLY
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (showChipIcons) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.recommend_dialog_chip_custom),
                                    style = TvChipDefaults.textStyle,
                                    fontWeight = if (isCustomActive) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showCustomNoteInput,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(TvPalette.GlassSubtle)
                            .then(
                                if (isNoteFocused) {
                                    Modifier.border(1.5.dp, focusColor, RoundedCornerShape(10.dp))
                                } else {
                                    Modifier
                                }
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { runCatching { noteFocusRequester.requestFocus() } }
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        if (noteText.isEmpty()) {
                            Text(
                                text = stringResource(R.string.recommend_dialog_note_placeholder),
                                color = TextSecondary.copy(alpha = 0.7f),
                                fontSize = 13.sp
                            )
                        }
                        BasicTextField(
                            value = noteText,
                            onValueChange = { if (it.length <= 280) noteText = it },
                            singleLine = true,
                            cursorBrush = SolidColor(focusColor),
                            textStyle = TextStyle(
                                color = TextPrimary,
                                fontSize = 13.sp
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(noteFocusRequester)
                                .onFocusChanged { isNoteFocused = it.isFocused }
                        )
                    }
                }

                if (!showCustomNoteInput && noteText.isNotBlank()) {
                    Text(
                        text = "«$noteText»",
                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                        color = TvPalette.TextSoft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                val canSend = selectedUserIds.isNotEmpty() && !isSending
                val sendLabel = when {
                    isSending -> stringResource(R.string.recommend_dialog_sending)
                    selectedUserIds.isEmpty() -> stringResource(R.string.recommend_dialog_send_empty)
                    else -> stringResource(R.string.recommend_dialog_send, selectedUserIds.size)
                }
                TvSceneActionRow(
                    label = sendLabel,
                    icon = Icons.AutoMirrored.Rounded.Send,
                    focusColor = focusColor,
                    focusContent = focusContent,
                    enabled = canSend,
                    isSelected = canSend,
                    onClick = {
                        if (!canSend) return@TvSceneActionRow
                        isSending = true
                        scope.launch {
                            val res = onSendRecommendation(
                                selectedUserIds.toList(),
                                noteText.takeIf { it.isNotBlank() }
                            )
                            isSending = false
                            res.onSuccess { created ->
                                if (created.recommendations.isNotEmpty()) {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.recommend_sent_toast),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    onSuccess()
                                } else {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.recommend_error_send),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }.onFailure {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.recommend_error_send),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun RecommendUserRow(
    name: String,
    isSelected: Boolean,
    focusColor: Color,
    focusContent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val initial = remember(name) {
        name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    }

    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        scale = ClickableSurfaceDefaults.scale(scale = 1.0f, focusedScale = 1.0f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isSelected) focusColor.copy(alpha = 0.16f) else TvPalette.GlassSubtle,
            contentColor = TextPrimary,
            focusedContainerColor = focusColor,
            focusedContentColor = focusContent
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border.None,
            focusedBorder = Border.None
        ),
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .handleTouchClick(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isFocused -> focusContent.copy(alpha = 0.18f)
                            isSelected -> focusColor
                            else -> TvPalette.GlassRaised
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = when {
                        isFocused -> focusContent
                        isSelected -> focusContent
                        else -> TextPrimary
                    }
                )
            }

            Text(
                text = name,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (isSelected || isFocused) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = 14.sp
                ),
                color = if (isFocused) focusContent else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = if (isFocused) focusContent else focusColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
