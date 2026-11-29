package tv.medusa.app.data.remote.jellyfin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.medusa.app.data.local.AUDIO_PASSTHROUGH_AUTO
import tv.medusa.app.data.local.AUDIO_PASSTHROUGH_OFF

class MedusaVersionNegotiationTest {

    private val capabilitiesProfile = JellyfinDeviceProfile(
        maxStreamingBitrate = 120_000_000L,
        directPlayProfiles = listOf(
            JellyfinDirectPlayProfile(
                type = "Video",
                videoCodec = "h264,hevc",
                audioCodec = "aac,ac3"
            )
        ),
        codecProfiles = listOf(
            JellyfinCodecProfile(
                type = "Video",
                codec = "h264",
                conditions = listOf(JellyfinProfileCondition(property = "Width", value = "1920"))
            ),
            JellyfinCodecProfile(
                type = "Video",
                codec = "hevc",
                conditions = listOf(JellyfinProfileCondition(property = "Width", value = "1920"))
            ),
            JellyfinCodecProfile(type = "VideoAudio", codec = "aac,ac3")
        )
    )

    @Test
    fun deviceCapabilities_queryJson_matchesContractShape() {
        val capabilities = JellyfinDeviceProfileBuilder.buildDeviceCapabilitiesFromProfile(
            profile = capabilitiesProfile,
            audioPassthroughMode = AUDIO_PASSTHROUGH_OFF,
            preferredAudio = listOf("castellano"),
            supports4K = false,
            supportsDv = false
        )

        assertEquals(
            """
            {"max_width":1920,"video_codecs":["h264","hevc"],"supports_4k":false,"supports_dv":false,"supports_hdr10":false,"audio_codecs":["aac","ac3"],"audio_passthrough":"off","preferred_audio":["castellano"],"max_bitrate_bps":120000000}
            """.trimIndent(),
            capabilities.toQueryJson()
        )
    }

    @Test
    fun deviceCapabilities_derivesWidthCodecsAndPassthroughFromProfile() {
        val capabilities = JellyfinDeviceProfileBuilder.buildDeviceCapabilitiesFromProfile(
            profile = capabilitiesProfile.copy(
                directPlayProfiles = listOf(
                    JellyfinDirectPlayProfile(
                        type = "Video",
                        videoCodec = "h264,hevc,vp9,av1",
                        audioCodec = "aac,ac3,eac3,dts"
                    )
                ),
                codecProfiles = capabilitiesProfile.codecProfiles.map { codec ->
                    if (codec.codec == "hevc") {
                        codec.copy(conditions = listOf(JellyfinProfileCondition(property = "Width", value = "3840")))
                    } else codec
                }
            ),
            audioPassthroughMode = AUDIO_PASSTHROUGH_AUTO,
            preferredAudio = emptyList(),
            supports4K = true,
            supportsDv = true
        )

        assertEquals(3840, capabilities.maxWidth)
        assertEquals(listOf("h264", "hevc", "vp9", "av1"), capabilities.videoCodecs)
        assertEquals(listOf("aac", "ac3", "eac3", "dts"), capabilities.audioCodecs)
        assertEquals("auto", capabilities.audioPassthrough)
        assertTrue(capabilities.supports4k)
        assertTrue(capabilities.supportsDv)
        assertFalse("HDR10 no se puede derivar: nunca se inventa", capabilities.supportsHdr10)
        assertTrue("Preferencia desconocida -> lista vacía", capabilities.preferredAudio.isEmpty())
    }

    @Test
    fun manualSelection_mappingWinsOverPathAndStatusAndRecommendation() {
        val status = negotiationStatus()
        val resolution = MedusaVersionNegotiation.resolveForManualSelection(
            status = status,
            mediaSourceId = "manual-ms",
            // El plugin reescribió el Path a un fichero local: no hay ?release=.
            mediaSourcePath = "/mnt/local/file.mkv"
        )

        assertEquals(111L, resolution.releaseId)
        assertEquals("manual-ms", resolution.mediaSourceId)
        assertEquals(MedusaVersionNegotiation.SOURCE_MAPPING, resolution.source)
        assertNotEquals(status.selection!!.matchedReleaseId, resolution.releaseId)
        assertNotEquals(status.recommendedReleaseId, resolution.releaseId)
    }

