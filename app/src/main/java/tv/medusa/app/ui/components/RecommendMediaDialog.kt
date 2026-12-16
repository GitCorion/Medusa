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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Send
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
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tv.medusa.app.R
import tv.medusa.app.data.remote.medusa.RecommendationTargetDto
import tv.medusa.app.data.repository.MedusaSyncRepository
import tv.medusa.app.ui.theme.AbyssSurfaceElevated
import tv.medusa.app.ui.theme.AbyssVoid
import tv.medusa.app.ui.theme.BorderSubtle
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.theme.TvAccent
import tv.medusa.app.ui.theme.TvPalette
import tv.medusa.app.ui.theme.adaptiveDialogWidth

/**
 * Diálogo D-Pad para recomendar un ítem de Jellyfin a uno o varios usuarios
 * del mismo servidor.
 */
@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecommendMediaDialog(
    itemId: String,
    itemTitle: String,
    serverUrl: String,
    accessToken: String,
    accentColorKey: String,
    isMonochrome: Boolean,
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

    LaunchedEffect(itemId, serverUrl, accessToken) {
        isLoadingTargets = true
        loadError = null
        val result = MedusaSyncRepository.getRecommendationTargets(serverUrl, accessToken)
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
        stringResource(R.string.recommend_dialog_chip_weekend) to stringResource(R.string.recommend_dialog_chip_weekend),
        stringResource(R.string.recommend_dialog_chip_your_style) to stringResource(R.string.recommend_dialog_chip_your_style)
    )

    Dialog(
        onDismissRequest = { if (!isSending) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xCC04060A))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (!isSending) onDismiss() }
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .adaptiveDialogWidth(580.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(AbyssVoid.copy(alpha = 0.96f))
                    .border(BorderStroke(0.75.dp, BorderSubtle), RoundedCornerShape(20.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(24.dp)
            ) {
                Text(
                    text = stringResource(R.string.recommend_dialog_title, itemTitle),
                    color = TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.recommend_dialog_subtitle),
                    color = TextSecondary,
                    fontSize = 13.sp
                )

                Spacer(modifier = Modifier.height(16.dp))

                when {
                    isLoadingTargets -> {
                        Text(
                            text = stringResource(R.string.recommend_dialog_loading_users),
                            color = TextSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    }
                    loadError != null -> {
                        Text(
                            text = loadError ?: stringResource(R.string.recommend_error_send),
                            color = TvPalette.SemanticError,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                    targets.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.recommend_dialog_no_users),
                            color = TextSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    }
                    else -> {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 210.dp)
                        ) {
                            itemsIndexed(targets, key = { _, u -> u.id }) { index, user ->
                                val isSelected = selectedUserIds.contains(user.id)
                                Button(
                                    onClick = {
                                        selectedUserIds = if (isSelected) {
                                            selectedUserIds - user.id
                                        } else {
                                            selectedUserIds + user.id
                                        }
                                    },
                                    colors = ButtonDefaults.colors(
                                        containerColor = if (isSelected) focusColor.copy(alpha = 0.22f) else AbyssSurfaceElevated,
                                        contentColor = TextPrimary,
                                        focusedContainerColor = focusColor,
                                        focusedContentColor = focusContent
                                    ),
                                    shape = ButtonDefaults.shape(RoundedCornerShape(12.dp)),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(if (index == 0) Modifier.focusRequester(firstFocusRequester) else Modifier)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(
                                            imageVector = if (isSelected) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = user.name.ifBlank { user.id },
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = stringResource(R.string.recommend_dialog_note_label),
                            color = TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            quickChips.forEach { (value, label) ->
                                val active = noteText == value
                                Button(
                                    onClick = { noteText = value },
                                    colors = ButtonDefaults.colors(
                                        containerColor = if (active) focusColor.copy(alpha = 0.25f) else TvPalette.GlassIdle,
                                        contentColor = TextPrimary,
                                        focusedContainerColor = focusColor,
                                        focusedContentColor = focusContent
                                    ),
                                    shape = ButtonDefaults.shape(RoundedCornerShape(999.dp)),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(AbyssSurfaceElevated)
                                .border(0.5.dp, BorderSubtle, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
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
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val canSend = selectedUserIds.isNotEmpty() && !isSending
                    Button(
                        onClick = {
                            if (!canSend) return@Button
                            isSending = true
                            scope.launch {
                                val res = MedusaSyncRepository.createRecommendation(
                                    serverUrl = serverUrl,
                                    token = accessToken,
                                    toUserIds = selectedUserIds.toList(),
                                    itemId = itemId,
                                    note = noteText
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
                        },
                        enabled = canSend,
                        colors = ButtonDefaults.colors(
                            containerColor = focusColor.copy(alpha = 0.25f),
                            contentColor = TextPrimary,
                            focusedContainerColor = focusColor,
                            focusedContentColor = focusContent,
                            disabledContainerColor = TvPalette.GlassSubtle,
                            disabledContentColor = TextSecondary
                        ),
                        shape = ButtonDefaults.shape(RoundedCornerShape(12.dp)),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Send,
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
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Button(
                        onClick = { if (!isSending) onDismiss() },
                        colors = ButtonDefaults.colors(
                            containerColor = TvPalette.GlassIdle,
                            contentColor = TextPrimary,
                            focusedContainerColor = Color.White,
                            focusedContentColor = TvPalette.FocusInk
                        ),
                        shape = ButtonDefaults.shape(RoundedCornerShape(12.dp)),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(cancelFocusRequester)
                    ) {
                        Text(
                            text = stringResource(R.string.recommend_dialog_cancel),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}
