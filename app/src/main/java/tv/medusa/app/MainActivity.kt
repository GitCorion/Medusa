package tv.medusa.app

import android.app.Activity
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.SoundEffectConstants
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.compose.foundation.focusGroup
import tv.medusa.app.data.local.ACCENT_WHITE
import tv.medusa.app.data.local.INDICATOR_THEME_MONOCHROME
import tv.medusa.app.data.local.PLATFORM_LOGO_MONOCHROME
import tv.medusa.app.data.local.UserPreferencesRepository
import tv.medusa.app.data.remote.NetworkClientFactory
import tv.medusa.app.data.remote.update.AppUpdateManager
import tv.medusa.app.ui.theme.AbyssSurface
import tv.medusa.app.ui.theme.AbyssVoid
import tv.medusa.app.ui.theme.LocalAccentColor
import tv.medusa.app.ui.theme.LocalButtonStyle
import tv.medusa.app.ui.theme.LocalAppWindowSize
import tv.medusa.app.ui.theme.rememberAppWindowSize
import tv.medusa.app.ui.theme.LocalIndicatorTheme
import tv.medusa.app.ui.theme.LocalIsMonochromeTheme
import tv.medusa.app.ui.theme.TextSecondary
import tv.medusa.app.ui.theme.TvAccent
import tv.medusa.app.ui.theme.TvChipDefaults
import tv.medusa.app.ui.theme.TvCornerRadius
import tv.medusa.app.ui.theme.TvPalette
import tv.medusa.app.ui.theme.LocalPlatformLogoStyle
import tv.medusa.app.ui.util.handleTouchClick
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import dagger.hilt.android.AndroidEntryPoint
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.NonInteractiveSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tv.medusa.app.R
import tv.medusa.app.ui.screens.medusa.MedusaScreen
import tv.medusa.app.ui.screens.brand.BrandScreen
import tv.medusa.app.ui.screens.detail.DetailScreen
import tv.medusa.app.ui.screens.favorites.FavoritesScreen
import tv.medusa.app.ui.screens.genre.GenreScreen
import tv.medusa.app.ui.screens.home.HomeScreen
import tv.medusa.app.ui.screens.person.PersonScreen
import tv.medusa.app.ui.screens.seasonal.SeasonalScreen
import tv.medusa.app.ui.screens.player.PlayerScreen
import tv.medusa.app.ui.screens.search.SearchScreen
import tv.medusa.app.ui.screens.settings.SettingsScreen
import tv.medusa.app.ui.components.contextmenu.ContextMenuController
import tv.medusa.app.ui.components.contextmenu.ContextMenuHost
import tv.medusa.app.ui.components.contextmenu.MediaActionHandler
import tv.medusa.app.ui.theme.MedusaTheme
import tv.medusa.app.util.AppForeground
import tv.medusa.app.util.MedusaDeepLink
import tv.medusa.app.data.repository.MediaRepository
import tv.medusa.app.ui.theme.TextPrimary

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @javax.inject.Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository

    @javax.inject.Inject
    lateinit var mediaActionHandler: MediaActionHandler

    @javax.inject.Inject
    lateinit var mediaRepository: MediaRepository

    private var pendingDeepLink by mutableStateOf<MedusaDeepLink?>(null)
    private var isNavigationSoundEnabled = true
    private var lastNavSoundTimestamp = 0L
    private var isSelectLongPressActive = false

    @OptIn(ExperimentalTvMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            userPreferencesRepository.navigationSoundEnabled.collect { enabled ->
                isNavigationSoundEnabled = enabled
            }
        }
        NetworkClientFactory.initCache(applicationContext)

        extractDeepLink(intent)?.let {
            pendingDeepLink = it
        }

        val isLowResourceTv = tv.medusa.app.util.DeviceUtils.isLowResourceDevice(applicationContext)
        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        val imageDispatcher = kotlinx.coroutines.Dispatchers.IO.limitedParallelism(if (isLowResourceTv) 2 else 4)
        val imageLoader = coil.ImageLoader.Builder(applicationContext)
            .okHttpClient { NetworkClientFactory.okHttpClient }
            .dispatcher(imageDispatcher)
            .allowRgb565(isLowResourceTv)
            .memoryCache {
                coil.memory.MemoryCache.Builder(applicationContext)
                    .maxSizePercent(if (isLowResourceTv) 0.08 else 0.14)
                    .build()
            }
            .diskCache {
                // Catálogos grandes: 1 GB permite conservar miles de pósters/backdrops y evita
                // re-descargar carátulas cada vez que se abre el especial o se reinicia la TV.
                coil.disk.DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(1024L * 1024 * 1024)
                    .build()
            }
            .respectCacheHeaders(false)
            .allowHardware(true)
            .crossfade(false)
            .build()
        coil.Coil.setImageLoader(imageLoader)

        setContent {
            val userPrefsRepo = userPreferencesRepository
            val currentPrefs by userPrefsRepo.userPreferencesFlow.collectAsStateWithLifecycle(initialValue = null)

            val prefs = currentPrefs
            if (prefs == null) {
                // Fondo neutro mientras se cargan las preferencias de almacenamiento para evitar el parpadeo de onboarding
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(AbyssVoid)
                )
                return@setContent
            }

            val isMonochrome = prefs.isMonochrome
            val isAqua = prefs.isAqua
            val indicatorTheme = if (isMonochrome) INDICATOR_THEME_MONOCHROME else prefs.indicatorTheme
            val platformLogoStyle = if (isMonochrome) PLATFORM_LOGO_MONOCHROME else prefs.platformLogoStyle

            val accentColor = if (isMonochrome) ACCENT_WHITE else prefs.accentColor

            MedusaTheme(accentColorKey = accentColor, isMonochrome = isMonochrome) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = RectangleShape,
                    colors = NonInteractiveSurfaceDefaults.colors(
                        containerColor = if (isAqua) tv.medusa.app.ui.components.MedusaWaterPalette.DeepestAbyss else AbyssVoid
                    )
                ) {
                    CompositionLocalProvider(
                        LocalIsMonochromeTheme provides isMonochrome,
                        tv.medusa.app.ui.theme.LocalIsAquaTheme provides isAqua,
                        LocalIndicatorTheme provides indicatorTheme,
                        LocalPlatformLogoStyle provides platformLogoStyle,
                        LocalAccentColor provides accentColor,
                        LocalButtonStyle provides prefs.buttonStyle,
                        LocalAppWindowSize provides rememberAppWindowSize()
                    ) {
                        tv.medusa.app.ui.components.AmbientModeHost(
                            enabled = prefs.ambientScreensaverEnabled,
                            jellyfinServerUrl = prefs.jellyfinServerUrl,
                            jellyfinToken = prefs.jellyfinAccessToken
                        ) {
                            MedusaApp(
                                pendingDeepLink = pendingDeepLink,
                                onDeepLinkConsumed = { pendingDeepLink = null },
                                resolveResumeItemId = {
                                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        runCatching {
                                            mediaRepository.getContinueWatchingLocal(limit = 1)
                                                .firstOrNull()?.id
                                        }.getOrNull()
                                    }
                                },
                                mediaActionHandler = mediaActionHandler
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLink(intent)?.let {
            pendingDeepLink = it
        }
    }

    override fun onStart() {
        super.onStart()
        // El trabajo de fondo (enriquecido de metadatos) baja su ritmo mientras hay app delante.
        AppForeground.isVisible = true
    }

    override fun onStop() {
        AppForeground.isVisible = false
        tv.medusa.app.util.SeasonalAudioManager.release()
        tv.medusa.app.util.ThemeSongPlayerManager.release()
        super.onStop()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        tv.medusa.app.ui.components.AmbientActivityTracker.touch()
    }

    // ComponentActivity.dispatchKeyEvent está marcado como RestrictedApi para consumidores
    // externos; sobrescribirlo aquí es intencional para gestionar el mando de TV.
    @android.annotation.SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (tv.medusa.app.ui.components.AmbientActivityTracker.consumeKeyEventIfActive(event)) {
            return true
        }
        val isSelectKey = event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                event.keyCode == KeyEvent.KEYCODE_ENTER ||
                event.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                event.keyCode == KeyEvent.KEYCODE_BUTTON_A

        if (isSelectKey) {
            val isLongPress = event.isLongPress || event.repeatCount > 0 || (event.eventTime - event.downTime >= 350L)
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (isLongPress) {
                    isSelectLongPressActive = true
                }
            } else if (event.action == KeyEvent.ACTION_UP) {
                if (isSelectLongPressActive || (event.eventTime - event.downTime >= 350L)) {
                    isSelectLongPressActive = false
                    // Consumir el UP de una pulsación larga para que no se interprete como clic al soltar
                    return true
                }
            }
        }

        if (event.action == KeyEvent.ACTION_DOWN && isNavigationSoundEnabled) {
            val soundEffect = when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> SoundEffectConstants.NAVIGATION_UP
                KeyEvent.KEYCODE_DPAD_DOWN -> SoundEffectConstants.NAVIGATION_DOWN
                KeyEvent.KEYCODE_DPAD_LEFT -> SoundEffectConstants.NAVIGATION_LEFT
                KeyEvent.KEYCODE_DPAD_RIGHT -> SoundEffectConstants.NAVIGATION_RIGHT
                else -> null
            }
            if (soundEffect != null) {
                val now = SystemClock.uptimeMillis()
                if (event.repeatCount == 0 || (now - lastNavSoundTimestamp >= 120L)) {
                    lastNavSoundTimestamp = now
                    window?.decorView?.playSoundEffect(soundEffect)
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun extractDeepLink(intent: Intent?): MedusaDeepLink? {
        if (intent == null) return null
        intent.getStringExtra("playItemId")?.takeIf { it.isNotBlank() }?.let { raw ->
            MedusaDeepLink.validateItemId(raw)?.let { return MedusaDeepLink.Player(it) }
        }
        return MedusaDeepLink.fromUri(intent.data)
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun MedusaApp(
    pendingDeepLink: MedusaDeepLink? = null,
    onDeepLinkConsumed: () -> Unit = {},
    resolveResumeItemId: suspend () -> String? = { null },
    mediaActionHandler: MediaActionHandler
) {
    val navController = rememberNavController()
    val startDestination = "home"
    val contextMenuController = remember { ContextMenuController() }
    val isMonochrome = tv.medusa.app.ui.theme.LocalIsMonochromeTheme.current
    val accentColor = tv.medusa.app.ui.theme.LocalAccentColor.current
    var pendingDiscoverFilter by remember { mutableStateOf<MedusaDeepLink.Discover?>(null) }
    var pendingSearchQuery by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pendingDeepLink) {
        val link = pendingDeepLink ?: return@LaunchedEffect
        delay(300L)
        when (link) {
            is MedusaDeepLink.Player -> {
                Log.i("MainActivity", "DeepLink -> player/${link.itemId}")
                navController.navigate("player/${link.itemId}")
            }
            is MedusaDeepLink.Detail -> {
                Log.i("MainActivity", "DeepLink -> detail/${link.itemId}")
                navController.navigate("detail/${link.itemId}")
            }
            is MedusaDeepLink.Discover -> {
                Log.i("MainActivity", "DeepLink -> discover format=${link.format} tags=${link.tags}")
                pendingDiscoverFilter = link
                navController.navigate("medusa") { launchSingleTop = true }
            }
            is MedusaDeepLink.Search -> {
                Log.i("MainActivity", "DeepLink -> search (len=${link.query.length})")
                pendingSearchQuery = link.query
                navController.navigate("search") { launchSingleTop = true }
            }
            MedusaDeepLink.Resume -> {
                val resumeId = resolveResumeItemId()
                if (!resumeId.isNullOrBlank()) {
                    Log.i("MainActivity", "DeepLink -> resume player/$resumeId")
                    navController.navigate("player/$resumeId")
                } else {
                    Log.i("MainActivity", "DeepLink -> resume (nothing in progress)")
                }
            }
        }
        onDeepLinkConsumed()
    }

    val context = LocalContext.current
    val appUpdateManager = remember { AppUpdateManager(context.applicationContext) }
    val updateInfo by AppUpdateManager.updateInfo.collectAsStateWithLifecycle()
    val isDownloading by AppUpdateManager.isDownloading.collectAsStateWithLifecycle()
    val downloadProgress by AppUpdateManager.downloadProgress.collectAsStateWithLifecycle()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val isOnPlayerScreen = navBackStackEntry?.destination?.route?.startsWith("player/") == true

    var showUpdateBanner by remember { mutableStateOf(false) }
    var updateDismissed by remember { mutableStateOf(false) }
    val updateButtonFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        // El manifiesto OTA publicado en el repositorio se consulta siempre: de él dependen
        // el kill-switch y la versión mínima soportada, que aplican a todas las instalaciones.
        appUpdateManager.checkAutomatically()
        // El kill-switch no puede depender solo del arranque: un proceso que lleva días
        // abierto debe enterarse de una revocación sin reiniciarse.
        while (true) {
            delay(30L * 60 * 1000)
            appUpdateManager.checkForUpdates()
        }
    }

    LaunchedEffect(updateInfo, isOnPlayerScreen) {
        val info = updateInfo
        val forced = info?.isForceUpdate == true
        val enforcedEverywhere = info?.isKillSwitch == true || forced
        // El kill-switch y la actualización obligatoria se aplican siempre.
        // Los avisos opcionales nunca interrumpen la reproducción: se muestran al volver al menú.
        if (info?.hasUpdate == true &&
            (enforcedEverywhere || (BuildConfig.ENABLE_IN_APP_UPDATER && !updateDismissed && !isOnPlayerScreen))
        ) {
            showUpdateBanner = true
        }
    }

    // Kill-switch y actualización obligatoria: diálogo no descartable; Atrás cierra la app.
    val isForceUpdate = updateInfo?.isForceUpdate == true
    val isKillSwitch = updateInfo?.isKillSwitch == true
    val isUpdateDialogVisible = showUpdateBanner &&
        updateInfo?.hasUpdate == true &&
        (isForceUpdate || (!updateDismissed && !isOnPlayerScreen))

    LaunchedEffect(isUpdateDialogVisible) {
        if (isUpdateDialogVisible) {
            delay(200)
            runCatching { updateButtonFocusRequester.requestFocus() }
        }
    }

    BackHandler(enabled = isUpdateDialogVisible) {
        if (!isForceUpdate) {
            showUpdateBanner = false
            updateDismissed = true
        } else {
            (context as? Activity)?.finish()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ContextMenuHost(
            controller = contextMenuController,
            actionHandler = mediaActionHandler,
            accentColorKey = accentColor,
            isMonochrome = isMonochrome,
            onPlayMedia = { itemId ->
                navController.navigate("player/$itemId")
            },
            onDetailMedia = { itemId ->
                navController.navigate("detail/$itemId")
            }
        ) {
            val navigateToTopTab: (String) -> Unit = { route ->
                if (route == "home") {
                    navController.navigate("home") {
                        popUpTo("home") { inclusive = false }
                        launchSingleTop = true
                    }
                } else {
                    navController.navigate(route) {
                        popUpTo(navController.graph.startDestinationId) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            }

            NavHost(
                navController = navController,
                startDestination = startDestination
            ) {
        composable("home") {
            HomeScreen(
                onPlayMedia = { itemId ->
                    navController.navigate("player/$itemId")
                },
                onDetailMedia = { itemId ->
                    navController.navigate("detail/$itemId")
                },
                onOpenSettings = { navigateToTopTab("settings") },
                onOpenSearch = { navigateToTopTab("search") },
                onOpenFavorites = { navigateToTopTab("favorites") },
                onOpenBrand = { brandId ->
                    navController.navigate("brand/$brandId")
                },
                onOpenGenre = { genreName ->
                    navController.navigate("genre/$genreName")
                },
                onOpenSeasonal = { eventId ->
                    navController.navigate("seasonal/$eventId")
                },
                onOpenMedusa = { navigateToTopTab("medusa") }
            )
        }

        composable("medusa") {
            MedusaScreen(
                onNavigateHome = { navigateToTopTab("home") },
                onOpenFavorites = { navigateToTopTab("favorites") },
                onOpenSearch = { navigateToTopTab("search") },
                onOpenSettings = { navigateToTopTab("settings") },
                onPlayMedia = { itemId ->
                    navController.navigate("player/$itemId")
                },
                onDetailMedia = { itemId ->
                    navController.navigate("detail/$itemId")
                },
                pendingDiscoverFilter = pendingDiscoverFilter,
                onDiscoverFilterConsumed = { pendingDiscoverFilter = null }
            )
        }

        composable("favorites") {
            FavoritesScreen(
                onBack = {
                    navController.popBackStack()
                },
                onPlayMedia = { itemId ->
                    navController.navigate("player/$itemId")
                },
                onDetailMedia = { itemId ->
                    navController.navigate("detail/$itemId")
                },
                onOpenPerson = { personKey ->
                    navController.navigate("person/${android.net.Uri.encode(personKey)}")
                },
                onNavigateHome = { navigateToTopTab("home") },
                onOpenMedusa = { navigateToTopTab("medusa") },
                onOpenSearch = { navigateToTopTab("search") },
                onOpenSettings = { navigateToTopTab("settings") }
            )
        }

        composable("search") {
            SearchScreen(
                onBack = {
                    navController.popBackStack()
                },
                onPlayMedia = { itemId ->
                    navController.navigate("player/$itemId")
                },
                onDetailMedia = { itemId ->
                    navController.navigate("detail/$itemId")
                },
                onOpenPerson = { personKey ->
                    navController.navigate("person/${android.net.Uri.encode(personKey)}")
                },
                onNavigateHome = { navigateToTopTab("home") },
                onOpenMedusa = { navigateToTopTab("medusa") },
                onOpenFavorites = { navigateToTopTab("favorites") },
                onOpenSettings = { navigateToTopTab("settings") },
                pendingSearchQuery = pendingSearchQuery,
                onSearchQueryConsumed = { pendingSearchQuery = null }
            )
        }

        composable(
            route = "brand/{brandId}",
            arguments = listOf(navArgument("brandId") { type = NavType.StringType })
        ) { backStackEntry ->
            val brandId = backStackEntry.arguments?.getString("brandId") ?: "netflix"
            BrandScreen(
                brandId = brandId,
                onBack = {
                    navController.popBackStack()
                },
                onPlayMedia = { itemId ->
                    navController.navigate("player/$itemId")
                },
                onDetailMedia = { itemId ->
                    navController.navigate("detail/$itemId")
                },
                onNavigateHome = { navigateToTopTab("home") },
                onOpenMedusa = { navigateToTopTab("medusa") },
                onOpenFavorites = { navigateToTopTab("favorites") },
                onOpenSearch = { navigateToTopTab("search") },
                onOpenSettings = { navigateToTopTab("settings") }
            )
        }

        composable(
            route = "genre/{genreName}",
            arguments = listOf(navArgument("genreName") { type = NavType.StringType })
        ) { backStackEntry ->
            val genreName = backStackEntry.arguments?.getString("genreName") ?: "Acción"
            GenreScreen(
                genreName = genreName,
                onBack = {
                    navController.popBackStack()
                },
                onPlayMedia = { itemId ->
                    navController.navigate("player/$itemId")
                },
                onDetailMedia = { itemId ->
                    navController.navigate("detail/$itemId")
                },
                onNavigateHome = { navigateToTopTab("home") },
                onOpenMedusa = { navigateToTopTab("medusa") },
                onOpenFavorites = { navigateToTopTab("favorites") },
                onOpenSearch = { navigateToTopTab("search") },
                onOpenSettings = { navigateToTopTab("settings") }
            )
        }

        composable(
            route = "seasonal/{eventId}",
            arguments = listOf(navArgument("eventId") { type = NavType.StringType })
        ) { backStackEntry ->
            val eventId = backStackEntry.arguments?.getString("eventId") ?: "halloween"
            SeasonalScreen(
                eventId = eventId,
                onBack = {
                    navController.popBackStack()
                },
                onPlayMedia = { itemId ->
                    navController.navigate("player/$itemId")
                },
                onDetailMedia = { itemId ->
                    navController.navigate("detail/$itemId")
                },
                onNavigateHome = { navigateToTopTab("home") },
                onOpenMedusa = { navigateToTopTab("medusa") },
                onOpenFavorites = { navigateToTopTab("favorites") },
                onOpenSearch = { navigateToTopTab("search") },
                onOpenSettings = { navigateToTopTab("settings") }
            )
        }

        composable(
            route = "detail/{itemId}",
            arguments = listOf(navArgument("itemId") { type = NavType.StringType })
        ) { backStackEntry ->
            val itemId = backStackEntry.arguments?.getString("itemId") ?: ""
            DetailScreen(
                itemId = itemId,
                onPlay = { id, mediaSourceId ->
                    val route = if (mediaSourceId.isNullOrBlank()) {
                        "player/$id"
                    } else {
                        "player/$id?mediaSourceId=${android.net.Uri.encode(mediaSourceId)}"
                    }
                    navController.navigate(route)
                },
                onNavigateToDetail = { id ->
                    navController.navigate("detail/$id")
                },
                onOpenPerson = { personKey ->
                    navController.navigate("person/${android.net.Uri.encode(personKey)}")
                },
                onBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = "person/{personKey}",
            arguments = listOf(navArgument("personKey") { type = NavType.StringType })
        ) { backStackEntry ->
            val personKey = android.net.Uri.decode(backStackEntry.arguments?.getString("personKey") ?: "")
            PersonScreen(
                personKey = personKey,
                onDetailMedia = { id ->
                    navController.navigate("detail/$id")
                },
                onBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = "player/{itemId}?mediaSourceId={mediaSourceId}",
            arguments = listOf(
                navArgument("itemId") { type = NavType.StringType },
                navArgument("mediaSourceId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val itemId = backStackEntry.arguments?.getString("itemId") ?: ""
            val mediaSourceId = backStackEntry.arguments?.getString("mediaSourceId")
            PlayerScreen(
                itemId = itemId,
                initialMediaSourceId = mediaSourceId,
                onBack = {
                    navController.popBackStack()
                }
            )
        }

        composable("settings") {
            SettingsScreen(
                onBack = {
                    navController.popBackStack()
                },
                onNavigateHome = {
                    navController.navigate("home") {
                        popUpTo("home") { inclusive = false }
                        launchSingleTop = true
                    }
                },
                onOpenMedusa = {
                    navController.navigate("medusa") { launchSingleTop = true }
                },
                onOpenFavorites = {
                    navController.navigate("favorites")
                },
                onOpenSearch = {
                    navController.navigate("search")
                }
            )
        }
        }
    }

    val isForceDialog = isForceUpdate
    if (isUpdateDialogVisible) {
        Dialog(
            onDismissRequest = {
                if (isForceDialog) {
                    (context as? Activity)?.finish()
                } else {
                    showUpdateBanner = false
                    updateDismissed = true
                }
            },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnBackPress = !isForceDialog,
                dismissOnClickOutside = false
            )
        ) {
            val themeFocusColor = if (isMonochrome) TextPrimary else TvAccent.getColor(accentColor)
            val themeFocusContent = if (isMonochrome) TvPalette.FocusInk else TvAccent.getFocusedContentColor(accentColor)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AbyssVoid.copy(alpha = 0.72f))
                    .padding(48.dp),
                contentAlignment = Alignment.Center
            ) {
                val isAquaDialog = tv.medusa.app.ui.theme.LocalIsAquaTheme.current
                Box(
                    modifier = Modifier
                        .width(560.dp)
                        .then(
                            if (isAquaDialog) {
                                Modifier
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(tv.medusa.app.ui.components.MedusaWaterPalette.panelBrush)
                                    .border(
                                        1.dp,
                                        tv.medusa.app.ui.components.MedusaWaterPalette.panelBorderBrush,
                                        RoundedCornerShape(22.dp)
                                    )
                            } else {
                                Modifier
                                    .clip(RoundedCornerShape(TvCornerRadius.Dialog))
                                    .background(AbyssSurface.copy(alpha = 0.96f))
                            }
                        )
                        .padding(32.dp)
                ) {
                    val coroutineScope = rememberCoroutineScope()
                    val isForce = isForceDialog
                    val headerAccent = if (isForce) TvPalette.SemanticError else themeFocusColor
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(headerAccent, CircleShape)
                            )
                            Text(
                                text = when {
                                    isKillSwitch -> stringResource(R.string.update_kill_switch_title)
                                    isForce -> stringResource(R.string.update_title_forced)
                                    else -> stringResource(R.string.update_title_available)
                                },
                                color = headerAccent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = when {
                                isKillSwitch -> stringResource(R.string.update_kill_switch_body)
                                isForce -> stringResource(R.string.update_beta_expired)
                                else -> stringResource(R.string.update_new_version, updateInfo?.latestVersion ?: "")
                            },
                            color = TextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )

                        val notes = updateInfo?.releaseNotes
                        if (!notes.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 140.dp)
                                    .clip(RoundedCornerShape(if (isAquaDialog) 12.dp else 10.dp))
                                    .background(
                                        if (isAquaDialog) tv.medusa.app.ui.components.MedusaWaterPalette.innerWellBrush
                                        else Brush.verticalGradient(listOf(TvPalette.GlassSubtle, TvPalette.GlassSubtle))
                                    )
                                    .then(
                                        if (isAquaDialog) Modifier.border(0.75.dp, Color(0x308BFFFF), RoundedCornerShape(12.dp))
                                        else Modifier
                                    )
                                    .padding(12.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(
                                    text = notes,
                                    color = TvPalette.TextMuted,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                            }
                        }

                        if (isDownloading) {
                            Spacer(modifier = Modifier.height(16.dp))
                            val progress = downloadProgress ?: 0f
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = headerAccent,
                                trackColor = TvPalette.GlassRaised
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.update_downloading_progress, (progress * 100).toInt()),
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(22.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusGroup(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val canUpdate = updateInfo?.apkUrl != null

                            if (canUpdate) {
                                val triggerDownload = {
                                    val info = updateInfo
                                    val apkUrl = info?.apkUrl
                                    if (apkUrl != null && !isDownloading) {
                                        coroutineScope.launch {
                                            appUpdateManager.downloadAndInstall(apkUrl, info.apkSha256)
                                                .onFailure { err ->
                                                    val msg = err.localizedMessage?.takeIf { it.isNotBlank() }
                                                        ?: context.getString(R.string.settings_error_unknown)
                                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                }
                                        }
                                    }
                                }
                                if (tv.medusa.app.util.DeviceUtils.isTouchDevice(context)) {
                                    androidx.compose.material3.Button(
                                        onClick = triggerDownload,
                                        enabled = !isDownloading,
                                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                            containerColor = if (isForce) TvPalette.SemanticError else themeFocusColor,
                                            contentColor = if (isForce) TextPrimary else themeFocusContent
                                        ),
                                        shape = TvChipDefaults.Shape
                                    ) {
                                        Text(
                                            text = if (isDownloading) stringResource(R.string.update_downloading) else stringResource(R.string.update_now),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                } else {
                                    tv.medusa.app.ui.components.MedusaThemedButton(
                                        onClick = triggerDownload,
                                        enabled = !isDownloading,
                                        isActive = true,
                                        activeColor = if (isForce) TvPalette.SemanticError else themeFocusColor,
                                        aquaHeight = 42.dp,
                                        aquaPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
                                        classicContainerColor = if (isForce) TvPalette.SemanticError.copy(alpha = 0.22f) else TvPalette.GlassRaised,
                                        classicContentColor = TextPrimary,
                                        classicFocusedContainerColor = if (isForce) TvPalette.SemanticError else themeFocusColor,
                                        classicFocusedContentColor = if (isForce) TextPrimary else themeFocusContent,
                                        classicShape = TvChipDefaults.Shape,
                                        classicPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                                        classicButtonBorder = ButtonDefaults.border(border = Border.None, focusedBorder = Border.None),
                                        focusRequester = updateButtonFocusRequester,
                                        modifier = Modifier.handleTouchClick(enabled = !isDownloading, onClick = triggerDownload)
                                    ) { tint, focused, isAqua ->
                                        Text(
                                            text = if (isDownloading) stringResource(R.string.update_downloading) else stringResource(R.string.update_now),
                                            color = tint,
                                            fontWeight = if (isAqua && focused) FontWeight.Bold else FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            if (!canUpdate) {
                                val retryCheck = {
                                    coroutineScope.launch { appUpdateManager.checkForUpdates() }
                                    Unit
                                }
                                val closeApp = {
                                    (context as? Activity)?.finish()
                                    Unit
                                }
                                tv.medusa.app.ui.components.MedusaThemedButton(
                                    onClick = retryCheck,
                                    activeColor = themeFocusColor,
                                    aquaHeight = 42.dp,
                                    aquaPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp),
                                    classicContainerColor = TvPalette.GlassRaised,
                                    classicContentColor = TextPrimary,
                                    classicFocusedContainerColor = themeFocusColor,
                                    classicFocusedContentColor = themeFocusContent,
                                    classicShape = TvChipDefaults.Shape,
                                    classicPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                    classicButtonBorder = ButtonDefaults.border(border = Border.None, focusedBorder = Border.None),
                                    focusRequester = updateButtonFocusRequester,
                                    modifier = Modifier.handleTouchClick(onClick = retryCheck)
                                ) { tint, focused, isAqua ->
                                    Text(
                                        text = stringResource(R.string.update_retry),
                                        color = tint,
                                        fontWeight = if (isAqua && focused) FontWeight.Bold else FontWeight.Normal,
                                        fontSize = 13.sp
                                    )
                                }
                                tv.medusa.app.ui.components.MedusaThemedButton(
                                    onClick = closeApp,
                                    activeColor = themeFocusColor,
                                    aquaHeight = 42.dp,
                                    aquaPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp),
                                    classicContainerColor = TvPalette.GlassSubtle,
                                    classicContentColor = TextPrimary,
                                    classicFocusedContainerColor = themeFocusColor,
                                    classicFocusedContentColor = themeFocusContent,
                                    classicShape = TvChipDefaults.Shape,
                                    classicPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                    classicButtonBorder = ButtonDefaults.border(border = Border.None, focusedBorder = Border.None),
                                    modifier = Modifier.handleTouchClick(onClick = closeApp)
                                ) { tint, focused, isAqua ->
                                    Text(
                                        text = stringResource(R.string.update_exit),
                                        color = tint,
                                        fontWeight = if (isAqua && focused) FontWeight.Bold else FontWeight.Normal,
                                        fontSize = 13.sp
                                    )
                                }
                            }

                            if (!isForce) {
                                val dismissUpdate = {
                                    if (!isDownloading) {
                                        showUpdateBanner = false
                                        updateDismissed = true
                                    }
                                }
                                tv.medusa.app.ui.components.MedusaThemedButton(
                                    onClick = dismissUpdate,
                                    enabled = !isDownloading,
                                    activeColor = themeFocusColor,
                                    aquaHeight = 42.dp,
                                    aquaPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp),
                                    classicContainerColor = TvPalette.GlassSubtle,
                                    classicContentColor = TvPalette.TextMuted,
                                    classicFocusedContainerColor = themeFocusColor,
                                    classicFocusedContentColor = themeFocusContent,
                                    classicShape = TvChipDefaults.Shape,
                                    classicPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                    classicButtonBorder = ButtonDefaults.border(border = Border.None, focusedBorder = Border.None),
                                    modifier = Modifier.handleTouchClick(enabled = !isDownloading, onClick = dismissUpdate)
                                ) { tint, focused, isAqua ->
                                    Text(
                                        text = stringResource(R.string.update_later),
                                        color = tint,
                                        fontWeight = if (isAqua && focused) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 13.sp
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
}
