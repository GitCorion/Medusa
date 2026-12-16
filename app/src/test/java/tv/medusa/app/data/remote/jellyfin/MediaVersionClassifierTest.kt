package tv.medusa.app.data.remote.jellyfin

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaVersionClassifierTest {

    @Test
    fun `strm sin release se clasifica como AUTO en serie y pelicula`() {
        val autoSource = JellyfinMediaSourceDto(
            id = "ms-auto",
            name = "Serie T1:E1",
            path = "http://127.0.0.1:8096/Medusa/play?itemId=1"
        )

        assertEquals(VersionScope.AUTO, MediaVersionClassifier.classifyScope(autoSource, isSeriesContext = true))
        assertEquals(VersionScope.AUTO, MediaVersionClassifier.classifyScope(autoSource, isSeriesContext = false))
    }

    @Test
    fun `distingue packs de temporada de capitulos individuales`() {
        val seasonPackByS01 = JellyfinMediaSourceDto(
            id = "ms-pack-1",
            name = "Breaking Bad S01 [1080p]",
            path = "http://127.0.0.1:8096/Medusa/play?release=10"
        )
        val seasonPackByKeyword = JellyfinMediaSourceDto(
            id = "ms-pack-2",
            name = "Pack Temporada Completa 4K",
            path = "http://127.0.0.1:8096/Medusa/play?release=11"
        )
        val seasonPackByRange = JellyfinMediaSourceDto(
            id = "ms-pack-3",
            name = "Serie S01E01-E08 HEVC",
            path = "http://127.0.0.1:8096/Medusa/play?release=12"
        )
        val singleEpisode = JellyfinMediaSourceDto(
            id = "ms-ep-1",
            name = "Breaking Bad S01E03 1080p",
            path = "http://127.0.0.1:8096/Medusa/play?release=13"
        )
        val singleEpisodeWithPackWordInTitle = JellyfinMediaSourceDto(
            id = "ms-ep-2",
            name = "Serie S01E02 The Wolf Pack",
            path = "http://127.0.0.1:8096/Medusa/play?release=14"
        )

        assertEquals(VersionScope.PACK, MediaVersionClassifier.classifyScope(seasonPackByS01, isSeriesContext = true))
        assertEquals(VersionScope.PACK, MediaVersionClassifier.classifyScope(seasonPackByKeyword, isSeriesContext = true))
        assertEquals(VersionScope.PACK, MediaVersionClassifier.classifyScope(seasonPackByRange, isSeriesContext = true))
        assertEquals(VersionScope.EPISODE, MediaVersionClassifier.classifyScope(singleEpisode, isSeriesContext = true))
        assertEquals(VersionScope.EPISODE, MediaVersionClassifier.classifyScope(singleEpisodeWithPackWordInTitle, isSeriesContext = true))
    }

    @Test
    fun `en peliculas no se etiquetan fuentes como pack ni capitulo`() {
        val movieSource = JellyfinMediaSourceDto(
            id = "ms-movie",
            name = "Pack S01 Pelicula 2160p",
            path = "http://127.0.0.1:8096/Medusa/play?release=20"
        )

        assertEquals(VersionScope.OTHER, MediaVersionClassifier.classifyScope(movieSource, isSeriesContext = false))
    }

    @Test
    fun `metadatos explicitos del addon prevalecen sobre la heuristica`() {
        val source = JellyfinMediaSourceDto(
            id = "ms-explicit",
            name = "Fuente generica",
            path = "http://127.0.0.1:8096/Medusa/play?release=30"
        )
        val packMeta = MedusaVersionDto(mediaSourceId = "ms-explicit", isPack = true)
        val episodeMeta = MedusaVersionDto(mediaSourceId = "ms-explicit", scope = "episode")

        assertEquals(
            VersionScope.PACK,
            MediaVersionClassifier.classifyScope(source, medusaVersion = packMeta, isSeriesContext = true)
        )
        assertEquals(
            VersionScope.EPISODE,
            MediaVersionClassifier.classifyScope(source, medusaVersion = episodeMeta, isSeriesContext = true)
        )
    }

    @Test
    fun `ordena AUTO primero luego PACK luego EPISODE manteniendo compatibles delante`() {
        val ep = JellyfinMediaSourceDto(id = "ep", name = "Show S01E01 1080p", path = "/Medusa/play?release=1")
        val pack = JellyfinMediaSourceDto(id = "pack", name = "Show Temporada 1 Pack 1080p", path = "/Medusa/play?release=2")
        val auto = JellyfinMediaSourceDto(id = "auto", name = "Automática", path = "/Medusa/play?itemId=1")
        val pack4k = JellyfinMediaSourceDto(id = "pack4k", name = "Show Temporada 1 Pack 4K", path = "/Medusa/play?release=3")

        val ordered = MediaVersionClassifier.classifyAndOrderVersions(
            sources = listOf(ep, pack4k, pack, auto),
            supports4K = false,
            supportsDolbyVision = false,
            isSeriesContext = true
        )

        assertEquals(listOf("auto", "pack", "pack4k", "ep"), ordered.map { it.mediaSource.id })
        assertEquals(listOf(VersionScope.AUTO, VersionScope.PACK, VersionScope.PACK, VersionScope.EPISODE), ordered.map { it.scope })
    }

    @Test
    fun `distingue versiones listas en servidor de torrents bajo demanda y prioriza las listas`() {
        val auto = JellyfinMediaSourceDto(id = "ms-auto", name = "Dune", path = "/Medusa/play?itemId=1")
        val onDemand = JellyfinMediaSourceDto(id = "ms-cold", name = "1080p Cast", path = "/Medusa/play?release=10")
        val ready = JellyfinMediaSourceDto(id = "ms-ready", name = "1080p VO", path = "/Medusa/play?release=11")
        val transcodeCold = JellyfinMediaSourceDto(id = "ms-4k", name = "4K DV", path = "/Medusa/play?release=12")
        val noMeta = JellyfinMediaSourceDto(id = "ms-local", name = "Directo MKV", path = "/media/dune.mkv")

        val meta = listOf(
            MedusaVersionDto(mediaSourceId = "ms-cold", releaseId = 10, available = false, compatible = true),
            MedusaVersionDto(mediaSourceId = "ms-ready", releaseId = 11, available = true, compatible = true),
            MedusaVersionDto(mediaSourceId = "ms-4k", releaseId = 12, available = false, compatible = false)
        )

        val ordered = MediaVersionClassifier.classifyAndOrderVersions(
            sources = listOf(transcodeCold, onDemand, noMeta, ready, auto),
            medusaVersions = meta,
            isSeriesContext = false
        )

        assertEquals(
            listOf("ms-auto", "ms-ready", "ms-local", "ms-cold", "ms-4k"),
            ordered.map { it.mediaSource.id }
        )
        assertEquals(
            listOf(
                VersionAvailability.UNKNOWN,
                VersionAvailability.READY_LOCAL,
                VersionAvailability.UNKNOWN,
                VersionAvailability.ON_DEMAND,
                VersionAvailability.ON_DEMAND
            ),
            ordered.map { it.availability }
        )
    }
}
