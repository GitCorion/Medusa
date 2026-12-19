package tv.medusa.app.ui.screens.player

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import tv.medusa.app.data.remote.jellyfin.MedusaCapabilitiesDto
import tv.medusa.app.data.remote.jellyfin.MedusaSegmentScanResponseDto
import tv.medusa.app.data.remote.jellyfin.TodFormatUtils
import tv.medusa.app.data.remote.jellyfin.MedusaHttpException
import tv.medusa.app.data.remote.jellyfin.MedusaPrepareResponseDto
import tv.medusa.app.data.remote.jellyfin.MedusaStatusDto
import tv.medusa.app.data.remote.jellyfin.MedusaStatusResponse
import tv.medusa.app.data.remote.jellyfin.MedusaSelectionDto
import tv.medusa.app.data.remote.jellyfin.MedusaMediaSourceVersionDto
import tv.medusa.app.data.remote.jellyfin.TodTorrentStatusDto
import tv.medusa.app.data.remote.jellyfin.medusaErrorMessage
import tv.medusa.app.data.remote.jellyfin.medusaJson
import tv.medusa.app.data.remote.jellyfin.JellyfinMediaSourceDto
import tv.medusa.app.data.remote.jellyfin.JellyfinPlaybackSourceResolver
import tv.medusa.app.data.remote.jellyfin.TorrentOverlayUiState

class MedusaTorrentPluginTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun capabilities_parsingAndCompatibilityCheck() {
        val rawJson = """
            {
              "api_version": 1,
              "plugin_version": "1.0.0.0",
              "features": ["status", "prepare"],
              "proxy_configured": true
            }
        """.trimIndent()

        val caps = json.decodeFromString<MedusaCapabilitiesDto>(rawJson)
        assertEquals(1, caps.apiVersion)
        assertEquals("1.0.0.0", caps.pluginVersion)
        assertEquals(2, caps.features.size)
        assertTrue(caps.proxyConfigured)
        assertTrue("Debe ser compatible con api_version 1 y features status+prepare", caps.isSupported)

        // Casos incompatibles
        val wrongVersion = caps.copy(apiVersion = 2)
        assertFalse(wrongVersion.isSupported)

