package tv.medusa.app.data.remote.jellyfin

/**
 * Alcance de una fuente/versión dentro de una serie o película.
 */
enum class VersionScope {
    /** `.strm` multiversión principal: TOD elige la mejor fuente en reproducción. */
    AUTO,
    /** Torrent de temporada completa, pack o serie íntegra. */
    PACK,
    /** Torrent de un capítulo individual. */
    EPISODE,
    /** Versión directa o de película sin alcance de temporada/capítulo. */
    OTHER
}

/** Disponibilidad real en el servidor de una versión concreta. */
enum class VersionAvailability {
    /** Ya descargada o en biblioteca en el servidor (arranque inmediato). */
    READY_LOCAL,
    /** Torrent vivo bajo demanda: se descargará al seleccionarlo. */
    ON_DEMAND,
    /** Sin estado local conocido (fuente AUTO o biblioteca directa sin TOD). */
    UNKNOWN
}

data class ClassifiedMediaVersion(
    val mediaSource: JellyfinMediaSourceDto,
    val medusaVersion: MedusaVersionDto?,
    val scope: VersionScope,
    val displayTitle: String,
    val technicalMeta: String?,
    val sizeText: String?,
    val isCompatible: Boolean,
    val isAvailable: Boolean,
    val isRecommended: Boolean,
    val availability: VersionAvailability = VersionAvailability.UNKNOWN
)

/**
 * Clasifica y ordena las versiones reproducibles para distinguir con claridad:
 * - Selección automática (`.strm` multiversión)
 * - Packs de temporada / serie completa
 * - Capítulos sueltos
 *
 * En películas (`isSeriesContext = false`) nunca se etiqueta ninguna fuente como `PACK` o `EPISODE`.
 */
object MediaVersionClassifier {

    private val PACK_KEYWORD_REGEX = Regex(
        """(?i)(?:^|[^a-z0-9])(pack|completa|complete|integral|colecci[oó]n|full[\s._-]*season|season[\s._-]*pack|batch|all[\s._-]*episodes)(?:$|[^a-z0-9])"""
    )

    private val MULTI_EPISODE_RANGE_REGEX = Regex(
        """(?i)(?:S\d{1,2}\s*E\d{1,3}\s*[-~]\s*E?\d{1,3}|\bE\d{1,3}\s*[-~]\s*E?\d{1,3}\b|\b\d{1,2}x\d{1,3}\s*[-~]\s*(?:\d{1,2}x)?\d{1,3}\b|cap[ií]tulos?\s+\d+\s*[-a]\s*\d+)"""
    )

    private val SINGLE_EPISODE_REGEX = Regex(
        """(?i)(?:S\d{1,2}\s*E\d{1,3}\b|\b\d{1,2}x\d{1,3}\b|\bT\d{1,2}\s*[:._-]?\s*E\d{1,3}\b|(?:^|[^a-z0-9])(?:episodio|ep\.?|cap[ií]tulo|cap\.?)\s*\d{1,3}(?:$|[^a-z0-9]))"""
    )

    private val SEASON_ONLY_REGEX = Regex(
        """(?i)(?:^|[^a-z0-9])(?:S\d{1,2}|T\d{1,2}|temporada\s*\d{1,2}|season\s*\d{1,2})(?:$|[^a-z0-9])"""
    )

    fun classifyScope(
        mediaSource: JellyfinMediaSourceDto,
        medusaVersion: MedusaVersionDto? = null,
        isSeriesContext: Boolean = true
    ): VersionScope {
        if (JellyfinPlaybackSourceResolver.isMultiVersionSource(mediaSource)) {
            return VersionScope.AUTO
        }
        if (!isSeriesContext) {
            return VersionScope.OTHER
        }

        // Metadato explícito del addon (si el servidor lo envía).
        when (medusaVersion?.scope?.trim()?.lowercase()) {
            "pack", "season", "season_pack", "complete", "series" -> return VersionScope.PACK
            "episode", "single" -> return VersionScope.EPISODE
        }
        when (medusaVersion?.isPack) {
            true -> return VersionScope.PACK
            false -> return VersionScope.EPISODE
            null -> Unit
        }

        val combinedText = listOfNotNull(
            medusaVersion?.title,
            medusaVersion?.label,
            mediaSource.name,
            mediaSource.path?.substringAfterLast('/')
        ).joinToString(" ").trim()

        if (combinedText.isBlank()) return VersionScope.OTHER

        if (MULTI_EPISODE_RANGE_REGEX.containsMatchIn(combinedText)) {
            return VersionScope.PACK
        }

        if (SINGLE_EPISODE_REGEX.containsMatchIn(combinedText)) {
            return VersionScope.EPISODE
        }

        if (PACK_KEYWORD_REGEX.containsMatchIn(combinedText) ||
            SEASON_ONLY_REGEX.containsMatchIn(combinedText)
        ) {
            return VersionScope.PACK
        }

        return VersionScope.OTHER
    }

