package tv.medusa.app.util

import android.net.Uri
import tv.medusa.app.ui.screens.medusa.MediaFormat

/**
 * Validated, strictly local deep links accepted under the `medusa://` scheme.
 *
 * Security & privacy invariants:
 * - Never accepts credentials, server URLs, tokens, or user IDs via intent parameters.
 * - All actions operate strictly against the session currently authenticated on this device.
 * - Unknown schemes/hosts, malformed IDs, and oversized query payloads are ignored (`null`).
 */
sealed interface MedusaDeepLink {
    data class Player(val itemId: String) : MedusaDeepLink
    data class Detail(val itemId: String) : MedusaDeepLink
    data class Discover(
        val format: MediaFormat? = null,
        val tags: List<String> = emptyList(),
        val hideWatched: Boolean? = null
    ) : MedusaDeepLink
    data class Search(val query: String) : MedusaDeepLink
    data object Resume : MedusaDeepLink

    companion object {
        const val SCHEME = "medusa"
        const val MAX_TAGS = 6
        const val MAX_TAG_LENGTH = 40
        const val MAX_QUERY_LENGTH = 80
        private val ITEM_ID_REGEX = Regex("^[A-Za-z0-9_-]{1,80}$")

        fun fromUri(uri: Uri?): MedusaDeepLink? {
            if (uri == null) return null
            val scheme = uri.scheme ?: return null
            val host = uri.host ?: return null
            val queryParams = buildMap {
                for (name in uri.queryParameterNames) {
                    uri.getQueryParameter(name)?.let { put(name, it) }
                }
            }
            val singlePathSegment = uri.pathSegments?.takeIf { it.size == 1 }?.firstOrNull()
            return parse(
                scheme = scheme,
                host = host,
                lastPathSegment = singlePathSegment,
                queryParams = queryParams
            )
        }

        /**
         * Pure parser kept free of Android `Uri` dependencies for fast JVM unit testing.
         */
        fun parse(
            scheme: String?,
            host: String?,
            lastPathSegment: String?,
            queryParams: Map<String, String> = emptyMap()
        ): MedusaDeepLink? {
            if (!SCHEME.equals(scheme?.trim(), ignoreCase = true)) return null
            return when (host?.trim()?.lowercase()) {
                "player" -> validateItemId(lastPathSegment)?.let { Player(it) }
                "detail" -> validateItemId(lastPathSegment)?.let { Detail(it) }
                "discover" -> {
                    val format = parseFormat(queryParams["format"])
                    val tags = parseTags(queryParams["tags"])
                    val hideWatched = parseBooleanFlag(queryParams["hideWatched"])
                    Discover(format = format, tags = tags, hideWatched = hideWatched)
                }
                "search" -> {
                    val q = sanitizeText(queryParams["q"], MAX_QUERY_LENGTH)
                    if (q.isEmpty()) null else Search(q)
                }
                "resume" -> Resume
                else -> null
            }
        }

        fun validateItemId(raw: String?): String? {
            val trimmed = raw?.trim() ?: return null
            return trimmed.takeIf { ITEM_ID_REGEX.matches(it) }
        }

        private fun parseFormat(raw: String?): MediaFormat? = when (raw?.trim()?.lowercase()) {
            "movies", "movie", "peliculas", "pelicula" -> MediaFormat.MOVIES
            "series", "serie", "tv", "shows" -> MediaFormat.SERIES
            "all", "todo", "todos" -> MediaFormat.ALL
            else -> null
        }

        private fun parseBooleanFlag(raw: String?): Boolean? = when (raw?.trim()?.lowercase()) {
            "true", "1", "yes", "si" -> true
            "false", "0", "no" -> false
            else -> null
        }

        private fun parseTags(raw: String?): List<String> {
            if (raw.isNullOrBlank()) return emptyList()
            val seen = HashSet<String>()
            val out = ArrayList<String>(MAX_TAGS)
            for (part in raw.split(",")) {
                val cleaned = sanitizeText(part, MAX_TAG_LENGTH)
                if (cleaned.isEmpty()) continue
                val key = cleaned.lowercase()
                if (seen.add(key)) {
                    out.add(cleaned)
                    if (out.size >= MAX_TAGS) break
                }
            }
            return out
        }

        private fun sanitizeText(raw: String?, maxLength: Int): String {
            if (raw.isNullOrEmpty()) return ""
            val sb = StringBuilder(minOf(raw.length, maxLength))
            var lastWasSpace = true
            for (ch in raw) {
                val out = if (ch.isISOControl() || ch.isWhitespace()) ' ' else ch
                if (out == ' ') {
                    if (lastWasSpace) continue
                    lastWasSpace = true
                } else {
                    lastWasSpace = false
                }
                sb.append(out)
                if (sb.length >= maxLength) break
            }
            return sb.toString().trim()
        }
    }
}
