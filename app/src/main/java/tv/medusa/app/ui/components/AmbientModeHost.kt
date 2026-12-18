package tv.medusa.app.ui.components

import android.os.SystemClock
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import tv.medusa.app.R
import tv.medusa.app.data.local.db.AppDatabase
import tv.medusa.app.domain.model.MediaItem
import tv.medusa.app.domain.model.MediaSource
import tv.medusa.app.ui.theme.AbyssVoid
import tv.medusa.app.ui.theme.TextPrimary
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.util.MotionPrefs
import tv.medusa.app.util.AppForeground
import tv.medusa.app.util.toOptimizedMediaItem

object AmbientActivityTracker {
    private val _lastInteractionElapsedMs = MutableStateFlow(SystemClock.elapsedRealtime())
    val lastInteractionElapsedMs: StateFlow<Long> = _lastInteractionElapsedMs.asStateFlow()

    @Volatile
    var isActiveScreen: Boolean = false

    @Volatile
    private var suppressWakeKeyCode: Int? = null

    fun touch() {
        _lastInteractionElapsedMs.value = SystemClock.elapsedRealtime()
    }

    /**
     * When the OLED ambient overlay is active, consumes the wake-up key event (DOWN + UP)
     * so waking the screensaver never triggers an accidental click or navigation underneath.
     */
    fun consumeKeyEventIfActive(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_DOWN && isActiveScreen) {
            isActiveScreen = false
            suppressWakeKeyCode = event.keyCode
            touch()
            return true
        }
        val suppressed = suppressWakeKeyCode
        if (suppressed != null && event.keyCode == suppressed) {
            if (event.action == android.view.KeyEvent.ACTION_UP) {
                suppressWakeKeyCode = null
            }
            touch()
            return true
        }
        touch()
        return false
    }
}

private const val AMBIENT_IDLE_TIMEOUT_MS = 5L * 60L * 1000L
private const val AMBIENT_SLIDE_DURATION_MS = 12_000L

/**
 * OLED-friendly idle showcase rotating library backdrops and ClearLogos after sustained UI inactivity.
 * Never activates while active video playback is running. Zero real-time blur.
 */