    fun classifyAndOrderVersions(
        sources: List<JellyfinMediaSourceDto>,
        medusaVersions: List<MedusaVersionDto> = emptyList(),
        recommendedVersionId: String? = null,
        supports4K: Boolean = true,
        supportsDolbyVision: Boolean = true,
        isSeriesContext: Boolean = true
    ): List<ClassifiedMediaVersion> {
        val ordered = JellyfinPlaybackSourceResolver.orderVersionsForUi(sources)
        val classified = ordered.mapIndexed { index, source ->
            val medusaMeta = medusaVersions.firstOrNull { ver ->
                (!ver.mediaSourceId.isNullOrBlank() && ver.mediaSourceId == source.id) ||
                    (ver.releaseId != null && ver.releaseId == MedusaVersionNegotiation.releaseFromPath(source.path))
            }
            val scope = classifyScope(
                mediaSource = source,
                medusaVersion = medusaMeta,
                isSeriesContext = isSeriesContext
            )
            val compatible = medusaMeta?.compatible ?: JellyfinPlaybackSourceResolver.isSourceCompatible(
                mediaSource = source,
                supports4K = supports4K,
                supportsDolbyVision = supportsDolbyVision
            )
            val availability = when {
                scope == VersionScope.AUTO -> VersionAvailability.UNKNOWN
                medusaMeta == null -> VersionAvailability.UNKNOWN
                medusaMeta.available -> VersionAvailability.READY_LOCAL
                else -> VersionAvailability.ON_DEMAND
            }
            val available = availability != VersionAvailability.ON_DEMAND
            val displayTitle = when (scope) {
                VersionScope.AUTO -> medusaMeta?.label?.takeIf { it.isNotBlank() }
                    ?: source.name?.takeIf { it.isNotBlank() }
                    ?: "Automática"
                else -> medusaMeta?.label?.takeIf { it.isNotBlank() }
                    ?: source.name?.takeIf { it.isNotBlank() }
                    ?: medusaMeta?.title?.takeIf { it.isNotBlank() }
                    ?: "Versión ${index + 1}"
            }
            val sizeText = medusaMeta?.sizeBytes?.takeIf { it > 0L }?.let { TodFormatUtils.formatBytes(it) }
            val technicalMeta = buildTechnicalMeta(medusaMeta, source, displayTitle)

            ClassifiedMediaVersion(
                mediaSource = source,
                medusaVersion = medusaMeta,
                scope = scope,
                displayTitle = displayTitle,
                technicalMeta = technicalMeta,
                sizeText = sizeText,
                isCompatible = compatible,
                isAvailable = available,
                isRecommended = source.id == recommendedVersionId || medusaMeta?.recommended == true,
                availability = availability
            )
        }

        return classified.sortedWith(
            compareBy<ClassifiedMediaVersion>(
                { scopeOrder(it.scope) },
                { if (it.isCompatible) 0 else 1 },
                {
                    when (it.availability) {
                        VersionAvailability.READY_LOCAL -> 0
                        VersionAvailability.UNKNOWN -> 1
                        VersionAvailability.ON_DEMAND -> 2
                    }
                }
            )
        )
    }

    private fun scopeOrder(scope: VersionScope): Int = when (scope) {
        VersionScope.AUTO -> 0
        VersionScope.PACK -> 1
        VersionScope.EPISODE -> 2
        VersionScope.OTHER -> 3
    }

    private fun buildTechnicalMeta(
        medusaMeta: MedusaVersionDto?,
        source: JellyfinMediaSourceDto,
        displayTitle: String
    ): String? {
        val parts = mutableListOf<String>()
        val titleLower = displayTitle.lowercase()

        medusaMeta?.quality?.trim()?.takeIf { it.isNotBlank() && !titleLower.contains(it.lowercase()) }?.let {
            parts.add(it)
        }
        if (medusaMeta?.dolbyVision == true && !titleLower.contains("dv") && !titleLower.contains("dolby")) {
            parts.add("Dolby Vision")
        }
        medusaMeta?.codec?.trim()?.takeIf { it.isNotBlank() && !titleLower.contains(it.lowercase()) }?.let {
            parts.add(it.uppercase())
        }
        medusaMeta?.audio?.trim()?.takeIf { it.isNotBlank() && !titleLower.contains(it.lowercase()) }?.let {
            parts.add(it)
        }
        if (parts.isEmpty()) {
            source.container?.trim()?.uppercase()?.takeIf {
                it.isNotBlank() && it != "STRM" && !titleLower.contains(it.lowercase())
            }?.let { parts.add(it) }
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }
}
