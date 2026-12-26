package tv.medusa.app.data.repository

import tv.medusa.app.data.local.db.JellyfinMediaEntity

/**
 * Mezcla de la fila "Continuar viendo": [Resume] (lo que está a medias) + [NextUp] (el siguiente
 * capítulo de cada serie), ordenada por **fecha real** de última reproducción.
 *
 * Reglas:
 * - La fecha de un ítem es la suya propia (`lastPlayedTicks`). Si el servidor no la manda —caso
 *   típico de [NextUp], que son episodios todavía sin reproducir— se hereda de la fecha de su serie,
 *   calculada respetando el orden de recencia que devuelve el servidor para [NextUp].
 * - Para las series en [NextUp], la lista devuelta por Jellyfin (`NextUp[0], NextUp[1], ...`) ya viene
 *   ordenada por el servidor por fecha de reproducción más reciente de cada serie. Las fechas se
 *   ajustan de forma monótona para preservar dicho orden de recencia del servidor sin desordenar por
 *   fechas obsoletas ni degradar ítems sin fecha al final.
 * - En empate de fecha gana [Resume] (el capítulo que dejaste a medias) frente al siguiente capítulo
 *   de la misma serie.
 * - Se desduplica por serie (`seriesId ?: id`): cada serie aparece una sola vez.
 */
/**
 * Solo los tipos hoja reproducibles (`Movie`, `Episode`) pertenecen a "Continuar viendo".
 * Contenedores como `Season`, `Series` o `BoxSet` no tienen media sources y Jellyfin devuelve
 * HTTP 400 si se intenta reproducirlos directamente.
 */
internal fun JellyfinMediaEntity.isContinueWatchingPlayable(): Boolean =
    type.equals("Movie", ignoreCase = true) || type.equals("Episode", ignoreCase = true)

internal fun mergeContinueWatching(
    resume: List<JellyfinMediaEntity>,
    nextUp: List<JellyfinMediaEntity>,
    seriesDates: Map<String, Long> = emptyMap()
): List<JellyfinMediaEntity> {
    val playableResume = resume.filter { it.isContinueWatchingPlayable() && !it.isPlayed }
    val playableNextUp = nextUp.filter { it.isContinueWatchingPlayable() && !it.isPlayed }
    val resumeKeys = HashSet<String>(playableResume.size)
    val nextUpFallbackDates = HashMap<String, Long>(playableNextUp.size)
    playableNextUp.forEach { item ->
        val key = item.seriesId ?: item.id
        val date = item.resolvedLastPlayed(seriesDates)
        if (date > 0L) {
            nextUpFallbackDates[key] = maxOf(nextUpFallbackDates[key] ?: 0L, date)
        }
    }

    val ranked = ArrayList<RankedContinueWatchingItem>(playableResume.size + playableNextUp.size)
    playableResume.forEachIndexed { index, item ->
        val key = item.seriesId ?: item.id
        resumeKeys.add(key)
        val ownOrSeriesDate = item.resolvedLastPlayed(seriesDates)
        val date = if (ownOrSeriesDate > 0L) ownOrSeriesDate else (nextUpFallbackDates[key] ?: 0L)
        val entity = if (date > 0L && item.lastPlayedTicks != date) item.copy(lastPlayedTicks = date) else item
        ranked += RankedContinueWatchingItem(entity, date, SOURCE_RESUME, index)
    }
    playableNextUp.forEachIndexed { index, item ->
        val key = item.seriesId ?: item.id
        // Si la serie/ítem ya está en Resume ("Seguir viendo"), NextUp ("A continuación") no
        // puede sobrescribir el episodio que el usuario dejó a medias.
        if (key in resumeKeys) return@forEachIndexed
        val date = item.resolvedLastPlayed(seriesDates)
        val entity = if (date > 0L && item.lastPlayedTicks != date) item.copy(lastPlayedTicks = date) else item
        ranked += RankedContinueWatchingItem(entity, date, SOURCE_NEXT_UP, index)
    }

    val dated = ranked
        .filter { it.date > 0L }
        .sortedWith(
            compareByDescending<RankedContinueWatchingItem> { it.date }
                .thenBy { it.source }
                .thenBy { it.position }
        )
    val undated = ranked
        .filter { it.date <= 0L }
        .sortedWith(
            compareBy<RankedContinueWatchingItem> { it.source }
                .thenBy { it.position }
        )

    val seenKeys = HashSet<String>(dated.size + undated.size)
    return (dated + undated)
        .map { it.entity }
        .filter { seenKeys.add(it.seriesId ?: it.id) }
}

