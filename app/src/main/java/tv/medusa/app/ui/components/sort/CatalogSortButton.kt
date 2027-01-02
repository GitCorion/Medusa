package tv.medusa.app.ui.components.sort

import android.view.KeyEvent
import android.view.SoundEffectConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.runtime.Composable
import tv.medusa.app.ui.components.LiquidLensSurface
import tv.medusa.app.ui.components.medusaWaterPanel
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import tv.medusa.app.data.local.BUTTON_STYLE_ICONS_ONLY
import tv.medusa.app.data.local.BUTTON_STYLE_TEXT_ONLY
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import tv.medusa.app.R
import tv.medusa.app.ui.theme.TvAccent
import tv.medusa.app.ui.util.handleTouchClick
import tv.medusa.app.ui.theme.TextPrimary

/**
 * Botón y selector elegante de ordenación para vistas de catálogo en cuadrícula ("muro").
 * Sigue al 100% la estética Leanback y Anti-Slop de Medusa TV.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun CatalogSortButton(
    currentSort: CatalogSortOption,
    onSortSelected: (CatalogSortOption) -> Unit,
    accentColorKey: String,
    isMonochrome: Boolean,
    focusRequester: FocusRequester? = null,
    buttonStyleKey: String = BUTTON_STYLE_ICONS_ONLY,
    options: List<CatalogSortOption> = CatalogSortOption.catalogOptions,
    modifier: Modifier = Modifier
) {
    var showDialog by remember { mutableStateOf(false) }
    var isFocused by remember { mutableStateOf(false) }
    val defaultButtonFocusRequester = remember { FocusRequester() }
    val effectiveFocusRequester = focusRequester ?: defaultButtonFocusRequester
    var shouldRefocusOnDismiss by remember { mutableStateOf(false) }

    LaunchedEffect(showDialog) {
        if (!showDialog && shouldRefocusOnDismiss) {
            shouldRefocusOnDismiss = false
            delay(50)
            runCatching { effectiveFocusRequester.requestFocus() }
            delay(100)
            if (!isFocused) {
                runCatching { effectiveFocusRequester.requestFocus() }
            }
        }
    }

    val focusColor = if (isMonochrome) TextPrimary else TvAccent.getColor(accentColorKey)
    val focusContent = if (isMonochrome) tv.medusa.app.ui.theme.TvPalette.FocusInk else TvAccent.getFocusedContentColor(accentColorKey)
    val isCustomSort = currentSort != CatalogSortOption.DEFAULT

    val contentColor = when {
        isFocused -> focusContent
        isCustomSort -> if (isMonochrome) TextPrimary else focusColor
        else -> tv.medusa.app.ui.theme.TvPalette.TextSoft
    }

    val showIcons = buttonStyleKey != BUTTON_STYLE_TEXT_ONLY
    val showText = buttonStyleKey != BUTTON_STYLE_ICONS_ONLY
    val effectiveShowIcons = if (!showIcons && !showText) true else showIcons
    val iconOnly = effectiveShowIcons && !showText
    val openSortDialog: () -> Unit = {
        shouldRefocusOnDismiss = true
        showDialog = true
    }

    tv.medusa.app.ui.components.MedusaThemedButton(
        onClick = openSortDialog,
        isActive = isCustomSort,
        activeColor = focusColor,
        aquaHeight = tv.medusa.app.ui.theme.TvChipDefaults.Height,
        aquaWidth = if (iconOnly) 40.dp else null,
        aquaPadding = if (iconOnly) PaddingValues(0.dp) else PaddingValues(horizontal = 14.dp),
        classicContainerColor = if (isCustomSort) {
            if (isMonochrome) Color(0x30FFFFFF) else focusColor.copy(alpha = 0.22f)
        } else tv.medusa.app.ui.theme.TvPalette.GlassIdle,
        classicContentColor = if (isCustomSort) (if (isMonochrome) TextPrimary else focusColor) else tv.medusa.app.ui.theme.TvPalette.TextSoft,
        classicFocusedContainerColor = focusColor,
        classicFocusedContentColor = focusContent,
        classicShape = tv.medusa.app.ui.theme.TvChipDefaults.Shape,
        classicPadding = tv.medusa.app.ui.theme.TvChipDefaults.ContentPadding,
        classicButtonBorder = tv.medusa.app.ui.theme.TvChipDefaults.buttonBorder(),
        classicHeight = tv.medusa.app.ui.theme.TvChipDefaults.Height,
        focusRequester = effectiveFocusRequester,
        onFocusChange = { isFocused = it },
        modifier = modifier.handleTouchClick(onClick = openSortDialog)
    ) { tint, focused, isAqua ->
        if (if (isAqua) effectiveShowIcons else showIcons) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Sort,
                contentDescription = stringResource(R.string.sort_dialog_title),
                tint = tint,
                modifier = Modifier.size(if (isAqua) 15.dp else 14.dp)
            )
        }
        if (showText) {
            if (if (isAqua) effectiveShowIcons else showIcons) Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(currentSort.shortLabelRes),
                color = tint,
                style = tv.medusa.app.ui.theme.TvChipDefaults.textStyle,
                fontWeight = if (isAqua && (focused || isCustomSort)) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = tint.copy(alpha = if (focused) 1f else if (isAqua) 0.78f else 0.75f),
                modifier = Modifier.size(14.dp)
            )
        }
    }

    if (showDialog) {
        CatalogSortDialog(
            currentSort = currentSort,
            options = options,
            onSortSelected = {
                onSortSelected(it)
                showDialog = false
            },
            onDismiss = { showDialog = false },
            accentColorKey = accentColorKey,
            isMonochrome = isMonochrome
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun CatalogSortDialog(
    currentSort: CatalogSortOption,
    onSortSelected: (CatalogSortOption) -> Unit,
    onDismiss: () -> Unit,
    accentColorKey: String,
    isMonochrome: Boolean,
    options: List<CatalogSortOption> = CatalogSortOption.catalogOptions
) {
    val view = LocalView.current
    val focusColor = if (isMonochrome) TextPrimary else TvAccent.getColor(accentColorKey)
    val focusContent = if (isMonochrome) tv.medusa.app.ui.theme.TvPalette.FocusInk else TvAccent.getFocusedContentColor(accentColorKey)
    val selectedFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(60)
        runCatching {
            selectedFocusRequester.requestFocus()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        BackHandler {
            onDismiss()
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { keyEvent ->
                    val native = keyEvent.nativeKeyEvent
                    if (native.keyCode == KeyEvent.KEYCODE_BACK || native.keyCode == KeyEvent.KEYCODE_ESCAPE) {
                        if (native.action == KeyEvent.ACTION_UP) {
                            onDismiss()
                        }
                        return@onPreviewKeyEvent true
                    }
                    false
                }
                .background(if (tv.medusa.app.ui.theme.LocalIsAquaTheme.current) Color(0xB8020A14) else Color(0xCC06080E))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(420.dp)
                    .medusaWaterPanel(RoundedCornerShape(20.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { /* Consumir clicks en la tarjeta */ }
                    .padding(24.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Cabecera elegante
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = null,
                            tint = focusColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.sort_dialog_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.sort_dialog_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = tv.medusa.app.ui.theme.TvPalette.TextSecondaryCool
                            )
                        }
                    }

                    // Opciones de ordenación
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        options.forEach { option ->
                            val isSelected = option == currentSort
                            val itemContentColor = if (isSelected) (if (isMonochrome) TextPrimary else focusColor) else tv.medusa.app.ui.theme.TvPalette.TextSoft
                            val onSelectOption: () -> Unit = {
                                view.playSoundEffect(SoundEffectConstants.CLICK)
                                onSortSelected(option)
                            }

                            tv.medusa.app.ui.components.MedusaThemedButton(
                                onClick = onSelectOption,
                                isActive = isSelected,
                                activeColor = if (isMonochrome) TextPrimary else focusColor,
                                aquaShape = RoundedCornerShape(12.dp),
                                aquaHeight = 42.dp,
                                aquaPadding = PaddingValues(horizontal = 14.dp),
                                aquaArrangement = Arrangement.SpaceBetween,
                                classicContainerColor = if (isSelected) (if (isMonochrome) tv.medusa.app.ui.theme.TvPalette.GlassSelected else focusColor.copy(alpha = 0.18f)) else Color(0x10FFFFFF),
                                classicContentColor = itemContentColor,
                                classicFocusedContainerColor = focusColor,
                                classicFocusedContentColor = focusContent,
                                classicShape = RoundedCornerShape(10.dp),
                                classicPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                classicFillMaxWidth = true,
                                classicHorizontalArrangement = Arrangement.SpaceBetween,
                                focusRequester = if (isSelected) selectedFocusRequester else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .handleTouchClick(onClick = onSelectOption)
                            ) { tint, focused, isAqua ->
                                Text(
                                    text = stringResource(option.labelRes),
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected || focused) FontWeight.Bold else FontWeight.Medium,
                                    color = tint
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = if (isAqua && focused) Color.White else if (focused) focusContent else (if (isMonochrome) TextPrimary else focusColor),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