    @Test
    fun manualSelection_fallsBackToPathThenStatus() {
        val status = negotiationStatus().copy(mediaSourceVersions = emptyList())

        val fromPath = MedusaVersionNegotiation.resolveForManualSelection(
            status = status,
            mediaSourceId = "manual-ms",
            mediaSourcePath = "/catalogo/pelicula.strm?key=abc&release=444"
        )
        assertEquals(444L, fromPath.releaseId)
        assertEquals(MedusaVersionNegotiation.SOURCE_PATH, fromPath.source)

        val fromStatus = MedusaVersionNegotiation.resolveForManualSelection(
            status = status,
            mediaSourceId = "manual-ms",
            mediaSourcePath = "/mnt/local/file.mkv"
        )
        assertEquals(999L, fromStatus.releaseId)
        assertEquals(MedusaVersionNegotiation.SOURCE_STATUS, fromStatus.source)
    }

    @Test
    fun noManualChoice_selectionWinsThenRecommendedMediaSourceThenRelease() {
        val status = negotiationStatus()
        val versions = listOf(
            JellyfinMediaSourceDto(id = "rec-ms", path = "/catalogo/pelicula.strm?release=222"),
            JellyfinMediaSourceDto(id = "other-ms", path = "/catalogo/pelicula.strm?release=444")
        )

        val fromSelection = MedusaVersionNegotiation.resolveRecommendation(status, versions)
        assertEquals(333L, fromSelection.releaseId)
        assertEquals(MedusaVersionNegotiation.SOURCE_SELECTION, fromSelection.source)

        val fromRecommendedMs = MedusaVersionNegotiation.resolveRecommendation(
            status.copy(selection = null, recommendedReleaseId = null),
            versions
        )
        assertEquals(222L, fromRecommendedMs.releaseId)
        assertEquals("rec-ms", fromRecommendedMs.mediaSourceId)

        val fromRecommendedRelease = MedusaVersionNegotiation.resolveRecommendation(
            status.copy(selection = null, recommendedMediaSourceId = null, mediaSourceVersions = emptyList()),
            versions
        )
        assertEquals(222L, fromRecommendedRelease.releaseId)
        assertEquals(MedusaVersionNegotiation.SOURCE_RECOMMENDED_RELEASE, fromRecommendedRelease.source)
    }

    @Test
    fun statusMatchesManualSelection_detectsStaleReadyFromAnotherVersion() {
        val status = negotiationStatus()
        assertTrue(
            MedusaVersionNegotiation.statusMatchesManualSelection(
                status = status,
                mediaSourceId = "manual-ms",
                releaseId = 111L
            )
        )
        assertFalse(
            "El stream_ready del release 999 no sirve para la versión 111 elegida",
            MedusaVersionNegotiation.statusMatchesManualSelection(
                status = status,
                mediaSourceId = "manual-ms",
                releaseId = 444L
            )
        )
    }

    @Test
    fun releaseFromPath_handlesLocalRewrittenPaths() {
        assertEquals(444L, MedusaVersionNegotiation.releaseFromPath("/x/strm?key=a&release=444"))
        assertEquals(null, MedusaVersionNegotiation.releaseFromPath("/mnt/local/file.mkv"))
        assertEquals(null, MedusaVersionNegotiation.releaseFromPath(null))
    }

    private fun negotiationStatus() = MedusaStatusDto(
        isCatalog = true,
        releaseId = 999L,
        status = TodTorrentStatusDto(releaseId = 999L, streamReady = true),
        recommendedMediaSourceId = "rec-ms",
        recommendedReleaseId = 222L,
        selection = MedusaSelectionDto(matchedReleaseId = 333L, reason = "manual"),
        mediaSourceVersions = listOf(
            MedusaMediaSourceVersionDto(mediaSourceId = "manual-ms", releaseId = 111L),
            MedusaMediaSourceVersionDto(mediaSourceId = "rec-ms", releaseId = 222L)
        )
    )
}
