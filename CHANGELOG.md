# Changelog

Todos los cambios relevantes de Medusa TV se documentan aquí. El formato sigue
[Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/) y el proyecto usa
[Semantic Versioning](https://semver.org/lang/es/).

Los binarios y las notas completas de cada versión se publican en
[GitHub Releases](https://github.com/GitCorion/Medusa/releases). Las versiones anteriores a 2.3.12
no tienen entrada detallada en este archivo; su histórico está en los Releases y en `git log`.

## [2.10.0] - 2027-01-02

### Añadido

- **Nuevo tema independiente Aqua (`APP_THEME_AQUA`, `LocalIsAquaTheme`)**:
  - Superficies de vidrio líquido (`LiquidLensBar`, `LiquidLensSurface`) con óptica AGSL, iluminación diagonal estilo Apple sin efecto de «disco de vinilo» en botones circulares y física fluida al navegar con el mando.
  - Atmósfera submarina viva (`MedusaWaterAtmosphere`) con rayos de luz sesgados a la izquierda, cáusticas suaves y microburbujas ascendentes (fallback en Canvas para Android < 13).
  - Disponible como 4.ª opción en **Ajustes → Interfaz y pantalla → Tema** junto a `Cian Medusa`, `Ámbar Cine` y `Monocromático`.
- **Controles unificados multi-tema (`MedusaThemedControls`, `MedusaLogo`)**:
  - Fuente única de verdad para botones y acciones (`MedusaThemedButton`, `TopBarTabSpec`, `FormatFilterSpec`, `DetailActionSpec`), de modo que cualquier alta, baja o cambio se refleja automáticamente en los 4 temas sin duplicar código.

### Cambiado

- **Rediseño de identidad «Seda y corriente» adaptativo por tema**:
  - Nuevos logotipos `MEDUSA` y símbolo de medusa vertical en seda translúcida (sin neón eléctrico ni halo violeta) coloreados desde un maestro monocromático de alfa para `Aqua`, `Cian Medusa`, `Ámbar Cine` y `Monocromático` en cabecera, indicador de carga, onboarding y estados vacíos.
  - Banner Android TV (`banner.png`) e iconos launcher (`ic_launcher`, `ic_launcher_round`) renovados a juego en todas las densidades.

### Corregido

- **Ámbar Cine en `UserPreferencesRepository.setAppTheme()`**: corregido el fallo que sobrescribía `ACCENT_COLOR` de vuelta a `ACCENT_CYAN` al aplicar temas clásicos, permitiendo que **Ámbar Cine** se aplique de forma consistente en toda la interfaz.

## [2.9.19] - 2026-12-28

### Añadido

- **Deep links locales validados `medusa://` (`MedusaDeepLink`, `AndroidManifest`, `MainActivity`, `MedusaScreen`, `SearchScreen`)**:
  - `medusa://detail/<itemId>` abre la ficha de la película o serie.
  - `medusa://discover?format=movies|series|all&tags=...&hideWatched=true|false` aplica filtros **AND** en **Descubrir** manteniendo visible el raíl de etiquetas (`MedusaTagMatrixEngine.resolveTag` con soporte de tildes y sinónimos ES/EN).
  - `medusa://search?q=...` abre **Buscar** con la consulta precargada.
  - `medusa://resume` reanuda el ítem más reciente en curso de la sesión local.
  - Validación estricta (`itemId`, segmento único de ruta, máx. 6 etiquetas de 40 caracteres, `q` máx. 80 caracteres sin caracteres de control) ignorando cualquier parámetro ajeno (`token`, `serverUrl`, `userId`).
- **Documentación**: guía portable [`docs/HOME-ASSISTANT.md`](docs/HOME-ASSISTANT.md) con validación por expresión regular y comillas seguras para `androidtv.adb_command`.

## [2.9.18] - 2026-12-27

### Corregido

- **Insignia de visto y contadores en pósters de series (`JellyfinImageUtils`, `JellyfinDao`, `MediaSyncRepository`)**:
  - `toOptimizedMediaItem` ya no oculta el `✓` de series vistas cuando `totalItemCount` es `null` y `isPlayed = true` (mantiene `false` para series vacías o con episodios pendientes).
  - `preserveKnownLastPlayedDates` preserva ahora `totalItemCount` y `unplayedItemCount` de series ante respuestas parciales del servidor (`getKnownSeriesCounts`).
  - Añadido `ItemCounts` a las consultas de series de `MediaSyncRepository` (delta y full sync).

### Mejorado

- **Escrituras en lote durante la sincronización (`MediaSyncRepository`, `JellyfinMediaRemoteRepository`)**:
  - Agrupadas las inserciones de series padre (episodios vistos, favoritos y filmografía de persona) en un único `preserveKnownLastPlayedDates` + `insertOrUpdateAll` + `addAllowedIdsIfSeeded` para evitar transacciones individuales y recálculos repetidos de `SELECT COALESCE(SUM(...))`.

## [2.9.17] - 2026-12-27

### Corregido

- **Bucle infinito de BD / CPU 177–397 % / OOM / `"Cargando..."` bloqueando el overlay de torrent (`OverviewEnrichmentWorker`, `JellyfinDao`)**:
  - `getItemsMissingOverview` y `getIdsMissingOverview` pasan a `WHERE overview IS NULL AND type IN ('Movie', 'Series')` (antes incluían `overview = ''`, por lo que al guardar el centinela `""` cuando TMDB no devolvía sinopsis volvían a leer y actualizar los mismos 40 ítems en bucle, disparando `SELECT COALESCE(SUM(...)) FROM jellyfin_media` varias veces por segundo y ahogando Room).
  - `getItemsMissingPoster` acotado a `type IN ('Movie', 'Series')`.
  - Añadido control `attemptedPosterIds` / `attemptedOverviewIds` y guarda `AppForeground.isPlaybackActive` en las 3 fases de `OverviewEnrichmentWorker`.

## [2.9.16] - 2026-12-26

### Mejorado

- **Arranque de reproducción sin bloqueos de 2 minutos (`PlayerViewModel`, `PlayerPlaybackGuards`)**:
  - `getMedusaCapabilities()` acotado a `8 s` (fail-open; el endpoint responde en ~60 ms).
  - `getPlaybackInfo()` acotado a `12 s` vía `fetchPlaybackInfoBounded(...)` **solo cuando ya existen `itemDto.mediaSources` de respaldo**: si Jellyfin/`ffprobe` bloquea la petición (como ocurrió con `Dune`, reteniendo `120 s` en `"Cargando..."`), pasa directo a las fuentes de `ItemDetail` sin lanzar un falso re-auth 401 ni una segunda renegociación de audio.
  - `getItemDetail()`, `getMedusaStatus()` y `Medusa/Prepare` se mantienen sin recortar para no interrumpir torrents fríos.

## [2.9.15] - 2026-12-26

### Mejorado

- **Scroll calmado y alineado en toda la app (`Theme`, `HomeScreen`)**:
  - Aplicado `CalmBringIntoViewSpec` de forma global en `MedusaTheme` (antes solo estaba en `SettingsScreen`, `PersonScreen` y `DetailScreen`), eliminando el recentrado continuo al 30 % de `PivotBringIntoViewSpec` en `HomeScreen`, `MediaRow`, `GenreRow`, `BrandTileRow`, `BrandScreen`, `GenreScreen`, `FavoritesScreen`, `SeasonalScreen` y `SearchScreen`.
  - Suavizado el retorno al hero de `HomeScreen` con `animateScrollToItem(0, 0)`.

### Corregido

- **Limpieza de episodios obsoletos / ya vistos en *Continuar viendo* (`JellyfinApiService`, `ContinueWatchingMerge`, `JellyfinMediaRemoteRepository`, `MediaSyncRepository`)**:
  - `getNextUpItems` envía ahora `EnableRewatching=false` de forma explícita.
  - Filtrados los ítems con `isPlayed = true` en `mergeContinueWatching`, `fetchContinueWatching` y `MediaSyncRepository`.
  - Ampliado `CONTINUE_WATCHING_REMOTE_LIMIT` de `20` a `50` para que `clearStaleContinueWatchingExcept` siga limpiando filas obsoletas de Room aunque haya más de 20 series en `NextUp`.

## [2.9.14] - 2026-12-24

### Corregido

- **Cierre inesperado al abrir el menú de episodio / menú contextual (`SeriesManagementComponents`, `MediaContextMenuDialog`, `TvCinematicSceneOverlay`)**:
  - Eliminado el `verticalScroll` anidado sin límite de altura en `EpisodeActionDialog` (dentro del `Column(Modifier.verticalScroll)` de `TvCinematicSceneOverlay`), que provocaba `IllegalStateException: Vertically scrollable component was measured with an infinity maximum height constraints` tanto en `v2.9.12` como en `v2.9.13` en `DIGI_R2A`.
  - Eliminado el `heightIn(max = 520.dp).verticalScroll(...)` redundante en `MediaContextMenuDialog` y añadido `maxHeight: Dp = 190.dp` por defecto en `TvSceneScrollableSynopsis`.

## [2.9.13] - 2026-12-23

### Corregido

- **Temporadas (`Season`) coladas en *Continuar viendo*, etiquetadas como `PELÍCULA` y error HTTP 400 al reproducir (`JellyfinApiService`, `ContinueWatchingMerge`, `JellyfinMediaRemoteRepository`, `MediaSyncRepository`, `JellyfinDao`, `ContinueWatchingCard`, `JellyfinImageUtils`, `PlayerViewModel`)**:
  - `getResumeItems` envía ahora `IncludeItemTypes=Movie,Episode` y tanto la sincronización como `mergeContinueWatching` y las consultas locales de Room filtran contenedores (`Season`, `Series`, `BoxSet`), evitando que bloqueen por `seriesId` el episodio real de `NextUp`.
  - `ContinueWatchingCard` trata `Season`, `Series`, `Episode` y cualquier ítem con `seriesId` como `SERIE` (tanto en icono como en badge) y `toOptimizedMediaItem` resuelve póster, backdrop, logo y título desde la serie padre para `Season`.
  - `PlayerViewModel` resuelve ahora tanto `Series` como `Season` al episodio reproducible correspondiente (`NextUp` de esa temporada → episodio a medias → primer no visto → episodio 1) antes de llamar a `PlaybackInfo`, tanto desde caché local como como fallback si el contenedor llega desde `getItemDetail`, sin alterar `PlayerContent`.

## [2.9.12] - 2026-12-20

### Corregido

- **Solución definitiva al `VerifyError` en `PlayerContent` (`PlayerScreen`, `PlayerViewModel`)**:
  - Revertido `PlayerContent` exactamente al bytecode de `v2.9.9` aplicando la decisión temprana de *Reanudar / Empezar de nuevo* dentro de `PlayerViewModel` al construir/actualizar `PlayerStreamInfo`.
  - Verificado directamente con `dex2oat --compiler-filter=verify` en el propio `DIGI_R2A`: `0` errores de verificación (`za3.a` aprobado limpiamente, frente al `type Conflict` reproducido en `v2.9.11`).

## [2.9.11] - 2026-12-20

### Corregido

- **Crash `VerifyError` al abrir el reproductor en builds `release` (`PlayerScreen`, `PlayerViewModel`)**:
  - Eliminado el parámetro nullable `preDecidedStartMs: Long?` de `PlayerContent`, que en combinación con R8/Compose en una función de >16 parámetros corrompía el registro de `java.lang.Long` en ART (`type Long (High Half) unexpected as arg to if-eqz/if-nez`).
  - La decisión temprana de *Reanudar / Empezar de nuevo* se mantiene instantánea guardándola en `PlayerViewModel` (`setEarlyResumeDecision` / `consumeEarlyResumeDecision`).

## [2.9.10] - 2026-12-20

### Mejorado

- **Diálogo instantáneo *Reanudar / Empezar de nuevo* y carga paralela (`PlayerViewModel`, `PlayerScreen`)**:
  - Se muestra `ResumePlaybackDialog` al instante (`earlyResumePromptMs`) a partir de los ticks guardados en Room (`< 5 ms`), sin bloquear esperando la cadena de peticiones de red ni `TOD/PlaybackInfo`.
  - La decisión del usuario (*Reanudar* / *Empezar de nuevo*) se aplica automáticamente en cuanto termina la carga (`preDecidedStartMs`), sin volver a preguntar.
  - `postCapabilities` se envía en segundo plano sin bloquear el arranque y `preferredAudioLanguages` + `getItemDetail` se ejecutan en paralelo.

## [2.9.9] - 2026-12-20

### Corregido

- **Diálogo de actualización (`MainActivity`)**:
  - Los avisos de actualización opcionales ya no se muestran mientras el usuario está reproduciendo (`player/`); se posponen hasta volver al menú (manteniendo `isKillSwitch` e `isForceUpdate` forzados en todas partes).
  - El botón *Actualizar ahora* usa `TvPalette.GlassRaised` en reposo en lugar del color de acento, evitando que ambos botones (*Actualizar ahora* y *Más tarde*) aparezcan azules al mover el foco.
  - Unificado el diálogo con los tokens de Medusa: `AbyssVoid` `0.72f`, `AbyssSurface` `0.96f`, `TvCornerRadius.Dialog`, sin borde degradado wireframe, `TvChipDefaults.Shape`, `Border.None`, escala `1.0f`, acento real del tema (`headerAccent` / `TvPalette.SemanticError`), `TvPalette.GlassSubtle`, `TvPalette.FocusInk` y `focusGroup()`.

## [2.9.8] - 2026-12-20

### Corregido

- **Superficies del menú contextual y diálogos (`TvCinematicSceneOverlay`, `RecommendMediaDialog`, `RecommendationNotificationDialog`, `SeriesManagementComponents`, `MediaContextMenuDialog`, `PlayerScreen`)**:
  - Eliminado `.copy(alpha = 0.35f..0.70f)` sobre `TvPalette.GlassSubtle` (`Color(0x14FFFFFF)`), que sustituía su alfa original y pintaba los botones en reposo como bloques gris claro de alto contraste en lugar de cristal oscuro sutil.
  - Sustituidos colores hardcodeados restantes (`Color(0xFF475569)` → `TvPalette.Placeholder` en `MediaContextMenuDialog`; tarjeta de error de `PlayerScreen` alineada con `AbyssSurface`, `TvCornerRadius.Dialog` y `TvPalette.SemanticError`).

### Mejorado

- **`LocalButtonStyle` global en toda la interfaz (`TvDesignSystem`, `MainActivity`, `TvBackButton`, `TvCinematicSceneOverlay`, `MasterFilmTrigger`, `RecommendMediaDialog`, `SeriesManagementComponents`, `PlayerPauseOverlay`, `PlayerScreen`)**:
  - Propagada la preferencia de estilo de botones (`Solo iconos` / `Solo texto` / `Iconos y texto`) mediante `CompositionLocalProvider` a toda la app.
  - En **Solo texto** se ocultan todos los iconos decorativos en menús contextuales, diálogos, botones de acción y overlays del reproductor.
  - En **Solo iconos** los botones compactos autoexplicativos (*Volver*, *Reanudar*, *Omitir intro*, *Volver al reparto*, barra superior y filtros) muestran solo el icono, manteniendo el texto en filas de menú vertical donde ocultarlo dejaría opciones ilegibles.

## [2.9.7] - 2026-12-19

### Corregido

- **Fallback a transcodificación HLS al reanudar MKV con seek fallido (`PlayerScreen`)**:
  - Cuando al reanudar una reproducción (`pos > 0`) ExoPlayer recibe `ERROR_CODE_PARSING_CONTAINER_MALFORMED` repetidamente (p. ej. `Invalid float size`), solicita directamente transcodificación HLS con `StartTimeTicks` al servidor en vez de esperar minutos probando URLs `static=true`.
  - Corregido el último recurso tras `shouldSkipUnseekableFallbackCandidate` para que también solicite transcodificación HLS en ítems `.strm` afectados por errores de contenedor malformado o no soportado.
- **Navegación D-Pad en el overlay de error del reproductor (`PlayerScreen`)**:
  - Evitado que el foco raíz o el auto-hide de 5 s roben el foco de `Reintentar` y `Volver` mientras hay un error visible.
  - `onKeyEvent` del reproductor deja pasar `◀`, `▶` y `OK`/`Enter` hacia el overlay de error, `BackHandler` sale directamente y los botones quedan agrupados con `focusGroup()`.
- **Estabilidad de tests en CI (`MedusaServerSyncTest`)**:
  - Sustituido `mutableListOf<String>()` por `CopyOnWriteArrayList<String>()` para evitar carreras entre hilos de `MockWebServer`.

## [2.9.6] - 2026-12-19

### Corregido

- **Prioridad de temporadas y episodios nuevos en *Continuar viendo* (`ContinueWatchingMerge`, `JellyfinMediaRemoteRepository`)**:
  - Se mantiene la promoción de series que regresan o episodios estrenados tras la última reproducción conocida, pero ahora se ordenan por su **fecha real de estreno** (`premiereDateMs`) en lugar de una fecha sintética (`priorityTopTime`), evitando que sobrescriban el primer slot de lo que acabas de ver o pausar.
  - Ya no se promueven episodios sin `premiereDateMs` o con fecha de estreno futura (`> ahora`).
  - Los episodios sin `PremiereDate` ya no usan `dateCreated` como fecha de estreno, evitando que un reescaneo de biblioteca haga pasar una temporada antigua por un estreno reciente.

## [2.9.5] - 2026-12-19

### Añadido

- **Escaneo bajo demanda de segmentos (`Intro` / `Outro`) a través del plugin Medusa (`PlayerViewModel`, `JellyfinApiService`, `MedusaModels`)**:
  - Cuando faltan marcas nativas de `Intro` u `Outro` en `MediaSegments/{itemId}` al iniciar la reproducción, Medusa comprueba si el servidor anuncia la capacidad `segment-scan` y solicita `POST /Medusa/Segments/{itemId}/Scan` una sola vez por ítem y sesión (compatible también con archivos locales no-STRM).
  - Si el plugin confirma que lanzó el escaneo en segundo plano (`triggered = true`), amplía la ventana de reintentos de `MediaSegments` (`2,5 s → 4 s → 6 s`) para recoger las marcas durante la misma reproducción mientras quedan persistidas en Jellyfin para todos los usuarios.
  - Retrocompatible: ignora silenciosamente `404`/errores en servidores sin el plugin actualizado.

## [2.9.4] - 2026-12-19

### Cambiado

- **Unificación visual integral con el sistema de diseño de Medusa (`TvCinematicSceneOverlay`, `TorrentPreparationOverlay`, `PlayerPauseOverlay`, `ChaptersSidePanel`, `DisplayModeOverlay`, `PlayerScreen`, `MediaContextMenuDialog`)**:
  - Convertido `TvCinematicSceneOverlay` en una lámina flotante translúcida (`AbyssSurface`, radio `24.dp`, sin bordes) sobre la pantalla actual atenuada (`AbyssVoid` `0.72f`) para conservar el contexto visual en menús contextuales, compartir, alertas, episodios, temporadas y selector de versiones.
  - Unificado `TorrentPreparationOverlay` con `AbyssSurface`, `TvCornerRadius`, `TvChipDefaults.Shape`, `Border.None`, escala `1.0f`, y reutilizado `TvCinematicSceneOverlay` en `VersionSelectorModal`.
  - Alineados `PlayerPauseOverlay` (con ficha de actor desplegable en línea y fotograma visible), `ChaptersSidePanel`, `DisplayModeOverlay`, `AutoExitOverlay`, `SkipIntroBanner`, `PostCreditsBoard`, `TvCircularIconButton`, `TvPillButton`, `TvToggleOptionRow`, `TvAudioVolumeSliderRow` y `TvSegmentedControlRow` bajo los mismos tokens de superficie, radio y foco sin bordes wireframe ni saltos de escala.
  - Alineadas las acciones destructivas de `MediaContextMenuDialog` con `TvPalette.SemanticError`.

### Corregido

- **Contraste de texto e iconos en estado enfocado (`PlayerPauseOverlay`, `ChaptersSidePanel`, `PlayerScreen`)**:
  - Corregidos todos los textos, subtítulos, iconos y `CheckCircle` que perdían visibilidad sobre el color de acento enfocado (especialmente en modo monocromo) en `PauseCastChip`, `Reanudar`, `ChaptersSidePanel`, `TrackOptionItem`, el botón descartar de `PostCreditsBoard` y el subtítulo de recomendaciones alternativas.

## [2.9.3] - 2026-12-18

### Corregido

- **Activación del modo pausa editorial X-Ray (`PlayerScreen`)**:
  - Eliminado el bloqueo que impedía mostrar `PlayerPauseOverlay` mientras los controles inferiores (`showOverlayControls`) estaban visibles al pausar desde el HUD; ahora oculta la barra inferior y muestra el modo pausa editorial tras `2,2 s` de inactividad en pausa.

## [2.9.2] - 2026-12-18

### Corregido

- **Navegación limpia al hacer scroll en Inicio y estabilidad de foco D-Pad (`HomeScreen`, `MediaRow`, `GenreRow`, `BrandTileRow`)**:
  - Eliminada la cabecera flotante `CompactFocusedHeader` que aparecía arriba con botones inaccesibles al desplazarse por las filas en TV.
  - Corregido `focusRestorer` en filas horizontales usando restauración nativa sin *fallback* sobre ítems potencialmente reciclados fuera de pantalla.
- **Salvapantallas OLED y controles del reproductor (`AmbientModeHost`, `UserPreferencesRepository`, `PlayerScreen`)**:
  - El salvapantallas ambiental OLED pasa a ser opcional (desactivado por defecto en **Ajustes → Interfaz**) y consume la pulsación al despertar para no activar elementos debajo.
  - Contenida la tecla `ARRIBA` dentro de la ficha de actor en modo pausa y ocultado el botón `[X]` de los overlays del reproductor en TV (conservado solo en táctil).

### Mejorado

- **Ergonomía de foco D-Pad y conservación de scroll en Inicio (`MediaRow`, `GenreRow`, `BrandTileRow`, `TvTopBar`, `SettingsScreen`, `HomeScreen`)**:
  - Añadido `focusRestorer` en carriles horizontales, barra superior (`TvTopBar`) y rail lateral de Ajustes para recordar el último elemento enfocado al entrar y salir de cada sección.
  - Conservado el estado de scroll horizontal (`LazyListState`) por sección en `HomeScreen` para no perder la posición al reciclar filas tras desplazarse en vertical.
- **Optimización de memoria y precarga de imágenes (`MainActivity`, `ImagePrefetcher`)**:
  - Ajustado `ImageLoader` de Coil con `allowRgb565` automático en dispositivos TV de bajos recursos (`DeviceUtils.isLowResourceDevice`), caché en memoria adaptativa (`8 %` / `14 %`) y paralelismo acotado (`2` / `4`).
  - Añadido prefetch *look-ahead* de carátulas fuera de pantalla (`PrefetchRowImages` y `PrefetchGridImages`) en Inicio y catálogos (`GenreScreen`, `BrandScreen`, `SeasonalScreen`, `FavoritesScreen`).

## [2.9.0] - 2026-12-18

### Añadido

- **Sinopsis con scroll automático (`AutoScrollingSynopsis`, `DetailScreen`)**:
  - Desplazamiento vertical suave automático cuando la sinopsis supera 5 líneas (`120.dp`), con pausa inicial/final, máscara alfa en bordes y respeto por `MotionPrefs.reduceMotion`.
- **Modo pausa editorial estilo X-Ray y aviso AFR (`PlayerPauseOverlay`, `DisplayModeOverlay`, `AutoFrameRateManager`)**:
  - Tras 2 s de pausa con los controles ocultos, muestra ClearLogo o título, episodio, sinopsis, reloj en vivo, acceso rápido a **Reanudar** y fila de reparto con ficha in-situ sin interrumpir la sesión del reproductor.
  - Aviso compacto en esquina (`DisplayModeOverlay`) durante 4,5 s cuando el modo Auto Frame Rate conmuta la tasa de refresco y resolución del televisor.
- **Control anti-maratón (*¿Sigues viendo?*) y navegador post-reproducción (`PlayerViewModel`, `PlayerScreen`)**:
  - Tras 2 episodios avanzados automáticamente sin interacción del mando, el reproductor detiene la cuenta atrás y pide confirmación antes de iniciar la descarga/reproducción del siguiente título (protección TOD).
  - La tarjeta post-reproducción permite explorar recomendaciones alternativas con `◀ / ▶`, cancelando la cuenta atrás automática al navegar.
- **Capítulos de Jellyfin en reproductor (`PlayerChapters`, `ChaptersSidePanel`)**:
  - Soporte completo para `Chapters` de Jellyfin con marcas en la barra de progreso, nombre del capítulo activo al hacer scrub y panel lateral abierto para saltar de escena.
- **Cabecera contextual de scroll, tinte ambiental de póster y scroll rápido D-Pad (`CompactFocusedHeader`, `PosterAmbientColorSampler`, `DpadFastScrollModifier`)**:
  - Al bajar del HeroBanner en Inicio, se muestra una cabecera contextual sin caja ni bordes con logo/título y metadatos del ítem enfocado.
  - Tinte radial de color dominante muestreado a `72×72` con caché LRU cuando un elemento no dispone de backdrop panorámico (0 % blur).
  - Aceleración estable de repetición vertical `UP/DOWN` en grids y listados largos para televisores Android TV.
- **Salvapantallas ambiental OLED (`AmbientModeHost`, `SettingsScreen`)**:
  - Galería rotativa tras 5 minutos sin actividad (nunca durante reproducción), con desplazamiento sutil anti-quemado y conmutador configurable en **Ajustes → Interfaz**.

## [2.8.0] - 2026-12-18

### Cambiado

- **Interfaz contextual TV-first sin modales web ni blur (`TvCinematicSceneOverlay`, `MediaContextMenuDialog`, `RecommendMediaDialog`, `PersonContextMenuDialog`, `RecommendationNotificationDialog`)**:
  - Sustituidos los diálogos flotantes centrados con borde gris por escenas a pantalla completa sobre `#04060A` con backdrop a sangre, scrim direccional (0 % blur) y acciones limpias sin marcos en reposo (`TvSceneActionRow`).
  - Rediseñado **Recomendar a otro usuario** (`RecommendMediaDialog`) como escena contextual con avatares iniciales, las 10 notas rápidas en carril horizontal, nota personalizada bajo demanda y transición in-place desde `MediaContextMenuDialog` (`ContextMenuHost`) sin cerrar y abrir ventanas.
- **Escenas de episodio, temporada y versiones en ficha (`SeriesManagementComponents`, `DetailScreen`)**:
  - Transformado `EpisodeActionDialog` en escena contextual con fotograma 16:9, sinopsis completa desplazable con D-Pad (`TvSceneScrollableSynopsis`) y navegación directa al capítulo anterior o siguiente sin cerrar el overlay.
  - Integrados `SeasonActionDialog`, `MediaVersionsModal` y `EpisodeVersionsModal` en `TvCinematicSceneOverlay`, manteniendo intactos `ClassifiedVersionList` y la negociación/protección de **TOD**.
- **Overlays integrados en el reproductor (`PlayerScreen`)**:
  - Rediseñado `PlayerCustomModalSheet` como overlay abierto sobre gradiente direccional en `BottomStart` (sin cajón cerrado ni borde de `1.dp`), con disposición en dos columnas para **Audio** y **Subtítulos** para ver el vídeo y los ajustes en directo.

### Añadido

- **Soporte unificado de tecla `MENU` y guarda de pulsación larga (`TvKeyActionUtils`, tarjetas y ficha)**:
  - Añadido acceso directo mediante el botón físico `MENU` del mando Android TV en `MediaCard`, `LandscapeMediaCard`, `RankedMediaCard`, `RecommendedMediaCard`, `ContinueWatchingCard`, `PersonCard`, `PersonCastCard`, `EpisodeCard`, chips de temporada y el botón **Reproducir** (cuando hay varias versiones en película).
  - Añadido `tvOverlayKeyGuard` para evitar cierres o activaciones accidentales con el `ACTION_UP` residual de la pulsación larga.

## [2.7.3] - 2026-12-18

### Cambiado

- **Más notas rápidas predefinidas al recomendar (`RecommendMediaDialog`, `strings.xml`)**:
  - Ampliada la lista de chips de nota rápida de 4 a 10 opciones (`Sin nota`, `¡Imprescindible!`, `Te va a encantar`, `Para este finde`, `De tu estilo`, `¡Obra maestra!`, `Engancha muchísimo`, `Para ver juntos`, `Muy entretenida` y `Planazo de noche`).

### Corregido

- **Botón «Enviar» siempre visible en el diálogo de recomendar (`RecommendMediaDialog`)**:
  - Limitada la altura del diálogo con `BoxWithConstraints` + `.imePadding()`, agrupando la lista de usuarios, los chips de nota rápida y el cuadro de texto en un único cuerpo scrollable (`LazyColumn` con `weight(1f, fill = false)`).
  - Fijados la cabecera superior y el pie inferior con **Cancelar** y **Enviar** (con borde y contraste reforzado) para que no queden fuera de pantalla en TV ni en tablet al abrir el teclado.

## [2.7.2] - 2026-12-16

### Cambiado

- **Etiquetas y ordenación más claras en el selector de versiones (`MediaVersionClassifier`, `SeriesManagementComponents`, `TorrentPreparationOverlay`, `strings.xml`)**:
  - Introducido `VersionAvailability` (`READY_LOCAL`, `ON_DEMAND`, `UNKNOWN`) para sustituir la etiqueta engañosa «No disponible» en torrents fríos por **En servidor** (verde, ya descargada y lista) y **Bajo demanda** (neutra, se descarga al pulsar).
  - Localizado `TRANSCODE` como **Transcodifica** (ámbar), añadiendo en el subtítulo si ya está en servidor o bajo demanda, y añadido título/subtítulo explicativo para **Automática** (`AUTO`).
  - Priorizadas las versiones ya listas en el servidor antes que las descargas bajo demanda y pasadas las capacidades hardware 4K/DV en el modal del overlay de preparación.

### Corregido

- **Navegación natural con Back, retorno a Inicio y botón «Versiones» (`DetailScreen`, `HomeScreen`, `MediaRow`, `GenreRow`, `BrandTileRow`, `FavoritesScreen`, `GenreScreen`, `BrandScreen`)**:
  - Navegar entre sugerencias, colecciones o géneros desde una ficha usa `onNavigateToDetail(item.id)` en lugar de recargar en sitio, evitando volver a la película original al salir del reproductor.
  - Desactivado el resaltado permanente (`isActive = false`) del botón **Versiones** en la ficha.
  - Añadido retorno con `Back` al primer elemento en carriles horizontales desplazados (`MediaRow`, `GenreRow`, `BrandTileRow`) y al inicio en grids (`FavoritesScreen`, `GenreScreen`, `BrandScreen`), además de scroll arriba y foco en el Hero al usar `Back` o pulsar **Inicio** en `HomeScreen`.

## [2.7.1] - 2026-12-16

### Cambiado

- **Botón «Versiones» en ficha y listas emergentes sin cajas (`DetailScreen`, `MasterFilmTrigger`, `SeriesManagementComponents`, `RecommendMediaDialog`, `RecommendationNotificationDialog`, `PlayerScreen`)**:
  - Sustituida la fila horizontal de chips de versión en la ficha por un botón compacto **Versiones** junto a **Recomendar** que abre el selector en modal (`MediaVersionsModal`), ajustando padding, altura (`42.dp`) y truncado en una línea para que todos los botones con icono y texto encajen sin recortarse.
  - Eliminadas las cajas y bordes de tabla en reposo en el diálogo de recomendar (ampliado a `660.dp`), el selector de versiones (`ClassifiedVersionList`), el aviso de recomendaciones y las listas de audio/subtítulos/versiones del reproductor (`TrackOptionItem`).

### Corregido

- **Soporte táctil en diálogos de recomendaciones y foco TV en selector de versiones (`RecommendMediaDialog`, `RecommendationNotificationDialog`, `SeriesManagementComponents`, `TorrentPreparationOverlay`, `MedusaSyncRepository`)**:
  - Añadido `.handleTouchClick(...)` a las filas de destinatarios, chips de nota y botones de acción de ambos diálogos para poder seleccionar usuarios y enviar desde tablet.
  - Corregido el enlace de foco inicial en `ClassifiedVersionList` (donde el índice global mutado impedía enfocar la primera versión en TV) y convertido `VersionSelectorModal` en `Dialog` real para encerrar el foco D-Pad dentro del modal.
  - Evitado que `supportsRecommendations` cachee fallos puntuales de red como `false` durante 5 minutos.

## [2.7.0] - 2026-12-16

### Añadido

- **Recomendaciones entre usuarios (`MedusaSyncRepository`, `HomeScreen`, `RecommendMediaDialog`, `RecommendationNotificationDialog`, `RecommendedMediaCard`, `DetailScreen`, `PlayerViewModel`)**:
  - Nuevo carril horizontal **Recomendado para ti** (`HomeSectionKind.USER_RECOMMENDATIONS`) justo después de *Continuar Viendo*, con tarjetas panorámicas 16:9, píldora del remitente, indicador de no leída y nota breve integrada.
  - Diálogo de notificación inicial única entre dispositivos (`is_notified = false` / `POST /Medusa/Recommendations/Notified`), píldora de recomendaciones pendientes en la barra superior (`TvTopBar`) y marcado automático como leída al abrir la ficha.
  - Selector D-Pad multiselección de destinatarios con chips de nota rápida y texto libre desde la ficha y el menú contextual (`Recomendar a otro usuario` / `Descartar recomendación`), además de auto-ocultado al iniciar reproducción (`consumeRecommendationsForMedia`, incluyendo `seriesId` en episodios).

### Seguridad

- **Aislamiento por sesión y protección de token (`MedusaSyncRepository`, `SettingsViewModel`, `HomeViewModel`, `DetailViewModel`, `ContextMenuHost`, `MediaActionHandler`)**:
  - Vinculado el snapshot en memoria de recomendaciones al alcance `(serverUrl + token)` y limpiado al cerrar sesión o cambiar de identidad desde Ajustes o al vaciar credenciales en Inicio.
  - Retirado `accessToken` del estado UI (`DetailUiState.Success` y `ContextMenuHost`), delegando las peticiones de recomendación en `DetailViewModel` y `MediaActionHandler`.

## [2.6.5] - 2026-12-11

### Corregido

- **Textos del overlay de preparación de torrent (`TorrentPreparationOverlay`, `PlayerViewModel`, `MedusaModels`, `strings.xml` ES/EN)**:
  - Una sola línea de estado por pantalla: retirados el chip de fase duplicado, la explicación secundaria repetida siempre y la fila de velocidad redundante; velocidad y tiempo restante solo se muestran cuando hay datos.
  - Vocabulario único de cara al usuario («versión» para la copia elegible) y fuera la jerga «semillas/pares/enjambre/búfer»; retirados de la vista el contador de semillas/pares y el contador de bytes sin contexto, sustituidos por «Preparación: n %».
  - Errores con siguiente paso («Elige otra versión o inténtalo de nuevo», «Ninguna versión está disponible ahora…») y textos de cambio de versión movidos a recursos; eliminados los literales en español, el `reasonText`/`detailText` muertos y la detección de indisponibilidad buscando la frase «No hay ninguna fuente» en el mensaje.

## [2.6.4] - 2026-12-10

### Corregido

- **Detección de créditos finales (`TheIntroDB` / `MediaSegments`) y salto de episodio en versiones fusionadas (`PlayerViewModel`, `PlayerPlaybackGuards`)**:
  - Consultado `/MediaSegments` (y el fallback de `Intro Skipper`) también en las versiones hermanas de `availableVersions` / `mediaSources` cuando el ID reproducido no tiene segmentos propios, y extendido `schedulePostStartSegmentsRefresh` hasta recibir tanto `Intro` como `Outro`.
  - Evitada la repetición del mismo episodio en `fetchNextEpisode` / `refreshNextEpisode` cuando Jellyfin `Shows/NextUp` devuelve el ID primario u otra versión fusionada del capítulo en curso: se filtran todos los IDs hermanos, coincidencia por `(temporada, episodio)`, se espera al `PlaybackStopped`/`markPlayed` pendiente antes de refrescar y se añade fallback ordenado a `/Shows/{seriesId}/Episodes`.

## [2.6.3] - 2026-12-10

### Corregido

- **Cierres por falta de memoria (`OutOfMemoryError`) en Android TV (`PlayerScreen`, `PlayerPlaybackGuards`, `MedusaViewModel`, `MedusaTagMatrixEngine`, `GenreViewModel`, `BrandViewModel`, `PersonRepository`, `GetHomeFeedUseCase`, `MedusaApplication`)**:
  - Acotado el búfer de `DefaultLoadControl` en bytes y duración según el heap Java disponible (`40 MiB` y `10 s` de `backBuffer` en dispositivos de 384 MiB en lugar de ~130 MiB sin cota) con liberación al reiniciar el `DefaultAllocator`.
  - Eliminada la retención duplicada del catálogo completo en `MedusaCache` / `MedusaViewModel`, acotadas `genreCache`, `brandCache`, `navHints` y `sourceMediaHints` con `TtlCache`, y conectada la limpieza completa de cachés en memoria a `MedusaApplication.onTrimMemory`.
  - Reducido el consumo de objetos de `SearchPredictiveEngine` eliminando la lista de palabras y el conjunto de iniciales no usado por título, y cedida la indexación automática en `CollectionIndexUseCase` durante reproducción activa.

## [2.6.2] - 2026-12-07

### Corregido

- **Navegación fluida entre fichas y personas (`DetailViewModel`, `DetailScreen`, `PersonViewModel`, `PersonScreen`, `PersonRepository`, `MediaCaches`)**: evitada la recarga destructiva de `DetailUiState`/`PersonUiState` al volver atrás si el mismo elemento ya está cargado, añadida caché TTL para `getPersonDetail`, `getSeriesStatus`, `/Medusa/Capabilities` y `audioLanguagePreference`, paralelizada la carga de versiones y corregido el `FocusRelatedWarning` al inicializar el foco tras `onGloballyPositioned`.
- **Series vacías y falsos positivos en biblioteca (`FilterToLibraryUseCase`, `JellyfinDao`, `LocalMediaRepository`, `JellyfinApiService`, `JellyfinMediaRemoteRepository`, `GetSeasonalFeedUseCase`)**: excluidas las series sin capítulos reales (`totalItemCount <= 0` y `IsMissing=false` en temporadas/episodios/personas), bloqueado el lanzamiento del reproductor sobre un `seriesId` sin capítulos, acotado el fallback N+1 de SQLite mediante cruce por lotes de `title`/`originalTitle` y endurecida la validación `isPlausibleTitle` frente a spin-offs y títulos cortos.

## [2.6.1] - 2026-12-07

### Mejorado

- **Tamaño y ergonomía del reparto en fichas (`DetailScreen`, `PersonCastCard`)**: sustituidas las tarjetas 2:3 de tamaño póster por avatares circulares compactos (`84.dp` dentro de celdas de `108.dp`) para distinguir visualmente personas de películas/series y dejar más espacio a las recomendaciones.

### Corregido

- **Filmografía en ficha de persona (`PersonRepository`, `JellyfinMediaRemoteRepository`, `TmdbRepository`, `JellyfinApiService`)**: añadido fallback directo a TMDB cuando el proxy del servidor no soporta endpoints de personas, búsqueda en `Users/{userId}/Items` por `PersonIds` y por nombre (`Persons`, incluyendo resolución de episodios a su serie padre) y garantía mínima con la ficha de origen cuando se accede desde una película o serie.

## [2.6.0] - 2026-12-07

### Añadido

- **Personas en fichas, buscador y favoritos (`PersonRepository`, `PersonScreen`, `PersonCard`, `DetailScreen`, `SearchScreen`, `FavoritesScreen`)**:
  - Nueva sección **Reparto y equipo** en las fichas (`DetailScreen`) con tarjetas de retrato, roles y acceso directo a la nueva ficha completa de persona (`person/{personKey}`) con biografía expandible, botón **Añadir a favoritos / En favoritos**, títulos disponibles en tu biblioteca y filmografía destacada.
  - Búsqueda de personas en paralelo desde `SearchScreen` (TMDB, Jellyfin `/Persons` y favoritos locales) mediante carrusel horizontal compacto (`PersonCompactCard`) conectado por D-pad entre el teclado y la cuadrícula de resultados.
  - Nuevo filtro **Personas** en `FavoritesScreen` (`FormatFilterBar`), persistencia en Room (`favorite_people`, `AppDatabase` v26 / `MIGRATION_25_26`), sincronización híbrida con Jellyfin (`IncludeItemTypes=Person`) y menú contextual por pulsación larga (`PersonContextMenuDialog`).

### Corregido

- **Ordenación por añadido en Favoritos (`FavoritesScreen`, `CatalogSortOption`, `JellyfinDao`, `AppDatabase`)**: introducido `favoritedAtMs` (`AppDatabase` v25 / `MIGRATION_24_25`) y `CatalogSortOption.FAVORITE_ADDED_DESC` para ordenar Favoritos (títulos y personas) por la fecha en que se añaden a Favoritos en lugar de `DateCreated` (fecha de alta en la librería), preservando los timestamps existentes durante las sincronizaciones de biblioteca.

## [2.5.23] - 2026-12-06
- **Series existentes con episodios nuevos arriba en *Añadido recientemente*** (`JellyfinDao`, `LocalMediaRepository`, `JellyfinMediaRemoteRepository`, `MediaCaches`): incorporada la fecha `DateCreated` del episodio más reciente por serie tanto en las consultas remotas (`fetchLatest`) como en las locales de Room (`getLatestLocal`, `getLatestLocalRestricted`) y en el cache en memoria, evitando que series como *SAS Rogue Heroes* queden desplazadas por su `Series.DateCreated` original al reiniciar o recargar.
- **Auto-reconciliación de `allowed_media_ids`** (`MediaSyncRepository`): en cambios incrementales de episodios se permite también la serie padre y en el sync delta se corrige automáticamente cualquier desfase previo (`allowedCount != count`) heredado de versiones anteriores.
- **Prevención de `OutOfMemoryError` durante reproducción** (`CollectionIndexWorker`, `CollectionIndexUseCase`, `TmdbRepository`, `MedusaApplication`): pausado el indexado de colecciones cuando `AppForeground.isPlaybackActive` está activo, procesado `getTmdbProviderCatalog` en olas acotadas deduplicando de forma incremental, y liberadas cachés prescindibles en `onTrimMemory`.

## [2.5.22] - 2026-12-06
- **Visibilidad inmediata de películas recién añadidas (`AllowedMediaDao`, `MediaAccessPolicy`, `MediaSyncRepository`, `JellyfinMediaRemoteRepository`)**: sincronizados los IDs añadidos y eliminados con `allowed_media_ids` (`addAllowedIdsIfSeeded` y `removeAllowedIds`) en `applyRemoteLibraryChanges`, `fetchLatest`, `fetchCoverRows` y `persistWithAccess`, evitando que el alta incremental deje `allowed < catalog` y active las consultas `*Restricted` que ocultaban los títulos nuevos.
- **Snapshot en `forceRefresh` (`GetHomeFeedUseCase`)**: evitado sobrescribir el snapshot local en disco/memoria durante `PASO 1` cuando `forceRefresh = true` hasta que concluyan los trabajos remotos.

## [2.5.21] - 2026-12-06
- **Estabilidad de *Añadido recientemente* y fechas en Room (`JellyfinDao`, `JellyfinApiService`, `MediaSyncRepository`, `JellyfinMediaRemoteRepository`, `DetailViewModel`)**: preservados `dateCreatedMs` y `premiereDateMs` ante inserciones `REPLACE` (incluidas fechas anteriores a 1970 con epoch negativo `!= 0L`), añadido `DateCreated,PremiereDate` en el sync completo y consultas faltantes, corregido el fallback de `premiereDateMs` a `dateCreated` cuando existe `productionYear`, y evitado cachear respuestas parciales de `getLatest` si falla la consulta por `DateCreated`.
- **Recargas fluidas en Home (`HomeViewModel`, `GetHomeFeedUseCase`, `MediaSyncRepository`)**: ignoradas emisiones de DataStore ajenas al feed (`feedConfigKey`), eliminados los vaciados de secciones previas antes de recargar, conservadas temporalmente las filas remotas de `memorySnapshot` en `forceRefresh`, y cambiado `OverviewEnrichmentWorker` a `ExistingWorkPolicy.KEEP` para no cancelarlo en cada recarga.

## [2.5.20] - 2026-12-05
- **Sincronización incremental con el plugin de Medusa**: soporte para consultar cambios incrementales de biblioteca (`MedusaSyncApiService`, `MedusaSyncModels`, `MedusaSyncRepository`, `MediaRepository`, `MediaSyncRepository`) y comprobación en `HomeViewModel` mediante `checkLibraryChangesNow()` protegido con `Mutex` (disparada también en `ON_RESUME` desde `HomeScreen`).
- **Ordenación de recientes por `DateCreated`**: incorporado el campo `DateCreated` en `getLatestItems`, `syncJellyfinLibrary` y `fetchCoverRows`, consultando `/Items` ordenado por `DateCreated` descendente en `JellyfinMediaRemoteRepository.fetchLatest` y ordenando `getLatestLocal`, `getLatestLocalRestricted` (`JellyfinDao`) y `mergedLatest` (`GetHomeFeedUseCase`) por `dateCreatedMs DESC`.

## [2.5.19] - 2026-12-05

### Corregido

- Temblor de pantalla en Detalle y Ajustes (`DetailScreen`, `SettingsScreen`,
  `CalmBringIntoViewSpec`): sustituido `PivotBringIntoViewSpec` (activo por defecto en
  Android TV al 30 % del viewport) por `CalmBringIntoViewSpec`, migrado el detalle a
  `LazyColumn` con `heroBringIntoViewResponder` en el Hero para eliminar los reajustes
  verticales al moverse entre controles visibles, y corregida la actualización prematura de
  `lastPlayedEpisodeId` al abrir el menú del episodio.

## [2.5.18] - 2026-12-04

### Mejorado

- Temporadas en Series (`DetailScreen` y `SeasonActionDialog`): retirado el botón suelto de
  marcar temporada de la cabecera de `Capítulos`; al mantener pulsado **OK** sobre cualquier
  chip de temporada (solo visible en series con más de una temporada) se abre un menú
  limpio para marcarla vista/no vista o ver sus capítulos, con protección frente a clics
  accidentales al soltar la pulsación larga.

## [2.5.17] - 2026-12-04

### Mejorado

- Ergonomía en Series (`DetailScreen` y `SeriesManagementComponents`): eliminada la barra
  inferior bajo el carrusel de capítulos; el botón **Marcar temporada vista / Temporada
  vista** pasa al margen izquierdo bajo el título `Capítulos` (y se habilita pulsación larga
  en chips de temporada); pulsar un capítulo abre directamente su panel centrado con
  sinopsis breve, foco inicial en **Reproducir / Reanudar** y acceso inmediato a versiones
  (`Auto / Pack / Capítulo`) y marcado de visto.

### Corregido

- *Shaking* en botones del Hero (`MasterFilmTrigger`, `CinemaOrbitDial`, `DetailScreen`):
  eliminadas las animaciones de escala al enfocar (`1.02f` / `1.06f`) y limitado
  `animateScrollTo(0)` a cuando el foco entra al Hero desde secciones inferiores.
- Navegación en Ajustes (`SettingsScreen`): limitado `upRequester` únicamente al primer
  elemento de la barra lateral (*Jellyfin*) para evitar que pulsar **Arriba** en las demás
  categorías salte directamente al menú superior; fijada escala estática `1.0f`.

## [2.5.16] - 2026-12-04

### Corregido

- Ficha de detalle (`DetailScreen`, `MasterFilmTrigger`): respetados los tres modos de
  apariencia de botones (**Solo iconos**, **Solo texto**, **Iconos y texto**) tanto en las
  acciones secundarias del Hero (Ir a serie, Favoritos, Tráiler, Visto) como en los controles
  de temporada y de episodio.
- Limpieza visual de series y diálogos: retirado el texto de ayuda bajo el título de
  episodios, eliminados los conteos de relleno en la cabecera y chips de temporada (conservando
  el check discreto al completarse), y eliminados los bordes en reposo de las filas del menú
  de episodio.

## [2.5.15] - 2026-12-04

### Mejorado

- Gestión de series frente a películas (`DetailScreen` y `DetailViewModel`): retirada la tira
  genérica de versiones del Hero en series; las versiones se eligen y cargan bajo demanda por
  episodio desde la barra rápida inferior o mediante pulsación larga (`onLongClick`) sobre
  cualquier tarjeta de episodio.
- Clasificación clara de fuentes (`MediaVersionClassifier` y selector compartido en detalle y
  reproductor): agrupación e insignias diferenciadas para **Selección automática** (`AUTO`),
  **Packs de temporada** (`PACK`) y **Capítulos individuales** (`CAPÍTULO`), además de
  metadatos técnicos y tamaño.
- Marcado de visto por temporada y episodio: progreso y check (`✓`) en cada chip de temporada,
  botón **Marcar temporada vista / Temporada vista** junto a la cabecera de capítulos, menú
  contextual de episodio (reproducir, reanudar, elegir versión, marcar visto, reiniciar
  progreso y ver ficha) y refresco sincronizado de `NextUp` y progreso total de la serie.

### Corregido

- Contraste de foco y selección en Android TV: eliminada la anulación de color en chips de
  versión/temporada y ajustado el contraste del icono, texto secundario e insignias en las
  listas de versiones para que el elemento seleccionado siga siendo legible al enfocarse.

## [2.5.14] - 2026-12-04

### Corregido

- Overlay de preparación de torrents (`TorrentPreparationOverlay`): la alternativa rápida de
  versión ya no aparece ni recibe el foco al iniciar una carga normal (solo se ofrece ante
  error, fuente no disponible o 10 s sin progreso) y se ignoran pulsaciones duplicadas en
  curso para evitar descargas accidentales en el servidor.
- Diseño del overlay en Android TV: ampliado el contenedor, sustituida la fila de acciones
  por `FlowRow` con ancho máximo para la alternativa y texto de botones en una sola línea
  para evitar que «Cancelar» se parta en vertical; añadida pastilla de fase y tarjeta
  translúcida con motivo, barra de progreso y tiempo estimado restante (`ETA`).

## [2.5.13] - 2026-12-04

### Corregido

- Continuar viendo (progreso real): persistido `runTimeTicks` en Room (`MIGRATION_23_24`),
  codec de snapshot y `MediaItem` (con fallback a `MediaSources`, `PlayedPercentage` y la
  duración real detectada por ExoPlayer) para que la barra de progreso de las tarjetas y del
  menú contextual muestre el porcentaje real reproducido en vez de quedar fija a la mitad;
  además se oculta en episodios de *A continuación* aún sin empezar.
- Reproductor (`.strm` y reanudación): sustituido `ClippingConfiguration` por
  `setMediaItem(..., startPositionMs)` para conservar la línea de tiempo real y evitar
  dobles saltos al reanudar o borrado de progreso al salir rápido. Protegido frente a
  `STATE_ENDED` prematuros, duraciones anómalas `< 60 s`, salidas `< 30 s` y errores fatales
  (incluido el botón «Volver» del overlay de error).
- Continuar viendo (orden y refresco): las temporadas antiguas (`T2:E1` ya emitidas antes
  de la última reproducción) dejan de saltar por delante de lo pausado hoy en *Seguir viendo*,
  y la Home espera brevemente al envío de `PlaybackStopped` antes de recargar la fila.

## [2.5.12] - 2026-12-04

### Corregido

- Continuar viendo: eliminado el solapamiento entre **Seguir viendo** (`Resume`) y
  **A continuación** (`NextUp`) que provocaba que un episodio siguiente sin reproducir
  sobrescribiera al capítulo pausado o alterara el orden real de reproducción.
- Persistencia y caché local: deduplicación dando prioridad a `Resume` al guardar en Room,
  sin inventar fechas sintéticas al persistir, limpieza de episodios obsoletos ya vistos o
  quitados en otro cliente, exclusión de películas con progreso `0` en la consulta local y
  refresco de Home sin sobrescribir la caché vigente del servidor.

## [2.5.11] - 2026-11-30

### Corregido

- Ficha de detalle del catálogo: el `.strm` multiversión (sin `release=`) es siempre la
  versión preseleccionada y aparece la primera; la recomendación del addon ya no se
  muestra como "Recomendada" ni se elige automáticamente. TOD resuelve la mejor fuente
  en cada reproducción según capacidades y disponibilidad.

## [2.5.10] - 2026-11-30

### Corregido

- Reproductor: al reanudar en un minuto avanzado, el `seekTo` anterior a `prepare()`
  hacía que ExoPlayer interpretara mal el contenedor MKV
  (`ERROR_CODE_PARSING_CONTAINER_MALFORMED`, "Formato no compatible o enlace de
  streaming no disponible"). La posición de inicio se entrega ahora en el `MediaItem`
  (`ClippingConfiguration.setStartPositionMs`), tanto en el primer candidato como en los
  fallbacks, y se eliminan los seeks previos a `prepare()`.

## [2.5.9] - 2026-11-30

### Corregido

- Reproductor: al reanudar una película en un minuto avanzado, un `AudioStreamIndex`
  arrastrado de otra sesión podía provocar `ERROR_CODE_AUDIO_TRACK_INIT_FAILED`.
  Medusa ahora suelta el índice forzado y reintenta DirectPlay en la misma posición
  antes de mostrar el error; no pide transcodificación para un fichero local h264+AAC.

## [2.5.8] - 2026-11-30

### Corregido

- Selector de versiones: el `.strm` principal (multiversión, sin `release=`) vuelve a ser
  siempre la primera opción y la elegida por defecto. Las variantes 4K/1080p van detrás
  y solo se usan si el usuario las elige explícitamente.
- Reproductor: cuando el plugin marca `recommendation_pending` (TOD recomienda una versión
  pero Jellyfin aún no expone su MediaSource durante un refresco), Medusa no elige la
  primera fuente compatible; mantiene el `.strm` principal y deja que TOD resuelva la
  mejor versión de forma dinámica en cada petición.

## [2.5.7] - 2026-11-30

### Corregido

- Reproductor (TOD/Jellyfin): aunque `PlaybackInfo` pedía `EnableTranscoding=false`, el
  resolvedor añadía `TranscodingUrl` como candidato y Jellyfin volvía a lanzar HLS/ffmpeg
  en el servidor. En el modo todoterreno ya no se añade esa URL; solo queda como escape
  manual desde la UI de error.

## [2.5.5] - 2026-11-30

### Añadido

- Reproductor (TOD / plugin `1.2.0.14`): modo todoterreno. `PlaybackInfo` se pide con
  `EnableTranscoding=false`, DirectPlay y DirectStream activos, de modo que Jellyfin no
  lanza HLS/ffmpeg en el servidor (N150) aunque la política de usuario permita transcodificar.
- Perfil Jellyfin: `dts`/`dca`/`truehd`/`mlp` se declaran cuando el decoder FFmpeg
  empaquetado los soporta (`FfmpegLibrary.supportsFormat`), decodificándolos a PCM en el
  dispositivo. El passthrough HDMI sigue siendo preferente cuando está disponible.

### Corregido

- Si una pista de audio falla, Medusa renegocia `AudioStreamIndex` o cambia de versión
  antes que pedir transcodificación al servidor; la transcodificación queda como escape
  manual desde la UI de error.

## [2.5.4] - 2026-11-29

### Corregido

- Reproductor (Catálogo / `.strm`): cuando Jellyfin entrega una fuente como fichero completo (`Protocol = File`, ya descargado o en `/mnt/fichier`), Medusa mantiene únicamente el `lease` de protección cada 20 s y desactiva el modo *On-Demand* para no cortar ni reiniciar ExoPlayer desde cero tras 45 s de buffer, evitando además forzar transcodificación en arranques lentos y permitiendo la precarga asíncrona del índice `Cues` del MKV.
- Perfil Jellyfin (`SubtitleProfiles`): prioriza el método `Embed` antes que `External` en los códecs de subtítulos compatibles con ExoPlayer para impedir que Jellyfin lance extracciones `ffmpeg` en el servidor sobre pistas incrustadas en MKV.

## [2.5.3] - 2026-11-29

### Corregido

- Reproductor: al finalizar una película o capítulo (o producirse un error de lectura/EOF en los últimos segundos) se cierra la reproducción y pasa al siguiente título o salida automática sin reiniciar desde `00:00`, preservando la última posición válida y evitando candidatos progresivos no seekables en fallbacks.
- Reproductor (TheIntroDB): reconsulta `MediaSegments` tras `PlaybackStart` cuando la carga inicial llega vacía para recoger en la primera reproducción los segmentos obtenidos bajo demanda.

## [2.5.2] - 2026-11-28

### Corregido

- Reproductor (TOD / plugin `1.2.0.10`): cuando una fuente consultada está en cooldown (`UNAVAILABLE` / `stream_bad_swarm`) o no disponible, se muestra el estado real y se ofrece la alternativa recomendada (`recommended_media_source_id` / `recommended_release_id`) mediante un botón directo en el overlay sin arrancar otra versión automáticamente.

## [2.5.1] - 2026-11-27

### Añadido

- Favoritos y catálogos: nueva opción de ordenación por **fecha de añadido** (`DateCreated` de Jellyfin, más recientes primero), establecida como orden predeterminado en la pantalla de Favoritos.

### Corregido

- Favoritos: corregida la navegación de foco hacia arriba desde el botón de ordenación para pasar por la barra de filtros (`Ocultar vistos` / formato) antes de subir a la barra superior, eliminado el `FocusRequester` duplicado y reiniciado el scroll al cambiar de filtro.

## [2.5.0] - 2026-11-27

### Añadido

- Sincronización con el plugin Medusa de Jellyfin: soporte para proxy TMDB gestionado por el servidor (`/Medusa/Tmdb/`) y sincronización de credenciales Trakt entre dispositivos del mismo usuario Jellyfin, manteniendo prioridad para las credenciales locales y modo *fail-open* si el plugin no está disponible.

### Corregido

- Proxy TMDB enrutado de forma uniforme en portada, detalle, géneros, plataformas, índice de colecciones y enriquecimiento en segundo plano sin requerir clave local.
- Sincronización automática al iniciar sesión en Jellyfin, limpieza al desvincular o cambiar de cuenta y restricción estricta de cabeceras de autorización en redirecciones HTTP.

## [2.4.2-beta.8] - 2026-11-26

### Cambiado

- Sincronización con Jellyfin: se incrementa `SYNC_ALGORITHM_VERSION` a `5` para forzar una única resincronización completa automática tras actualizar, purgando títulos y episodios eliminados del servidor y recuperando elementos omitidos en sincronizaciones incrementales previas.

## [2.4.2-beta.7] - 2026-11-25

### Corregido

- Reproductor On-Demand (TOD): se desactiva la lectura asíncrona de Cues al final del MKV en TOD para evitar errores de `Range` EOF, se recuperan bloqueos/rebuffer y errores HTTP 503 consultando `/Medusa/Status/{itemId}` sin quemar pistas de audio y se renueva/libera el *lease* en el servidor (`Medusa/Lease/{itemId}`).
- Reproductor: ajuste en los candidatos de reproducción directa (.strm y fuentes alternativas) con extensión efectiva para mejorar la compatibilidad con Jellyfin.
- Sincronización con Jellyfin: se purgan de la caché local los títulos borrados en Jellyfin (tanto en sincronización delta como completa) junto a sus episodios huérfanos, y se evita marcar como vistas las series vacías sin episodios (`totalItemCount <= 0`).

## [2.4.2-beta.6] - 2026-11-24

### Corregido

- Overlay TOD: la barra, la ETA y el aviso de "conectando con peers" salen del mismo valor
  (búfer contiguo o datos descargados). Antes la barra podía ir al 98 % mientras el texto decía
  que seguía conectando, o al revés.
- Reproductor: si tras 45 s montado no ha entrado ni un byte, se reintenta una vez la resolución
  del stream. Cubre el estado colgado en "Cargando reproducción…" que dejaba un fallo previo de
  preparación, sin peticiones al servidor.
- Reproductor: el `PlayerStreamInfo` de respaldo de `retryWithTranscoding` conserva `isOnDemand`,
  para que el watchdog de 15 min no vuelva a 75 s después de un reintento.

## [2.4.2-beta.5] - 2026-11-24

### Corregido

- Reproductor: se eleva el timeout de resolución inicial a 15 minutos (`TORRENT_PREP_TIMEOUT_MS`) para streams On-Demand (TOD), evitando que el watchdog de 75 s salte prematuramente mientras Jellyfin y el enjambre torrent completan el buffer inicial.
- Overlay TOD: corrección del cálculo y visualización del buffer cuando `buffer_bytes` es nulo o 0 pero `downloaded_bytes` ya contiene datos (>0 MB), garantizando que el porcentaje y la barra de progreso reflejen el avance real en la interfaz.

## [2.4.2-beta.4] - 2026-11-23

### Corregido

- Reproductor: se inhibe el timeout de resolución de 75 s mientras el overlay de preparación TOD esté activo, y se prioriza el overlay frente a la carga de contenido. Se valida además el estado real del reproductor tras alcanzar STATE_READY para evitar falsos positivos durante la reproducción.

### Eliminado

- Restos del antiguo explorador espacial (constelación/nebula): canvas, motores, atractores, grid
  y sus tests, sin referencias desde la UI. Descubrir queda documentado como un rail de temáticas
  con filtros AND y `BACK` para deshacer.

### Cambiado

- Rebranding: el puente pasa de Catalogo a Medusa.
- README reescrito como landing: estado actual, instalación, configuración inicial, arquitectura,
  privacidad y enlaces a los documentos técnicos. `README.en.md` queda alineado.
- Pantallas de carga del reproductor y de preparación de torrent sin tarjetas contenedoras: layout
  plano, menos iconos y adornos, textos e indicadores mínimos. La medusa vuelve al buffering.

### Corregido

- Favoritos abre ordenado por año descendente y el corazón de favorito vuelve a mostrarse en todas
  las tarjetas. Los badges de visto y favorito usan el acento activo.
- Comprobación anti-rollback del APK descargado: se usa `PackageInfoCompat` para no llamar a
  `longVersionCode` en API 26–27.

### Documentación

- `DESIGN.md` se reescribe con los tokens, radios, tipografía, movimiento y pantallas reales.
- Se sincronizan versiones, conteo de pruebas, canales OTA, comandos Gradle, botón táctil y
  catálogos manuales en README, PRODUCT, CONTRIBUTING, SECURITY y `docs/`.

## [2.4.1] - 2026-11-23

### Añadido

- Selector de canal en Ajustes → Acerca de: **Estable** o **Beta**. La elección se guarda y el
  actualizador lee el manifiesto del canal correspondiente.
- Aviso al cambiar de canal: desde una beta más nueva no se puede bajar a una estable anterior;
  el equipo vuelve a estable con la siguiente publicación estable.

## [2.4.0] - 2026-11-23

Primera estable de la etapa 2.4.0. Sustituye a `2.3.12`, cambia la identidad a `tv.medusa.app` y
cierra la beta pública.

> **Migración desde `tv.medusa.app.beta`:** instala esta versión y desinstala la antigua. Android
> las trata como apps distintas; ajustes, servidor Jellyfin y clave TMDB no se migran.

### Añadido

- Identidad cinematográfica: tinta `#04060A`, cian eléctrico `#00D2FF`, cobalto `#0B5EFF`, aqua
  `#8BFFFF`, ámbar `#E5A44D`, oro `#D4AF37` y nota `#FACC15`.
- DM Sans variable como única familia tipográfica, con escala de diez pies (36/24/16/13/11).
- Dock de iconos de 18 dp, foco de 1,5 dp sobre el póster, `zIndex(10f)` y título a plena
  luminosidad.
- Estudio de diseño en `docs/index.html` y `docs/ESTUDIO.md`.
- Documentación: README bilingüe, arquitectura, contribución, seguridad, changelog, licencia
  GPL-3.0, plantillas de issue y de PR.
- TOD con el plugin de Jellyfin: `Prepare`, buffer y `stream_ready`.
- Canales estable y beta con manifiestos OTA separados, `versionCode` automático que nunca
  retrocede y migración a `tv.medusa.app`.
- QR local para enlaces y activaciones, sin depender de un generador externo.
- Top 10 con números tipográficos de titanio y anchura adaptativa para leer el 10 completo.

### Cambiado

- La app pasa a `tv.medusa.app`. Los equipos que venían de `tv.medusa.app.beta` deben instalar
  esta versión una vez y desinstalar la antigua.
- Se retira el sistema Pro/VIP heredado de la etapa comercial: edición, compras, trial,
  entitlement de servidor y badge PRO. Todas las funciones quedan disponibles sin licencia.
- La navegación vuelve al dock de iconos: el foco no exige OK y la barra admite iconos, texto o
  ambos.
- Las tarjetas conservan su opacidad y no escalan; el foco se lee por borde, zIndex y el título.
- Se eliminan el spotlight, la atenuación de vecinos y las animaciones autónomas.
- Los neutros pasan a zinc y grafito; el texto principal es blanco puro sobre tinta abisal.
- Se retira Fraunces y la estructura editorial. La única voz display variable son los ClearLogo.

### Corregido

- Legibilidad y restos de la plantilla anterior detectados en un televisor real.
- Contraste de los textos secundarios y de los metadatos.
- Foco de la navegación y de los carruseles tras el cambio de estructura.
- Botones de acción y diálogos: el reposo es neutro y solo el foco usa el acento; antes el botón
  primario se pintaba como enfocado siempre.
- Play del hero, la ficha y el reproductor: reposo neutro como el resto de acciones, con el acento
  reservado al foco.
- Ficha: el botón Reproducir recupera el foco al entrar y al volver del reproductor, sin exigir
  mover el mando.
- Buscar: los pósters pasan a tres columnas y quedan por debajo del tamaño de Descubrir.
- Buscar: el micrófono y el modo de teclado son accesibles con ARRIBA y DERECHA desde las teclas.

### Descartado

- La metáfora de corriente ondulada, sonar y batimetría.
- La navegación tipográfica con subrayado.
- La capa Material TV con tabs pill, escala 1,1x y chips de 48 dp.

### Seguridad

- Sin cambios de modelo de seguridad en esta pasada. Se mantienen el cifrado de credenciales, el
  pin TLS, la verificación SHA-256 del OTA y el modo fail-closed.

## [2.3.12] - 2026-11-22

### Añadido

- Distribución pública mediante APK firmado en GitHub Releases.
- Manifiesto OTA en `docs/api/version.json` con `versionCode`, `versionName`, `forceUpdate`,
  `killSwitch`, `apkUrl` y `apkSha256`.
- Actualización desde la app con verificación de origen, tamaño y SHA-256.

### Cambiado

- La distribución deja de depender de Firebase y de Google Play. La app se actualiza desde
  Releases.
- El `applicationId` se mantiene en `tv.medusa.app.beta` para conservar la continuidad de la beta.

### Notas

- `versionCode`: `1000159`. `versionName`: `2.3.12`.
- APK: `Medusa.apk`, 15,2 MB.
- SHA-256 publicado en el manifiesto OTA y en la página del Release.

[2.4.1]: https://github.com/GitCorion/Medusa/releases/tag/v2.4.1
[2.4.0]: https://github.com/GitCorion/Medusa/releases/tag/v2.4.0
[2.3.12]: https://github.com/GitCorion/Medusa/releases/tag/v2.3.12