@Composable
fun AmbientModeHost(
    enabled: Boolean,
    jellyfinServerUrl: String,
    jellyfinToken: String,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val lastInteractionMs by AmbientActivityTracker.lastInteractionElapsedMs.collectAsStateWithLifecycle()
    val reduceMotion = MotionPrefs.reduceMotion(context)

    var isAmbientActive by remember { mutableStateOf(false) }
    var slides by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var slideIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(enabled, lastInteractionMs, jellyfinServerUrl, jellyfinToken) {
        if (!enabled || jellyfinServerUrl.isBlank() || jellyfinToken.isBlank()) {
            isAmbientActive = false
            return@LaunchedEffect
        }
        isAmbientActive = false
        while (true) {
            val elapsed = SystemClock.elapsedRealtime() - lastInteractionMs
            if (elapsed >= AMBIENT_IDLE_TIMEOUT_MS) {
                if (AppForeground.isVisible && !AppForeground.isPlaybackActive) {
                    isAmbientActive = true
                    break
                } else {
                    // Playback or background active: re-check later without forcing showcase
                    delay(30_000L)
                }
            } else {
                val remaining = (AMBIENT_IDLE_TIMEOUT_MS - elapsed).coerceAtLeast(1_000L)
                delay(remaining.coerceAtMost(30_000L))
            }
        }
    }

    LaunchedEffect(isAmbientActive, jellyfinServerUrl, jellyfinToken) {
        if (!isAmbientActive) {
            slides = emptyList()
            slideIndex = 0
            return@LaunchedEffect
        }
        val candidates = withContext(Dispatchers.IO) {
            runCatching {
                val dao = AppDatabase.getDatabase(context.applicationContext).jellyfinDao()
                dao.getAllCatalog()
                    .filter { !it.backdropImageTag.isNullOrBlank() }
                    .shuffled()
                    .take(24)
                    .map { it.toOptimizedMediaItem(jellyfinServerUrl, jellyfinToken, MediaSource.JELLYFIN) }
            }.getOrDefault(emptyList())
        }
        slides = candidates
        slideIndex = 0
        if (candidates.size > 1) {
            while (true) {
                delay(AMBIENT_SLIDE_DURATION_MS)
                if (AppForeground.isPlaybackActive) {
                    isAmbientActive = false
                    break
                }
                slideIndex = (slideIndex + 1) % candidates.size
            }
        }
    }

    val showAmbientOverlay = isAmbientActive && slides.isNotEmpty() && !AppForeground.isPlaybackActive
    LaunchedEffect(showAmbientOverlay) {
        AmbientActivityTracker.isActiveScreen = showAmbientOverlay
    }

    Box(modifier = Modifier.fillMaxSize()) {
        content()

        AnimatedVisibility(
            visible = showAmbientOverlay,
            enter = fadeIn(tween(if (reduceMotion) 0 else 700)),
            exit = fadeOut(tween(if (reduceMotion) 0 else 320))
        ) {
            BackHandler(enabled = true) {
                AmbientActivityTracker.touch()
                isAmbientActive = false
            }

            val currentItem = slides.getOrElse(slideIndex) { slides.first() }
            // Subtle pixel-shift every slide to avoid static OLED burn-in on clock/logo corners
            val shiftY = ((slideIndex % 3) - 1) * 8f

            var timeText by remember(slideIndex) {
                mutableStateOf(DateFormat.getTimeFormat(context).format(Date()))
            }
            LaunchedEffect(isAmbientActive) {
                while (isAmbientActive) {
                    timeText = DateFormat.getTimeFormat(context).format(Date())
                    delay(15_000L)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AbyssVoid)
                    .focusable()
                    .onKeyEvent {
                        AmbientActivityTracker.touch()
                        isAmbientActive = false
                        true
                    }
                    .pointerInput(Unit) {
                        detectTapGestures {
                            AmbientActivityTracker.touch()
                            isAmbientActive = false
                        }
                    }
            ) {
                AnimatedContent(
                    targetState = currentItem,
                    transitionSpec = {
                        fadeIn(tween(if (reduceMotion) 0 else 900)) togetherWith
                            fadeOut(tween(if (reduceMotion) 0 else 700))
                    },
                    label = "ambientSlide"
                ) { item ->
                    var logoFailed by remember(item.id, item.logoUrl) { mutableStateOf(false) }

                    Box(modifier = Modifier.fillMaxSize()) {
                        if (!item.backdropUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = item.backdropUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = 0.68f }
                            )
                        }

                        // Cinematic edge vignette to #04060A
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color(0x5504060A),
                                        0.55f to Color(0x3304060A),
                                        1.0f to Color(0xF504060A)
                                    )
                                )
                        )

                        // Top-right subtle OLED-safe wall clock
                        Text(
                            text = timeText,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Light,
                                fontFeatureSettings = "tnum"
                            ),
                            color = TextPrimary.copy(alpha = 0.85f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 42.dp, end = 54.dp)
                                .graphicsLayer { translationY = shiftY }
                        )

                        // Bottom-left artwork title / ClearLogo + hint
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = 54.dp, vertical = 42.dp)
                                .graphicsLayer { translationY = shiftY }
                        ) {
                            Column(
                                modifier = Modifier.widthIn(max = 540.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!item.logoUrl.isNullOrBlank() && !logoFailed) {
                                    AsyncImage(
                                        model = item.logoUrl,
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Fit,
                                        alignment = Alignment.CenterStart,
                                        onError = { logoFailed = true },
                                        modifier = Modifier
                                            .heightIn(max = 84.dp)
                                            .widthIn(max = 380.dp)
                                    )
                                } else {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.displayMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = TextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                val isSeries = item.type.equals("Series", ignoreCase = true) ||
                                    item.type.equals("Episode", ignoreCase = true)
                                val typeLabel = stringResource(if (isSeries) R.string.type_series else R.string.type_movie)
                                val meta = buildList {
                                    add(typeLabel)
                                    item.year?.let { add(it.toString()) }
                                    item.rating?.takeIf { it > 0f }?.let {
                                        add(String.format(java.util.Locale.US, "★ %.1f", it))
                                    }
                                }.joinToString("  •  ")
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Text(
                                text = stringResource(R.string.ambient_screensaver_hint),
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary.copy(alpha = 0.72f)
                            )
                        }
                    }
                }
            }
        }
    }
}
