package tv.medusa.app.ui.screens.player

import androidx.compose.runtime.Immutable
import tv.medusa.app.data.remote.jellyfin.JellyfinChapterDto

@Immutable
data class PlayerChapter(
    val index: Int,
    val name: String,
    val startMs: Long,
    val endMs: Long?,
    val thumbnailUrl: String? = null
)

object PlayerChapters {

    fun fromJellyfin(
        chapters: List<JellyfinChapterDto>?,
        durationMs: Long,
        baseUrl: String,
        itemId: String,
        token: String
    ): List<PlayerChapter> {
        if (chapters.isNullOrEmpty()) return emptyList()

        val sorted = chapters
            .mapIndexedNotNull { originalIdx, dto ->
                val startMs = (dto.startPositionTicks / 10_000L).coerceAtLeast(0L)
                Triple(originalIdx, startMs, dto)
            }
            .sortedBy { it.second }
            .distinctBy { it.second }

        if (sorted.isEmpty()) return emptyList()

        val cleanBase = baseUrl.trimEnd('/')
        return sorted.mapIndexed { idx, (originalIdx, startMs, dto) ->
            val nextStart = sorted.getOrNull(idx + 1)?.second
            val endMs = nextStart ?: durationMs.takeIf { it > startMs }
            val tag = dto.imageTag?.takeIf { it.isNotBlank() }
            val thumbUrl = if (tag != null && cleanBase.isNotBlank() && itemId.isNotBlank()) {
                val params = buildList {
                    add("tag=$tag")
                    add("maxWidth=320")
                    add("quality=80")
                    if (token.isNotBlank()) add("api_key=$token")
                }.joinToString("&")
                "$cleanBase/Items/$itemId/Images/Chapter/$originalIdx?$params"
            } else {
                null
            }
            PlayerChapter(
                index = idx,
                name = dto.name?.trim().orEmpty(),
                startMs = startMs,
                endMs = endMs,
                thumbnailUrl = thumbUrl
            )
        }
    }

    fun currentChapter(chapters: List<PlayerChapter>, positionMs: Long): PlayerChapter? {
        if (chapters.isEmpty()) return null
        val safePos = positionMs.coerceAtLeast(0L)
        return chapters.lastOrNull { safePos >= it.startMs } ?: chapters.firstOrNull()
    }

    fun progressInChapter(chapter: PlayerChapter, positionMs: Long): Float {
        val endMs = chapter.endMs ?: return 0f
        val span = (endMs - chapter.startMs).coerceAtLeast(1L)
        return ((positionMs - chapter.startMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    }
}