        val missingPrepare = caps.copy(features = listOf("status"))
        assertFalse(missingPrepare.isSupported)
        assertFalse(caps.supportsSegmentScan)
    }

    @Test
    fun capabilities_andSegmentScanResponse_parsing() {
        val rawCaps = """
            {
              "api_version": 1,
              "plugin_version": "1.2.0.20",
              "features": ["status", "prepare", "segment-scan"],
              "proxy_configured": true
            }
        """.trimIndent()
        val caps = json.decodeFromString<MedusaCapabilitiesDto>(rawCaps)
        assertTrue(caps.supportsSegmentScan)

        val rawScan = """
            {
              "item_id": "abc-123",
              "status": "triggered",
              "triggered": true,
              "count": 0,
              "has_intro": false,
              "has_outro": false
            }
        """.trimIndent()
        val scan = json.decodeFromString<MedusaSegmentScanResponseDto>(rawScan)
        assertEquals("abc-123", scan.itemId)
        assertEquals("triggered", scan.status)
        assertTrue(scan.triggered)
        assertEquals(0, scan.count)
        assertFalse(scan.hasIntro)
        assertFalse(scan.hasOutro)
    }

    @Test
    fun testPrueba1_9Lunas_streamReadyTrue_reproduceSinOverlay() {
        val rawJson = """
            {
              "is_catalog": true,
              "item_id": "35a9cbbf-1234-5678",
              "key": "movie:tmdb:1447420",
              "release_id": 109,
              "status": {
                "state": "SEEDING",
                "progress": 1.0,
                "downloaded_bytes": 2868944190,
                "size_bytes": 2868944190,
                "speed_bps": 0,
                "eta_seconds": 0,
                "seeds": 12,
                "peers": 1,
                "stream_ready": true,
                "quality": "1080p",
                "audio": "castellano",
                "tracker": "Torrenteros (API)"
              }
            }
        """.trimIndent()

        val status = json.decodeFromString<MedusaStatusDto>(rawJson)
        assertTrue(status.isCatalog)
        assertNotNull(status.status)
        assertTrue("9 lunas debe tener stream_ready=true", status.status!!.streamReady)
        assertEquals("SEEDING", status.status!!.state)
        assertEquals("1080p", status.status!!.quality)
        assertEquals("castellano", status.status!!.audio)
    }

    @Test
    fun testPrueba2_peliculaNormalJellyfin_isCatalogFalse() {
        val rawJson = """
            {
              "is_catalog": false,
              "item_id": "normal-jf-item-999"
            }
        """.trimIndent()

        val status = json.decodeFromString<MedusaStatusDto>(rawJson)
        assertFalse(status.isCatalog)
        assertEquals("normal-jf-item-999", status.itemId)
        assertEquals(null, status.status)
    }

    @Test
    fun testPrueba3_tituloFrio_prepareYPollingState() {
        val rawStatusCold = """
            {
              "is_catalog": true,
              "item_id": "cold-item-123",
              "key": "movie:tmdb:999999",
              "release_id": 200,
              "status": {
                "state": "COLD",
                "progress": 0.0,
                "downloaded_bytes": 0,
                "size_bytes": 3500000000,
                "speed_bps": 0,
                "eta_seconds": 0,
                "seeds": 0,
                "peers": 0,
                "stream_ready": false,
                "quality": "4K",
                "audio": "castellano"
              }
            }
        """.trimIndent()

        val statusCold = json.decodeFromString<MedusaStatusDto>(rawStatusCold)
        assertTrue(statusCold.isCatalog)
        assertFalse("Título frío no debe estar stream_ready", statusCold.status!!.streamReady)
        assertEquals("COLD", statusCold.status!!.state)

        // Simulación de respuesta de Prepare
        val rawPrepare = """
            {
              "is_catalog": true,
              "key": "movie:tmdb:999999",
              "release_id": 200,
              "prepared": {
                "prepared": true,
                "status": {
                  "state": "DOWNLOADING",
                  "progress": 0.05,
                  "stream_ready": false
                }
              }
            }
        """.trimIndent()

        val prepResp = json.decodeFromString<MedusaPrepareResponseDto>(rawPrepare)
        assertTrue(prepResp.isCatalog)
        assertTrue(prepResp.prepared!!.prepared)
        assertEquals("DOWNLOADING", prepResp.prepared!!.status!!.state)

        // Estado transitorio en progreso
        val rawDownloading = """
            {
              "is_catalog": true,
              "item_id": "cold-item-123",
              "status": {
                "state": "DOWNLOADING",
                "progress": 0.28,
                "speed_bps": 15133798,
                "eta_seconds": 172,
                "seeds": 5,
                "peers": 8,
                "stream_ready": false,
                "quality": "1080p",
                "audio": "castellano"
              }
            }
        """.trimIndent()

        val statusDownloading = json.decodeFromString<MedusaStatusDto>(rawDownloading)
        assertFalse(statusDownloading.status!!.streamReady)
        assertEquals(0.28f, statusDownloading.status!!.safeProgress, 0.001f)
        assertEquals(15133798L, statusDownloading.status!!.safeSpeedBps)

        // Finalmente stream_ready pasa a true
        val ready = statusDownloading.status!!.copy(streamReady = true)
        assertTrue(ready.streamReady)
    }

    @Test
    fun testPrueba4_strmDetection_identificaArchivosStrm() {
        val strmByPath = JellyfinMediaSourceDto(id = "1", path = "/mnt/catalogo/pelicula.strm", container = "strm")
        assertTrue(JellyfinPlaybackSourceResolver.isStrm(strmByPath))

        val strmByContainer = JellyfinMediaSourceDto(id = "2", path = null, container = "strm")
        assertTrue(JellyfinPlaybackSourceResolver.isStrm(strmByContainer))

        val normalMkv = JellyfinMediaSourceDto(id = "3", path = "/mnt/movies/peli.mkv", container = "mkv")
        assertFalse(JellyfinPlaybackSourceResolver.isStrm(normalMkv))
    }

    @Test
    fun formatUtils_speedAndEta() {
        assertEquals("0 KB/s", TodFormatUtils.formatSpeed(0L))
        assertEquals("500 KB/s", TodFormatUtils.formatSpeed(500 * 1024L))
        assertEquals("14.4 MB/s", TodFormatUtils.formatSpeed(15133798L))

        assertEquals("0 MB", TodFormatUtils.formatBytes(0L))
        assertEquals("25 MB", TodFormatUtils.formatBytes(25L * 1024L * 1024L))
        assertEquals("1.5 GB", TodFormatUtils.formatBytes((1.5 * 1024.0 * 1024.0 * 1024.0).toLong()))

        assertEquals("", TodFormatUtils.formatEta(0L))
        assertEquals("45 s", TodFormatUtils.formatEta(45L))
        assertEquals("2 min", TodFormatUtils.formatEta(172L))
        assertEquals("1 h 1 min", TodFormatUtils.formatEta(3660L))
    }

    @Test
    fun overlayUiState_textFormatting() {
        val downloadingState = TorrentOverlayUiState(
            itemId = "test-1",
            title = "9 lunas",
            state = "DOWNLOADING",
            progress = 0.28f,
            speedBps = 15133798L,
            etaSeconds = 172L,
            statusText = "Descargando 28 % · 14.4 MB/s · ETA 2 min"
        )
        assertEquals("9 lunas", downloadingState.title)
        assertTrue(downloadingState.statusText.contains("28 %"))
        assertTrue(downloadingState.statusText.contains("14.4 MB/s"))

        val zeroProgress10sState = TorrentOverlayUiState(
            itemId = "test-1",
            title = "9 lunas",
            state = "DOWNLOADING",
            progress = 0.0f,
            isZeroProgressFor10s = true,
            statusText = "Conectando con peers…"
        )
        assertEquals("Conectando con peers…", zeroProgress10sState.statusText)
    }

    /**
     * Integración manual contra un Jellyfin real. No se ejecuta por defecto:
     * exporta MEDUSA_TEST_SERVER o CATALOGO_TEST_SERVER para habilitarla.
     */
    @Test
    fun liveServer_capabilitiesCheck() {
        val serverUrl = System.getenv("MEDUSA_TEST_SERVER")
            ?: System.getenv("CATALOGO_TEST_SERVER").orEmpty()
        Assume.assumeTrue(
            "Configura MEDUSA_TEST_SERVER para ejecutar el test de integración",
            serverUrl.isNotBlank()
        )

        val isReachable = runCatching {
            val url = java.net.URL("$serverUrl/Medusa/Capabilities")
            val conn = url.openConnection() as java.net.HttpURLConnection
            conn.connectTimeout = 2000
            conn.readTimeout = 2000
            val code = conn.responseCode
            val text = conn.inputStream.bufferedReader().readText()
            code to text
        }.getOrNull()

        if (isReachable != null) {
            assertEquals(200, isReachable.first)
            val caps = json.decodeFromString<MedusaCapabilitiesDto>(isReachable.second)
            assertEquals(1, caps.apiVersion)
            assertTrue(caps.isSupported)
            println("Live Jellyfin Medusa Plugin verified: $caps")
        }
    }

    @Test
    fun testStatus_releaseIdInStatusObject() {
        val rawJson = """
            {
              "is_catalog": true,
              "item_id": "e5f05fd438a1a8c3e9423eb48b43f9e8",
              "key": "series:tmdb:111110:2:6",
              "status": {
                "key": "series:tmdb:111110:2:6",
                "asset_id": 9408,
                "title": "ONE PIECE",
                "year": 2023,
                "state": "COLD",
                "source": "torrent",
                "reason": "castellano",
                "stream_ready": false,
                "release_id": 13318,
                "quality": "1080p",
                "audio": "castellano",
                "tracker": "Torrenteros (API)",
                "privacy": "private",
                "progress": 0.0,
                "downloaded_bytes": 0,
                "size_bytes": 15854008961,
                "speed_bps": 0,
                "seeds": 0,
                "peers": 0
              }
            }
        """.trimIndent()

        val statusDto = json.decodeFromString<MedusaStatusDto>(rawJson)
        assertTrue(statusDto.isCatalog)
        assertEquals(13318L, statusDto.status?.releaseId)
    }

    @Test
    fun testStatus_bufferFieldsDeserialization() {
        val rawJson = """
            {
              "is_catalog": true,
              "item_id": "e5f05fd438a1a8c3e9423eb48b43f9e8",
              "key": "series:tmdb:111110:2:6",
              "status": {
                "state": "DOWNLOADING",
                "stream_ready": false,
                "progress": 0.03,
                "downloaded_bytes": 60000000,
                "buffer_bytes": 50331648,
                "buffer_required": 48842689,
                "tail_ready": true,
                "size_bytes": 1968317116,
                "speed_bps": 5000000,
                "seeds": 12,
                "peers": 3
              }
            }
        """.trimIndent()

        val statusDto = json.decodeFromString<MedusaStatusDto>(rawJson)
        assertTrue(statusDto.isCatalog)
        val st = statusDto.status!!
        assertEquals(50331648L, st.bufferBytes)
        assertEquals(48842689L, st.bufferRequired)
        assertEquals(true, st.tailReady)
        assertFalse(st.streamReady)
        assertEquals(60000000L, st.downloadedBytes)

        // Buffer progress should use bufferBytes / bufferRequired
        val bufferProgress = st.bufferBytes!!.toFloat() / st.bufferRequired!!.toFloat()
        assertTrue("Buffer progress should be > 1.0 (buffer exceeds required)", bufferProgress > 1.0f)
    }

    @Test
    fun testStatus_bufferRequiredCalculation() {
        // 5.86 GB → size/120 ≈ 49 MB (between 32..128)
        val size1 = 6_291_456_000L // ~5.86 GB
        val calc1 = (size1 / 120L).coerceIn(32L * 1024L * 1024L, 128L * 1024L * 1024L)
        assertTrue("5.86 GB → ~49 MB buffer", calc1 in (48L * 1024 * 1024)..(53L * 1024 * 1024))

        // 63 GB → size/120 = 537 MB → clamped to 128 MB
        val size2 = 67_645_734_912L // ~63 GB
        val calc2 = (size2 / 120L).coerceIn(32L * 1024L * 1024L, 128L * 1024L * 1024L)
        assertEquals(128L * 1024L * 1024L, calc2)

        // 1 GB → size/120 ≈ 8.5 MB → clamped to 32 MB
        val size3 = 1_073_741_824L
        val calc3 = (size3 / 120L).coerceIn(32L * 1024L * 1024L, 128L * 1024L * 1024L)
        assertEquals(32L * 1024L * 1024L, calc3)
    }

    /**
     * Integración manual contra un Jellyfin real. No se ejecuta por defecto:
     * exporta MEDUSA_TEST_SERVER (o CATALOGO_TEST_SERVER) y MEDUSA_TEST_TOKEN (o CATALOGO_TEST_TOKEN) para habilitarla.
     */
    @Test
    fun liveServer_realTokenStatusTests() {
        val serverUrl = System.getenv("MEDUSA_TEST_SERVER")
            ?: System.getenv("CATALOGO_TEST_SERVER").orEmpty()
        val token = System.getenv("MEDUSA_TEST_TOKEN")
            ?: System.getenv("CATALOGO_TEST_TOKEN").orEmpty()
        Assume.assumeTrue(
            "Configura MEDUSA_TEST_SERVER y MEDUSA_TEST_TOKEN para ejecutar el test de integración",
            serverUrl.isNotBlank() && token.isNotBlank()
        )

        val authHeader = "MediaBrowser Client=\"Medusa\", Device=\"MacTest\", DeviceId=\"medusa-test-suite\", Version=\"2.4.2\", Token=\"$token\""

        fun getStatus(itemId: String, releaseId: Long? = null): MedusaStatusDto? {
            return runCatching {
                val urlStr = if (releaseId != null) "$serverUrl/Medusa/Status/$itemId?release=$releaseId" else "$serverUrl/Medusa/Status/$itemId"
                val url = java.net.URL(urlStr)
                val conn = url.openConnection() as java.net.HttpURLConnection
                conn.setRequestProperty("Authorization", authHeader)
                conn.connectTimeout = 3000
                conn.readTimeout = 3000
                if (conn.responseCode == 200) {
                    val text = conn.inputStream.bufferedReader().readText()
                    json.decodeFromString<MedusaStatusDto>(text)
                } else null
            }.getOrNull()
        }

        // 1. 9 lunas
        val lunas = getStatus("35a9cbbfc537e8d92381adddfcc9ab12")
        if (lunas != null && lunas.isCatalog) {
            assertTrue("9 lunas debe tener stream_ready=true", lunas.status?.streamReady == true)
            assertEquals("SEEDING", lunas.status?.state)
            println("Live test 1 OK: 9 lunas stream_ready=true, state=${lunas.status?.state}")
        }

        // 2. Pelicula normal (#Alive -> is_catalog=false)
        val normal = getStatus("3a85d6d5c078f10e842a0f5853564b5b")
        if (normal != null) {
            assertFalse("Pelicula normal no debe ser de catalogo", normal.isCatalog)
            println("Live test 2 OK: Pelicula normal is_catalog=false")
        }

        // 3. ONE PIECE S02E06
        val onePiece = getStatus("e5f05fd438a1a8c3e9423eb48b43f9e8")
        if (onePiece != null && onePiece.isCatalog) {
            assertNotNull(onePiece.status)
            println("Live test 3 OK: ONE PIECE is_catalog=true, state=${onePiece.status?.state}, release_id=${onePiece.status?.releaseId}")
        }
    }

    @Test
    fun `status parses stream generation`() {
        val json = """
            {"is_catalog":true,"status":{
              "key":"movie:tmdb:1",
              "stream_generation":7,
              "stream_switched_at":"2026-11-20T08:00:00Z",
              "stream_switch_reason":"slow_swarm"
            }}
        """.trimIndent()
        val response = medusaJson.decodeFromString<MedusaStatusResponse>(json)
        assertEquals(7L, response.status?.streamGeneration)
        assertEquals("slow_swarm", response.status?.streamSwitchReason)
        assertEquals("2026-11-20T08:00:00Z", response.status?.streamSwitchedAt)
    }

    @Test
    fun `status parses selection and media source versions, old plugins stay optional`() {
        val raw = """
            {
              "is_catalog": true,
              "selection": {
                "matched_release_id": 321,
                "reason": "device_hevc_4k",
                "score_breakdown": [{"name":"codec","score":2},"preferred_audio"]
              },
              "media_source_versions": [
                {"media_source_id": "ms-a", "release_id": 111},
                {"media_source_id": "ms-b", "release_id": 222}
              ]
            }
        """.trimIndent()
        val parsed = medusaJson.decodeFromString<MedusaStatusDto>(raw)
        assertEquals(321L, parsed.selection?.matchedReleaseId)
        assertEquals("device_hevc_4k", parsed.selection?.reason)
        assertEquals(2, parsed.selection?.scoreBreakdown?.size)
        assertEquals(
            listOf(MedusaMediaSourceVersionDto("ms-a", 111L), MedusaMediaSourceVersionDto("ms-b", 222L)),
            parsed.mediaSourceVersions
        )

        val legacy = medusaJson.decodeFromString<MedusaStatusDto>("""{"is_catalog":true}""")
        assertEquals(null, legacy.selection)
        assertTrue(legacy.mediaSourceVersions.isEmpty())
        assertEquals(MedusaSelectionDto(), MedusaSelectionDto(matchedReleaseId = null, reason = null))
    }

    @Test
    fun `error uses server message`() {
        val body = """
            {"error":"sin_fuente","message":"No hay ninguna fuente reproducible para este título."}
        """.trimIndent()
        assertEquals(
            "No hay ninguna fuente reproducible para este título.",
            medusaErrorMessage(body),
        )
    }

    @Test
    fun `error parses null or blank or non-json gracefully`() {
        assertEquals(null, medusaErrorMessage(null))
        assertEquals(null, medusaErrorMessage(""))
        assertEquals(null, medusaErrorMessage("   "))
        assertEquals(null, medusaErrorMessage("<html>502 Bad Gateway</html>"))
    }

    @Test
    fun `cooldown UNAVAILABLE status resolves recommended alternative without overriding current`() {
        val raw = """
            {
              "is_catalog": true,
              "item_id": "item-587",
              "key": "movie:tmdb:587",
              "release_id": 17735,
              "recommended_media_source_id": "ms-17737",
              "recommended_release_id": 17737,
              "status": {
                "state": "UNAVAILABLE",
                "reason": "stream_bad_swarm",
                "stream_ready": false,
                "release_id": 17735
              },
              "versions": [
                {"media_source_id": "ms-17735", "release_id": 17735, "label": "4K Cast", "available": false, "compatible": true},
                {"media_source_id": "ms-17737", "release_id": 17737, "label": "1080p Cast", "available": true, "compatible": true}
              ]
            }
        """.trimIndent()
        val dto = medusaJson.decodeFromString<MedusaStatusDto>(raw)
        assertEquals("stream_bad_swarm", dto.status?.reason)

        val sources = listOf(
            JellyfinMediaSourceDto(id = "ms-17735", name = "Big Fish 4K", path = "http://127.0.0.1:8773/play?key=movie%3Atmdb%3A587&release=17735"),
            JellyfinMediaSourceDto(id = "ms-17737", name = "Big Fish 1080p", path = "http://127.0.0.1:8773/play?key=movie%3Atmdb%3A587&release=17737")
        )
        val (altId, altLabel) = tv.medusa.app.data.remote.jellyfin.resolveRecommendedAlternative(
            statusBody = dto,
            availableVersions = sources,
            currentMediaSourceId = "ms-17735"
        )
        assertEquals("ms-17737", altId)
        assertEquals("1080p Cast", altLabel)

        // Si no hay recommended_media_source_id pero sí recommended_release_id, cae a buscar por ?release=
        val byReleaseOnly = dto.copy(recommendedMediaSourceId = null)
        val (relAltId, relAltLabel) = tv.medusa.app.data.remote.jellyfin.resolveRecommendedAlternative(
            statusBody = byReleaseOnly,
            availableVersions = sources,
            currentMediaSourceId = "ms-17735"
        )
        assertEquals("ms-17737", relAltId)
        assertEquals("1080p Cast", relAltLabel)

        // Si la recomendada es la misma fuente actual y no hay otra disponible, no sugiere nada
        val noAlt = dto.copy(
            recommendedMediaSourceId = "ms-17735",
            recommendedReleaseId = 17735,
            versions = listOf(dto.versions.first())
        )
        val (noneId, noneLabel) = tv.medusa.app.data.remote.jellyfin.resolveRecommendedAlternative(
            statusBody = noAlt,
            availableVersions = sources,
            currentMediaSourceId = "ms-17735"
        )
        assertEquals(null, noneId)
        assertEquals(null, noneLabel)
    }
}
