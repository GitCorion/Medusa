package tv.medusa.app.ui.screens.search

import kotlin.math.abs
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import tv.medusa.app.ui.util.handleTouchClick
import tv.medusa.app.R

import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvIntegratedKeyboard(
    validNextChars: Set<Char>,
    isPredictiveActive: Boolean,
    query: String,
    focusColor: Color,
    focusContentColor: Color,
    onKeyClick: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    initialFocusRequester: FocusRequester? = null,
    upRequester: FocusRequester? = null,
    modifier: Modifier = Modifier
) {
    val keyboardRows = remember { KeyboardDirectionResolver.KEYBOARD_ROWS }
    val allChars = remember { KeyboardDirectionResolver.ALL_CHARS }

    // Requesters para cada tecla individual
    val keyFocusRequesters = remember {
        allChars.associateWith { FocusRequester() }
    }

    // Requesters para botones de acción inferiores
    val spaceFocusRequester = remember { FocusRequester() }
    val backspaceFocusRequester = remember { FocusRequester() }
    val clearFocusRequester = remember { FocusRequester() }

    var currentFocusedChar by remember { mutableStateOf<Char?>('A') }

    // Si no hay restricciones locales calculadas (ej: catálogo vacío o búsqueda remota),
    // no bloqueamos al usuario para permitir escribir libremente.
    val hasNarrowing = isPredictiveActive && validNextChars.isNotEmpty()

    val activeChars = remember(validNextChars, hasNarrowing) {
        if (hasNarrowing) {
            buildSet {
                for (char in validNextChars) {
                    if (char in allChars) add(char)
                    // La Ñ se normaliza a N para la búsqueda, pero debe seguir siendo pulsable.
                    if (char == 'N') add('Ñ')
                }
            }
        } else {
            allChars.toSet()
        }
    }

    val isSpaceEnabled = query.isNotEmpty() && (!hasNarrowing || (' ' in validNextChars))
    val isBackspaceEnabled = query.isNotEmpty()
    val isClearEnabled = query.isNotEmpty()

    val activeActions = remember(isSpaceEnabled, isBackspaceEnabled, isClearEnabled) {
        buildSet {
            if (isSpaceEnabled) add(KeyboardDirectionResolver.ActionKey.SPACE)
            if (isBackspaceEnabled) add(KeyboardDirectionResolver.ActionKey.BACKSPACE)
            if (isClearEnabled) add(KeyboardDirectionResolver.ActionKey.CLEAR)
        }
    }

    // Si la tecla actualmente enfocada deja de estar disponible (ej: tras pulsar una letra),
    // el foco salta automáticamente a la tecla activa más cercana para que NUNCA se pierda.
    LaunchedEffect(activeChars, hasNarrowing) {
        if (hasNarrowing) {
            val focused = currentFocusedChar
            if (focused != null && focused !in activeChars) {
                val currentPos = KeyboardDirectionResolver.KEY_POSITIONS[focused] ?: (0 to 0)
                val nearestChar = activeChars.minByOrNull { char ->
                    val pos = KeyboardDirectionResolver.KEY_POSITIONS[char] ?: (0 to 0)
                    abs(pos.first - currentPos.first) + abs(pos.second - currentPos.second)
                }
                if (nearestChar != null) {
                    delay(30)
                    try {
                        keyFocusRequesters[nearestChar]?.requestFocus()
                        currentFocusedChar = nearestChar
                    } catch (_: Exception) {}
                }
            }
        }
    }

    // Destinos direccionales hacia arriba para botones de acción (memoizados)
    val spaceUpTarget = remember(activeChars) {
        KeyboardDirectionResolver.findNextLetterFromAction(
            KeyboardDirectionResolver.ActionKey.SPACE.col,
            activeChars
        )?.let { keyFocusRequesters[it] } ?: FocusRequester.Default
    }

    val backspaceUpTarget = remember(activeChars) {
        KeyboardDirectionResolver.findNextLetterFromAction(
            KeyboardDirectionResolver.ActionKey.BACKSPACE.col,
            activeChars
        )?.let { keyFocusRequesters[it] } ?: FocusRequester.Default
    }

    val clearUpTarget = remember(activeChars) {
        KeyboardDirectionResolver.findNextLetterFromAction(
            KeyboardDirectionResolver.ActionKey.CLEAR.col,
            activeChars
        )?.let { keyFocusRequesters[it] } ?: FocusRequester.Default
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Filas de Letras y Números (6 columnas)
        for ((rowIndex, row) in keyboardRows.withIndex()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
            ) {
                for (char in row) {
                    val predictiveChar = if (char == 'Ñ') 'N' else char
                    val isEnabled = !hasNarrowing || (predictiveChar in validNextChars)
                    val isInitialTarget = char == 'A' && initialFocusRequester != null
                    val requester = keyFocusRequesters[char]

                    // Resolución direccional precisa guiando el foco hacia las teclas activas más cercanas
                    val rightTarget = if (isEnabled) {
                        KeyboardDirectionResolver.findNextKey(char, KeyboardDirectionResolver.Direction.RIGHT, activeChars)
                            ?.let { keyFocusRequesters[it] } ?: FocusRequester.Default
                    } else FocusRequester.Cancel

                    val leftTarget = if (isEnabled) {
                        KeyboardDirectionResolver.findNextKey(char, KeyboardDirectionResolver.Direction.LEFT, activeChars)
                            ?.let { keyFocusRequesters[it] } ?: FocusRequester.Cancel
                    } else FocusRequester.Cancel

                    val upTarget = if (isEnabled) {
                        if (rowIndex == 0 && upRequester != null) {
                            upRequester
                        } else {
                            KeyboardDirectionResolver.findNextKey(char, KeyboardDirectionResolver.Direction.UP, activeChars)
                                ?.let { keyFocusRequesters[it] } ?: FocusRequester.Default
                        }
                    } else FocusRequester.Cancel

                    val downTarget = if (isEnabled) {
                        val nextLetter = KeyboardDirectionResolver.findNextKey(char, KeyboardDirectionResolver.Direction.DOWN, activeChars)
                        if (nextLetter != null) {
                            keyFocusRequesters[nextLetter] ?: FocusRequester.Cancel
                        } else {
                            when (KeyboardDirectionResolver.findNextActionKey(char, activeActions)) {
                                KeyboardDirectionResolver.ActionKey.SPACE -> spaceFocusRequester
                                KeyboardDirectionResolver.ActionKey.BACKSPACE -> backspaceFocusRequester
                                KeyboardDirectionResolver.ActionKey.CLEAR -> clearFocusRequester
                                null -> FocusRequester.Cancel
                            }
                        }
                    } else FocusRequester.Cancel

                    TvKeyButton(
                        text = char.toString(),
                        isEnabled = isEnabled,
                        focusColor = focusColor,
                        focusContentColor = focusContentColor,
                        rightRequester = rightTarget,
                        leftRequester = leftTarget,
                        upRequester = upTarget,
                        downRequester = downTarget,
                        onClick = { onKeyClick(char) },
                        onFocused = { currentFocusedChar = char },
                        modifier = Modifier
                            .size(width = 48.dp, height = 48.dp)
                            .then(if (requester != null) Modifier.focusRequester(requester) else Modifier)
                            .then(if (isInitialTarget) Modifier.focusRequester(initialFocusRequester) else Modifier)
                    )
                }
            }
        }

        // Fila de Acciones: Espacio, Borrar, Limpiar
        val isAquaKb = tv.medusa.app.ui.theme.LocalIsAquaTheme.current
        val kbActionShape = RoundedCornerShape(if (isAquaKb) 10.dp else 8.dp)
        val kbActionColors = ButtonDefaults.colors(
            containerColor = if (isAquaKb) Color(0x88082236) else Color(0xFF141B26),
            contentColor = if (isAquaKb) Color(0xFFD6F7FF) else tv.medusa.app.ui.theme.TvPalette.TextSoft,
            focusedContainerColor = if (isAquaKb) Color(0xAA00B4D8) else focusColor,
            focusedContentColor = if (isAquaKb) Color.White else focusContentColor,
            disabledContainerColor = if (isAquaKb) Color(0x3D081D2E) else Color(0xFF10121A).copy(alpha = 0.35f),
            disabledContentColor = if (isAquaKb) Color(0x998BB2C4) else Color(0xFFA39E93)
        )
        val kbActionBorder = ButtonDefaults.border(
            border = if (isAquaKb) Border(BorderStroke(0.85.dp, Color(0x368BFFFF)), shape = kbActionShape) else Border.None,
            focusedBorder = if (isAquaKb) Border(BorderStroke(1.2.dp, Color(0xE6FFFFFF)), shape = kbActionShape) else Border.None,
            disabledBorder = if (isAquaKb) Border(BorderStroke(0.6.dp, Color(0x208BFFFF)), shape = kbActionShape) else Border.None
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
        ) {
            // Espacio
            Button(
                onClick = { onKeyClick(' ') },
                enabled = isSpaceEnabled,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                shape = ButtonDefaults.shape(kbActionShape),
                scale = ButtonDefaults.scale(focusedScale = 1.06f),
                colors = kbActionColors,
                border = kbActionBorder,
                modifier = Modifier
                    .handleTouchClick(enabled = isSpaceEnabled) { onKeyClick(' ') }
                    .weight(1.2f)
                    .height(48.dp)
                    .focusRequester(spaceFocusRequester)
                    .focusProperties {
                        canFocus = isSpaceEnabled
                        up = spaceUpTarget
                        left = FocusRequester.Cancel
                        right = when {
                            isBackspaceEnabled -> backspaceFocusRequester
                            isClearEnabled -> clearFocusRequester
                            else -> FocusRequester.Default
                        }
                        down = FocusRequester.Cancel
                    }
                    .alpha(if (isSpaceEnabled) 1f else 0.72f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SpaceBar,
                        contentDescription = stringResource(R.string.keyboard_space),
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.keyboard_space_label),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            // Borrar
            Button(
                onClick = onBackspace,
                enabled = isBackspaceEnabled,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                shape = ButtonDefaults.shape(kbActionShape),
                scale = ButtonDefaults.scale(focusedScale = 1.06f),
                colors = kbActionColors,
                border = kbActionBorder,
                modifier = Modifier
                    .handleTouchClick(enabled = isBackspaceEnabled) { onBackspace() }
                    .weight(1.0f)
                    .height(48.dp)
                    .focusRequester(backspaceFocusRequester)
                    .focusProperties {
                        canFocus = isBackspaceEnabled
                        up = backspaceUpTarget
                        left = if (isSpaceEnabled) spaceFocusRequester else FocusRequester.Cancel
                        right = if (isClearEnabled) clearFocusRequester else FocusRequester.Default
                        down = FocusRequester.Cancel
                    }
                    .alpha(if (isBackspaceEnabled) 1f else 0.72f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                        contentDescription = stringResource(R.string.keyboard_delete),
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.keyboard_delete_label),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            // Limpiar
            Button(
                onClick = onClear,
                enabled = isClearEnabled,
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                shape = ButtonDefaults.shape(kbActionShape),
                scale = ButtonDefaults.scale(focusedScale = 1.06f),
                colors = kbActionColors,
                border = kbActionBorder,
                modifier = Modifier
                    .handleTouchClick(enabled = isClearEnabled) { onClear() }
                    .weight(0.9f)
                    .height(48.dp)
                    .focusRequester(clearFocusRequester)
                    .focusProperties {
                        canFocus = isClearEnabled
                        up = clearUpTarget
                        left = when {
                            isBackspaceEnabled -> backspaceFocusRequester
                            isSpaceEnabled -> spaceFocusRequester
                            else -> FocusRequester.Cancel
                        }
                        right = FocusRequester.Default
                        down = FocusRequester.Cancel
                    }
                    .alpha(if (isClearEnabled) 1f else 0.72f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Clear,
                        contentDescription = stringResource(R.string.keyboard_clear),
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = stringResource(R.string.keyboard_clear_label),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvKeyButton(
    text: String,
    isEnabled: Boolean,
    focusColor: Color,
    focusContentColor: Color,
    rightRequester: FocusRequester,
    leftRequester: FocusRequester,
    upRequester: FocusRequester,
    downRequester: FocusRequester,
    onClick: () -> Unit,
    onFocused: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isAqua = tv.medusa.app.ui.theme.LocalIsAquaTheme.current
    val keyShape = RoundedCornerShape(if (isAqua) 10.dp else 7.dp)

    Button(
        onClick = onClick,
        enabled = isEnabled,
        contentPadding = PaddingValues(0.dp),
        shape = ButtonDefaults.shape(keyShape),
        scale = ButtonDefaults.scale(focusedScale = 1.12f),
        colors = ButtonDefaults.colors(
            containerColor = if (isAqua) Color(0x78092338) else Color(0xFF10131B),
            contentColor = if (isAqua) Color(0xFFE6FAFF) else Color(0xFFF1EDE6),
            focusedContainerColor = if (isAqua) Color(0xAA00B4D8) else focusColor,
            focusedContentColor = if (isAqua) Color.White else focusContentColor,
            disabledContainerColor = if (isAqua) Color(0x38081C2C) else Color(0xFF0F111A).copy(alpha = 0.35f),
            disabledContentColor = if (isAqua) Color(0x888BB2C4) else Color(0xFFA1A1AA)
        ),
        border = ButtonDefaults.border(
            border = Border(
                border = BorderStroke(if (isAqua) 0.85.dp else 0.75.dp, if (isAqua) Color(0x308BFFFF) else Color(0x1CFFFFFF)),
                shape = keyShape
            ),
            focusedBorder = if (isAqua) {
                Border(border = BorderStroke(1.25.dp, Color(0xE6FFFFFF)), shape = keyShape)
            } else Border.None,
            disabledBorder = if (isAqua) {
                Border(border = BorderStroke(0.55.dp, Color(0x188BFFFF)), shape = keyShape)
            } else Border.None
        ),
        modifier = modifier
            .handleTouchClick(enabled = isEnabled) { onClick() }
            .focusProperties {
                canFocus = isEnabled
                right = rightRequester
                left = leftRequester
                up = upRequester
                down = downRequester
            }
            .onFocusChanged { if (it.isFocused) onFocused() }
            .alpha(if (isEnabled) 1f else 0.55f)
    ) {
        Box(
            modifier = Modifier.size(width = 48.dp, height = 48.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
