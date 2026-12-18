package tv.medusa.app.ui.components

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tv.medusa.app.R
import tv.medusa.app.data.remote.medusa.RecommendationCreateResponseDto
import tv.medusa.app.data.remote.medusa.RecommendationTargetDto
import tv.medusa.app.data.remote.medusa.RecommendationTargetsResponseDto
import tv.medusa.app.ui.theme.AbyssVoid
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.theme.TvAccent
import tv.medusa.app.ui.theme.TvChipDefaults
import tv.medusa.app.ui.theme.TvPalette
import tv.medusa.app.ui.theme.adaptiveDialogWidth
import tv.medusa.app.ui.util.handleTouchClick

/**
 * Diálogo D-Pad para recomendar un ítem de Jellyfin a uno o varios usuarios
 * del mismo servidor.
 */
@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecommendMediaDialog(
    itemId: String,
    itemTitle: String,
    accentColorKey: String,
    isMonochrome: Boolean,
    onLoadTargets: suspend () -> Result<RecommendationTargetsResponseDto>,
    onSendRecommendation: suspend (toUserIds: List<String>, note: String?) -> Result<RecommendationCreateResponseDto>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusColor = if (isMonochrome) TextPrimary else TvAccent.getColor(accentColorKey)
    val focusContent = if (isMonochrome) TvPalette.FocusInk else TvAccent.getFocusedContentColor(accentColorKey)

    var targets by remember { mutableStateOf<List<RecommendationTargetDto>>(emptyList()) }
    var isLoadingTargets by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var selectedUserIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var noteText by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }

    val firstFocusRequester = remember { FocusRequester() }
    val cancelFocusRequester = remember { FocusRequester() }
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
            } else {
                cancelFocusRequester.requestFocus()
            }
        }
    }

    BackHandler {
        if (!isSending) onDismiss()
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

    Dialog(
        onDismissRequest = { if (!isSending) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xCC04060A))
                .imePadding()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (!isSending) onDismiss() }
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .adaptiveDialogWidth(660.dp)
                    .heightIn(max = maxHeight)
                    .clip(RoundedCornerShape(24.dp))
                    .background(AbyssVoid.copy(alpha = 0.96f))
                    .border(BorderStroke(0.5.dp, Color(0x16FFFFFF)), RoundedCornerShape(24.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(horizontal = 28.dp, vertical = 24.dp)
            ) {
                Text(
                    text = stringResource(R.string.recommend_dialog_title, itemTitle),
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.recommend_dialog_subtitle),
                    color = TextSecondary,
                    fontSize = 13.sp
                )

                Spacer(modifier = Modifier.height(14.dp))

                when {
                    isLoadingTargets -> {
                        Text(
                            text = stringResource(R.string.recommend_dialog_loading_users),
                            color = TextSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(vertical = 20.dp)
                        )
                    }
                    loadError != null -> {
                        Text(
                            text = loadError ?: stringResource(R.string.recommend_error_send),
                            color = TvPalette.SemanticError,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    }
                    targets.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.recommend_dialog_no_users),
                            color = TextSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(vertical = 20.dp)
                        )
                    }
                    else -> {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                        ) {
                            itemsIndexed(targets, key = { _, u -> u.id }) { index, user ->
                                val isSelected = selectedUserIds.contains(user.id)
                                var isRowFocused by remember { mutableStateOf(false) }
                                val toggleUser: () -> Unit = {
                                    selectedUserIds = if (selectedUserIds.contains(user.id)) {
                                        selectedUserIds - user.id
                                    } else {
                                        selectedUserIds + user.id
                                    }
                                }
                                Surface(
                                    onClick = toggleUser,
                                    colors = ClickableSurfaceDefaults.colors(
                                        containerColor = if (isSelected) focusColor.copy(alpha = 0.14f) else Color.Transparent,
                                        contentColor = TextPrimary,
                                        focusedContainerColor = focusColor,
                                        focusedContentColor = focusContent
                                    ),
                                    border = ClickableSurfaceDefaults.border(
                                        border = Border.None,
                                        focusedBorder = Border.None
                                    ),
                                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                                    scale = ClickableSurfaceDefaults.scale(scale = 1.0f, focusedScale = 1.0f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .handleTouchClick(onClick = toggleUser)
                                        .onFocusChanged { isRowFocused = it.isFocused }
                                        .then(if (index == 0) Modifier.focusRequester(firstFocusRequester) else Modifier)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isSelected) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                            contentDescription = null,
                                            tint = when {
                                                isRowFocused -> focusContent
                                                isSelected -> focusColor
                                                else -> TextSecondary
                                            },
                                            modifier = Modifier.size(19.dp)
                                        )
                                        Text(
                                            text = user.name.ifBlank { user.id },
                                            color = if (isRowFocused) focusContent else TextPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            item(key = "recommend_notes_section") {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(1.dp)
                                            .background(Color(0x12FFFFFF))
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))

                                    Text(
                                        text = stringResource(R.string.recommend_dialog_note_label),
                                        color = TextSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        quickChips.forEach { (value, label) ->
                                            val active = noteText == value
                                            val selectChip: () -> Unit = { noteText = value }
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
                                                modifier = Modifier
                                                    .height(TvChipDefaults.Height)
                                                    .handleTouchClick(onClick = selectChip)
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = TvChipDefaults.textStyle,
                                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0x0DFFFFFF))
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
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color(0x14FFFFFF))
                )
                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val cancelAction: () -> Unit = { if (!isSending) onDismiss() }
                    Button(
                        onClick = cancelAction,
                        colors = ButtonDefaults.colors(
                            containerColor = Color.Transparent,
                            contentColor = TextSecondary,
                            focusedContainerColor = Color.White,
                            focusedContentColor = TvPalette.FocusInk
                        ),
                        shape = ButtonDefaults.shape(RoundedCornerShape(10.dp)),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 11.dp),
                        modifier = Modifier
                            .handleTouchClick(enabled = !isSending, onClick = cancelAction)
                            .focusRequester(cancelFocusRequester)
                    ) {
                        Text(
                            text = stringResource(R.string.recommend_dialog_cancel),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    val canSend = selectedUserIds.isNotEmpty() && !isSending
                    val sendAction: () -> Unit = {
                        if (canSend) {
                            isSending = true
                            scope.launch {
                                val res = onSendRecommendation(
                                    selectedUserIds.toList(),
                                    noteText
                                )
                                isSending = false
                                res.onSuccess { created ->
                                    if (created.recommendations.isNotEmpty()) {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.recommend_sent_toast),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        onDismiss()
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
                    }
                    Button(
                        onClick = sendAction,
                        enabled = canSend,
                        colors = ButtonDefaults.colors(
                            containerColor = focusColor.copy(alpha = 0.28f),
                            contentColor = TextPrimary,
                            focusedContainerColor = focusColor,
                            focusedContentColor = focusContent,
                            disabledContainerColor = Color(0x14FFFFFF),
                            disabledContentColor = TextSecondary.copy(alpha = 0.8f)
                        ),
                        border = ButtonDefaults.border(
                            border = Border(
                                border = BorderStroke(
                                    1.dp,
                                    if (canSend) focusColor.copy(alpha = 0.55f) else Color(0x26FFFFFF)
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ),
                            focusedBorder = Border.None
                        ),
                        shape = ButtonDefaults.shape(RoundedCornerShape(10.dp)),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 11.dp),
                        modifier = Modifier.handleTouchClick(enabled = canSend, onClick = sendAction)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = when {
                                    isSending -> stringResource(R.string.recommend_dialog_sending)
                                    selectedUserIds.isEmpty() -> stringResource(R.string.recommend_dialog_send_empty)
                                    else -> stringResource(R.string.recommend_dialog_send, selectedUserIds.size)
                                },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}