/**
 * Versión para guardar en Room de lo que acaba de llegar del servidor: pone en cada ítem su fecha
 * real o, si no la trae, la heredada de su serie. La fecha que ya había se conserva con
 * `JellyfinDao.preserveKnownLastPlayedDates`.
 */
internal fun continueWatchingEntitiesToPersist(
    items: List<JellyfinMediaEntity>,
    seriesDates: Map<String, Long>
): List<JellyfinMediaEntity> = items.map { item ->
    val resolved = item.resolvedLastPlayed(seriesDates)
    if (resolved > 0L && item.lastPlayedTicks != resolved) {
        item.copy(lastPlayedTicks = resolved)
    } else {
        item
    }
}

/**
 * Fechas conocidas por **serie**:
 * 1. Primero se extraen las fechas conocidas para cada serie desde [resume], los propios ítems de [nextUp]
 *    y la base de datos ([knownFromDb]).
 * 2. Jellyfin devuelve [nextUp] (`nextUp[0]`, `nextUp[1]`, ...) ordenado strictly por la recencia de
 *    reproducción de cada serie (la serie vista más recientemente es la primera). Se aplica un ajuste
 *    monótono bidireccional sobre la secuencia de series para garantizar que:
 *    - Ninguna serie en NextUp se quede sin fecha (0).
 *    - El orden de recencia enviado por el servidor prevalezca sobre fechas antiguas o desfasadas almacenadas
 *      previamente en la base de datos local.
 */
internal fun seriesLastPlayedDates(
    resume: List<JellyfinMediaEntity>,
    nextUp: List<JellyfinMediaEntity>,
    knownFromDb: Map<String, Long> = emptyMap(),
    recentlyPlayed: List<JellyfinMediaEntity> = emptyList(),
    nowMs: Long = System.currentTimeMillis(),
    /** false para las fechas que se van a persistir: "ahora" es solo una clave de ordenación. */
    allowSyntheticPriority: Boolean = true
): Map<String, Long> {
    val dates = HashMap<String, Long>()

    // 1. Fechas reales desde el pasado: episodios terminados en Jellyfin
    recentlyPlayed.forEach { item ->
        val seriesId = item.seriesId ?: if (item.type.equals("Series", ignoreCase = true)) item.id else null
        if (seriesId != null && item.lastPlayedTicks > 0L) {
            dates[seriesId] = maxOf(dates[seriesId] ?: 0L, item.lastPlayedTicks)
        }
    }

    // 2. Fechas reales desde el pasado: episodios a medias en Resume
    resume.forEach { item ->
        val seriesId = item.seriesId ?: return@forEach
        if (item.lastPlayedTicks > 0L) {
            dates[seriesId] = maxOf(dates[seriesId] ?: 0L, item.lastPlayedTicks)
        }
    }

    // 3. Fechas reales desde el pasado: guardadas en Room
    nextUp.forEach { item ->
        val seriesId = item.seriesId ?: return@forEach
        if (!dates.containsKey(seriesId)) {
            val known = if (item.lastPlayedTicks > 0L) item.lastPlayedTicks else knownFromDb[seriesId]
            if (known != null && known > 0L) {
                dates[seriesId] = known
            }
        }
    }

    // 4. Si el episodio de NextUp es una novedad real (nueva temporada o capítulo emitido
    // después de la última reproducción conocida), usamos su fecha real de estreno (`premiereDateMs`)
    // como clave de ordenación en memoria.
    // Así una serie que vuelve tras meses/años sube a los primeros puestos para no perderla,
    // pero nunca recibe una fecha sintética ("ahora + 1s") que sobrescriba el slot #1 de lo que
    // el usuario acaba de reproducir o pausar.
    // Nunca se aplica a series que ya tienen un episodio a medias en Resume.
    val resumeSeriesIds = resume.mapNotNull { it.seriesId }.toSet()

    if (allowSyntheticPriority) {
        nextUp.forEach { item ->
            val seriesId = item.seriesId ?: return@forEach
            if (seriesId in resumeSeriesIds) return@forEach
            val lastPlayed = dates[seriesId] ?: 0L
            val epPremiere = item.qualifyingNewPremiereDateMs(lastPlayed, nowMs)
            if (epPremiere != null) {
                dates[seriesId] = maxOf(dates[seriesId] ?: 0L, epPremiere)
            }
        }
    }

    // 5. Para series en NextUp que no tienen fecha conocida y no son capítulos nuevos:
    // Se ordenan en el PASADO (por debajo de cualquier reproducción real conocida), solo en memoria.
    // Al persistir en Room (`allowSyntheticPriority = false`) nunca se inventan fechas sintéticas.
    if (!allowSyntheticPriority) return dates

    val seriesList = nextUp.mapNotNull { it.seriesId }.distinct()
    if (seriesList.isEmpty()) return dates

    val minKnownDate = (dates.values + resume.map { it.lastPlayedTicks } + recentlyPlayed.map { it.lastPlayedTicks })
        .filter { it > 0L }
        .minOrNull()
        ?: (nowMs - 30L * 86400_000L)

    var fallbackBase = maxOf(1L, minKnownDate - 1000L)

    for (seriesId in seriesList) {
        if ((dates[seriesId] ?: 0L) <= 0L) {
            dates[seriesId] = fallbackBase
            fallbackBase = maxOf(1L, fallbackBase - 1000L)
        }
    }

    return dates
}

