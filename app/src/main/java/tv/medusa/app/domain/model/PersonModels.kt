package tv.medusa.app.domain.model

import androidx.compose.runtime.Immutable

/**
 * Representa una persona (reparto, dirección o creador) en fichas, buscador y favoritos.
 */
@Immutable
data class PersonSummary(
    val id: String,
    val tmdbId: Long? = null,
    val jellyfinId: String? = null,
    val name: String,
    val role: String? = null,
    val department: String? = null,
    val profileUrl: String? = null,
    val isFavorite: Boolean = false,
    val favoritedAtMs: Long? = null
)

/**
 * Detalle completo de una persona con su biografía y filmografía dividida entre
 * títulos disponibles en la biblioteca local y otros créditos de TMDB.
 */
@Immutable
data class PersonDetail(
    val summary: PersonSummary,
    val biography: String? = null,
    val birthday: String? = null,
    val deathday: String? = null,
    val placeOfBirth: String? = null,
    val knownForDepartment: String? = null,
    val inLibraryCredits: List<MediaItem> = emptyList(),
    val otherCredits: List<MediaItem> = emptyList()
)

fun buildCanonicalPersonId(tmdbId: Long?, jellyfinId: String?): String = when {
    tmdbId != null && tmdbId > 0L -> "tmdb-person-$tmdbId"
    !jellyfinId.isNullOrBlank() -> "jf-person-$jellyfinId"
    else -> ""
}

/**
 * Actualiza el estado `isFavorite` de una lista de personas respecto a los favoritos actuales.
 */
fun List<PersonSummary>.withFavoriteFlags(favorites: List<PersonSummary>): List<PersonSummary> {
    if (isEmpty()) return this
    val favIds = favorites.map { it.id }.toHashSet()
    val favTmdbIds = favorites.mapNotNull { it.tmdbId }.toHashSet()
    val favJfIds = favorites.mapNotNull { it.jellyfinId }.toHashSet()
    return map { person ->
        val isFav = person.id in favIds ||
            (person.tmdbId != null && person.tmdbId in favTmdbIds) ||
            (!person.jellyfinId.isNullOrBlank() && person.jellyfinId in favJfIds)
        if (person.isFavorite != isFav) person.copy(isFavorite = isFav) else person
    }
}
