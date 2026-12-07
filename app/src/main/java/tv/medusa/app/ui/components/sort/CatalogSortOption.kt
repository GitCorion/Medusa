package tv.medusa.app.ui.components.sort

import tv.medusa.app.R
import tv.medusa.app.domain.model.MediaItem
import tv.medusa.app.domain.model.PersonSummary

/**
 * Elemento renderizable en la cuadrícula de Favoritos (película/serie o persona).
 */
sealed interface FavoriteGridItem {
    val id: String
    val title: String
    val favoritedAtMs: Long?
    val dateCreatedMs: Long?
    val premiereDateMs: Long?
    val year: Int?
    val rating: Float?

    data class Media(val item: MediaItem) : FavoriteGridItem {
        override val id: String get() = "media_${item.id}"
        override val title: String get() = item.title
        override val favoritedAtMs: Long? get() = item.favoritedAtMs
        override val dateCreatedMs: Long? get() = item.dateCreatedMs
        override val premiereDateMs: Long? get() = item.premiereDateMs
        override val year: Int? get() = item.year
        override val rating: Float? get() = item.rating
    }

    data class Person(val person: PersonSummary) : FavoriteGridItem {
        override val id: String get() = "person_${person.id}"
        override val title: String get() = person.name
        override val favoritedAtMs: Long? get() = person.favoritedAtMs
        override val dateCreatedMs: Long? get() = null
        override val premiereDateMs: Long? get() = null
        override val year: Int? get() = null
        override val rating: Float? get() = null
    }
}

/**
 * Criterios de ordenación para vistas de catálogo en cuadrícula ("muro") de Medusa TV.
 */
enum class CatalogSortOption(
    val labelRes: Int,
    val shortLabelRes: Int
) {
    DEFAULT(R.string.sort_default, R.string.sort_default_short),
    FAVORITE_ADDED_DESC(R.string.sort_favorite_added_desc, R.string.sort_favorite_added_desc_short),
    DATE_ADDED_DESC(R.string.sort_date_added_desc, R.string.sort_date_added_desc_short),
    TITLE_ASC(R.string.sort_title_asc, R.string.sort_title_asc_short),
    TITLE_DESC(R.string.sort_title_desc, R.string.sort_title_desc_short),
    YEAR_DESC(R.string.sort_year_desc, R.string.sort_year_desc_short),
    YEAR_ASC(R.string.sort_year_asc, R.string.sort_year_asc_short),
    RATING_DESC(R.string.sort_rating_desc, R.string.sort_rating_desc_short);

    fun sort(items: List<MediaItem>): List<MediaItem> {
        return when (this) {
            DEFAULT -> items
            FAVORITE_ADDED_DESC -> items.sortedWith(
                compareByDescending<MediaItem> { it.favoritedAtMs ?: 0L }
                    .thenByDescending { it.dateCreatedMs ?: 0L }
                    .thenByDescending { it.premiereDateMs ?: 0L }
                    .thenByDescending { it.year ?: 0 }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            )
            DATE_ADDED_DESC -> items.sortedWith(
                compareByDescending<MediaItem> { it.dateCreatedMs ?: 0L }
                    .thenByDescending { it.premiereDateMs ?: 0L }
                    .thenByDescending { it.year ?: 0 }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            )
            TITLE_ASC -> items.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
            TITLE_DESC -> items.sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title })
            YEAR_DESC -> items.sortedWith(
                compareByDescending<MediaItem> { it.year ?: 0 }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            )
            YEAR_ASC -> items.sortedWith(
                compareBy<MediaItem> { it.year ?: 9999 }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            )
            RATING_DESC -> items.sortedWith(
                compareByDescending<MediaItem> { it.rating ?: 0f }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            )
        }
    }

    fun sortFavorites(items: List<FavoriteGridItem>): List<FavoriteGridItem> {
        return when (this) {
            DEFAULT -> items
            FAVORITE_ADDED_DESC -> items.sortedWith(
                compareByDescending<FavoriteGridItem> { it.favoritedAtMs ?: 0L }
                    .thenByDescending { it.dateCreatedMs ?: 0L }
                    .thenByDescending { it.premiereDateMs ?: 0L }
                    .thenByDescending { it.year ?: 0 }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            )
            DATE_ADDED_DESC -> items.sortedWith(
                compareByDescending<FavoriteGridItem> { it.dateCreatedMs ?: 0L }
                    .thenByDescending { it.premiereDateMs ?: 0L }
                    .thenByDescending { it.year ?: 0 }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            )
            TITLE_ASC -> items.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
            TITLE_DESC -> items.sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title })
            YEAR_DESC -> items.sortedWith(
                compareByDescending<FavoriteGridItem> { it.year ?: 0 }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            )
            YEAR_ASC -> items.sortedWith(
                compareBy<FavoriteGridItem> { it.year ?: 9999 }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            )
            RATING_DESC -> items.sortedWith(
                compareByDescending<FavoriteGridItem> { it.rating ?: 0f }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            )
        }
    }

    companion object {
        val catalogOptions: List<CatalogSortOption> = listOf(
            DEFAULT,
            DATE_ADDED_DESC,
            TITLE_ASC,
            TITLE_DESC,
            YEAR_DESC,
            YEAR_ASC,
            RATING_DESC
        )

        val favoritesOptions: List<CatalogSortOption> = listOf(
            FAVORITE_ADDED_DESC,
            TITLE_ASC,
            TITLE_DESC,
            YEAR_DESC,
            YEAR_ASC,
            RATING_DESC
        )

        val favoritesPeopleOptions: List<CatalogSortOption> = listOf(
            FAVORITE_ADDED_DESC,
            TITLE_ASC,
            TITLE_DESC
        )
    }
}