/**
 * Devuelve la fecha real de estreno (`premiereDateMs`) cuando este episodio de NextUp
 * representa una novedad real (nueva temporada o capítulo emitido después de la última
 * reproducción conocida, y no en el futuro). Devuelve `null` si no hay fecha de estreno
 * fiable, evitando fechas sintéticas que sobrescriban el primer slot de Continuar viendo.
 */
internal fun JellyfinMediaEntity.qualifyingNewPremiereDateMs(
    lastPlayedDate: Long,
    nowMs: Long = System.currentTimeMillis()
): Long? {
    if (!type.equals("Episode", ignoreCase = true)) return null
    val premiere = premiereDateMs?.takeIf { it > 0L && it <= nowMs } ?: return null

    // 1. Temporada nueva o episodio emitido después de la última reproducción conocida
    if (lastPlayedDate > 0L && premiere > lastPlayedDate) {
        return premiere
    }

    // 2. Sin fecha previa conocida, estreno muy reciente (últimos 14 días)
    val fourteenDaysAgo = nowMs - 14L * 86_400_000L
    if (lastPlayedDate <= 0L && premiere > fourteenDaysAgo) {
        return premiere
    }

    return null
}

/**
 * Determina si este episodio de NextUp representa una novedad relevante (nueva temporada o
 * capítulo recién emitido) con fecha real de estreno.
 */
internal fun JellyfinMediaEntity.isNewSeasonOrPremiere(
    lastPlayedDate: Long,
    nowMs: Long = System.currentTimeMillis()
): Boolean = qualifyingNewPremiereDateMs(lastPlayedDate, nowMs) != null

/** Fecha real de última reproducción del ítem, o la heredada de su serie, o 0 si no se sabe. */
internal fun JellyfinMediaEntity.resolvedLastPlayed(seriesDates: Map<String, Long>): Long = when {
    lastPlayedTicks > 0L -> lastPlayedTicks
    seriesId != null -> seriesDates[seriesId] ?: 0L
    else -> 0L
}

private const val SOURCE_RESUME = 0
private const val SOURCE_NEXT_UP = 1

private data class RankedContinueWatchingItem(
    val entity: JellyfinMediaEntity,
    val date: Long,
    val source: Int,
    val position: Int
)
