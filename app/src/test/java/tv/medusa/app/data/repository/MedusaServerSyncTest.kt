package tv.medusa.app.data.repository

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import tv.medusa.app.data.local.ServerSyncPreferencesStore
import tv.medusa.app.data.local.UserPreferences
import tv.medusa.app.data.local.db.JellyfinMediaEntity
import tv.medusa.app.data.local.db.preserveKnownLastPlayedDates
import tv.medusa.app.data.remote.NetworkClientFactory
import tv.medusa.app.data.remote.jellyfin.JellyfinItemDto
import tv.medusa.app.data.remote.tmdb.TmdbApiService
import tv.medusa.app.domain.usecase.FakeJellyfinDao

class MedusaServerSyncTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun apply_syncsTmdbProxyAndTraktCredentials_includingLegacyPayloadWithoutConfiguredFlag() = runBlocking {
        val baseUrl = server.url("/").toString().trimEnd('/')
        val store = FakeSyncStore(
            UserPreferences(
                jellyfinServerUrl = baseUrl,
                jellyfinAccessToken = "jf-token",
                tmdbApiKey = "",
                tmdbUseServer = true,
                traktUseServer = true
            )
        )
        server.enqueue(
            MockResponse().setBody(
                """{"tmdb_configured":true,"trakt_synced":true,"trakt_username":"alice","trakt_revision":3}"""
            )
        )
        // Simula respuesta sin `configured` explícito para comprobar compatibilidad retroactiva.
        server.enqueue(
            MockResponse().setBody(
                """{"access_token":"trakt-tok","client_id":"cid-1","client_secret":"sec-1","username":"alice","revision":3}"""
            )
        )

        val result = MedusaServerSync.apply(store)

        assertTrue(result.isSuccess)
        assertTrue(store.prefs.tmdbServerConfigured)
        assertTrue(store.prefs.tmdbUseServer)
        assertTrue(store.prefs.hasServerTmdbProxy)
        assertTrue(store.prefs.hasTmdbAccess)
        assertEquals("trakt-tok", store.prefs.traktAccessToken)
        assertEquals("cid-1", store.prefs.traktClientId)
        assertEquals("sec-1", store.prefs.traktClientSecret)
        assertEquals(3, store.prefs.traktServerRevision)

        val configReq = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("/Medusa/Config", configReq.path)
        assertTrue(configReq.getHeader("Authorization")?.contains("jf-token") == true)
        val traktReq = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("/Medusa/Trakt/Credentials", traktReq.path)
    }

    @Test
    fun apply_preservesTmdbUseServerOnTransientError_andDisablesServerFlagOn404() = runBlocking {
        val baseUrl = server.url("/").toString().trimEnd('/')
        val store = FakeSyncStore(
            UserPreferences(
                jellyfinServerUrl = baseUrl,
                jellyfinAccessToken = "jf-token",
                tmdbApiKey = "",
                tmdbUseServer = true,
                tmdbServerConfigured = true
            )
        )
        server.enqueue(MockResponse().setResponseCode(503))

        val transientResult = MedusaServerSync.apply(store)
        assertTrue(transientResult.isFailure)
        assertTrue(store.prefs.tmdbUseServer)
        assertTrue(store.prefs.tmdbServerConfigured)

        server.enqueue(MockResponse().setResponseCode(404))
        val notFoundResult = MedusaServerSync.apply(store)
        assertTrue(notFoundResult.isFailure)
        assertTrue(store.prefs.tmdbUseServer)
        assertFalse(store.prefs.tmdbServerConfigured)
        assertFalse(store.prefs.hasTmdbAccess)
    }

    @Test
    fun apply_clearsSyncedTraktWhenRemoteUnlinked_butRespectsLocalOverride() = runBlocking {
        val baseUrl = server.url("/").toString().trimEnd('/')
        val syncedStore = FakeSyncStore(
            UserPreferences(
                jellyfinServerUrl = baseUrl,
                jellyfinAccessToken = "jf-token",
                traktAccessToken = "old-server-tok",
                traktUseServer = true,
                traktServerRevision = 2
            )
        )
        server.enqueue(MockResponse().setBody("""{"tmdb_configured":false,"trakt_synced":false}"""))

        MedusaServerSync.apply(syncedStore)
        assertEquals("", syncedStore.prefs.traktAccessToken)
        assertEquals(0, syncedStore.prefs.traktServerRevision)
        assertTrue(syncedStore.prefs.traktUseServer)

        val localOverrideStore = FakeSyncStore(
            UserPreferences(
                jellyfinServerUrl = baseUrl,
                jellyfinAccessToken = "jf-token",
                traktAccessToken = "my-local-tok",
                traktUseServer = false
            )
        )
        server.enqueue(
            MockResponse().setBody("""{"tmdb_configured":true,"trakt_synced":true,"trakt_revision":4}""")
        )

        MedusaServerSync.apply(localOverrideStore)
        assertEquals("my-local-tok", localOverrideStore.prefs.traktAccessToken)
        assertFalse(localOverrideStore.prefs.traktUseServer)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun createAuthenticatedService_sendsAuthOnlyToMatchingServerPrefix() = runBlocking {
        val external = MockWebServer()
        external.start()
        try {
            server.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .addHeader("Location", external.url("/trending/all/week").toString())
            )
            external.enqueue(MockResponse().setBody("""{"page":1,"results":[]}"""))

            val api = NetworkClientFactory.createAuthenticatedService(
                baseUrl = server.url("/Medusa/Tmdb/").toString(),
                serviceClass = TmdbApiService::class.java,
                authHeader = "MediaBrowser Token=\"secret-jf\""
            )
            api.getTrending(apiKey = "")

            val firstReq = server.takeRequest(5, TimeUnit.SECONDS)!!
            assertEquals("MediaBrowser Token=\"secret-jf\"", firstReq.getHeader("Authorization"))
            val redirectedReq = external.takeRequest(5, TimeUnit.SECONDS)!!
            assertNull(redirectedReq.getHeader("Authorization"))
            assertNull(redirectedReq.getHeader("X-Emby-Authorization"))
        } finally {
            external.shutdown()
        }
    }

    @Test
    fun userPreferences_hasTmdbAccessReflectsLocalKeyOrConfiguredProxy() {
        val neither = UserPreferences(tmdbApiKey = "", tmdbUseServer = true, tmdbServerConfigured = false)
        assertFalse(neither.hasTmdbAccess)

        val proxyOnly = UserPreferences(
            jellyfinServerUrl = "https://jf.local",
            jellyfinAccessToken = "tok",
            tmdbApiKey = "",
            tmdbUseServer = true,
            tmdbServerConfigured = true
        )
        assertTrue(proxyOnly.hasServerTmdbProxy)
        assertTrue(proxyOnly.hasTmdbAccess)

        val localOverride = proxyOnly.copy(tmdbApiKey = "my-key", tmdbUseServer = false)
        assertFalse(localOverride.hasServerTmdbProxy)
        assertTrue(localOverride.hasTmdbAccess)
    }


    @Test
    fun getLibraryChanges_parsesIncrementalIdsAndQueryParams() = runBlocking {
        val baseUrl = server.url("/").toString().trimEnd('/')
        server.enqueue(
            MockResponse().setBody(
                """{"revision":12,"instance_id":"srv-1","reset":false,"truncated":false,"upserted_ids":["item1"],"removed_ids":["item2"]}"""
            )
        )

        val res = MedusaSyncRepository.getLibraryChanges(
            serverUrl = baseUrl,
            token = "jf-token",
            since = 5L,
            instanceId = "srv-1"
        )

        assertTrue(res.isSuccess)
        val dto = res.getOrThrow()
        assertEquals(12L, dto.revision)
        assertEquals("srv-1", dto.instanceId)
        assertFalse(dto.reset)
        assertEquals(listOf("item1"), dto.upsertedIds)
        assertEquals(listOf("item2"), dto.removedIds)

        val req = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("/Medusa/Library/Changes?since=5&instance_id=srv-1", req.path)
        assertTrue(req.getHeader("Authorization")?.contains("jf-token") == true)
    }

    @Test
    fun getLatest_prefersDateCreatedDescendingAndIncludesMoviesNotInLatestEndpoint() = runBlocking {
        val baseUrl = server.url("/").toString().trimEnd('/')
        MediaCaches.invalidateServerCaches()
        val paths = CopyOnWriteArrayList<String>()
        server.dispatcher = latestDispatcher(
            onRequest = { paths.add(it) },
            moviesSeriesBody = """{"Items":[{"Id":"new-movie","Name":"Maléfica","Type":"Movie","ProductionYear":2014,"DateCreated":"2026-12-05T15:40:59Z"}],"TotalRecordCount":1}""",
            latestBody = """[{"Id":"old-series","Name":"Rapa","Type":"Series","ProductionYear":2022,"DateCreated":"2026-11-24T04:17:05Z"}]"""
        )

        val dao = FakeJellyfinDao()
        val policy = MediaAccessPolicy(null, null)
        val local = LocalMediaRepository(dao, policy)
        val remote = JellyfinMediaRemoteRepository(dao, policy, local, null)

        val result = remote.getLatest(baseUrl, "user-1", "jf-token")
        assertTrue(result.isSuccess)
        val items = result.getOrThrow()
        assertEquals(listOf("new-movie", "old-series"), items.map { it.id })
        assertTrue((items[0].dateCreatedMs ?: 0L) > (items[1].dateCreatedMs ?: 0L))

        assertTrue(paths.any { it.contains("SortBy=DateCreated") && it.contains("SortOrder=Descending") })
        assertTrue(paths.any { it.contains("/Users/user-1/Items/Latest") })
    }

    @Test
    fun preserveKnownLastPlayedDates_retainsDateCreatedAndPremiereDateOnNullOverwrite() = runBlocking {
        val dao = FakeJellyfinDao()
        dao.insertOrUpdate(
            JellyfinMediaEntity(
                id = "m1",
                title = "Bob el jugador",
                type = "Movie",
                productionYear = 1956,
                dateCreatedMs = 1_764_950_000_000L,
                premiereDateMs = -441_763_200_000L
            )
        )

        val incomingWithoutDates = listOf(
            JellyfinMediaEntity(
                id = "m1",
                title = "Bob el jugador",
                type = "Movie",
                productionYear = 1956,
                dateCreatedMs = null,
                premiereDateMs = null
            )
        )

        val preserved = dao.preserveKnownLastPlayedDates(incomingWithoutDates)
        assertEquals(1_764_950_000_000L, preserved.single().dateCreatedMs)
        assertEquals(-441_763_200_000L, preserved.single().premiereDateMs)
    }

    @Test
    fun toEntity_doesNotUseDateCreatedAsPremiereDateWhenProductionYearExists() {
        val dto = JellyfinItemDto(
            id = "classic-1",
            name = "Bob el jugador",
            type = "Movie",
            productionYear = 1956,
            premiereDate = null,
            dateCreated = "2026-12-05T18:00:00Z"
        )

        val entity = dto.toEntity()
        assertNotNull(entity.dateCreatedMs)
        assertNull(entity.premiereDateMs)

        val dtoWithPremiere = dto.copy(premiereDate = "1956-04-27T00:00:00Z")
        val entityWithPremiere = dtoWithPremiere.toEntity()
        assertNotNull(entityWithPremiere.premiereDateMs)
        assertTrue(entityWithPremiere.premiereDateMs!! < 0L)
    }

    @Test
    fun getLatest_doesNotPopulateCacheWhenDateCreatedQueryFails() = runBlocking {
        val baseUrl = server.url("/").toString().trimEnd('/')
        MediaCaches.invalidateServerCaches()
        server.dispatcher = latestDispatcher(
            moviesSeriesResponse = MockResponse().setResponseCode(500),
            latestBody = """[{"Id":"latest-only","Name":"Serie Nueva","Type":"Series","ProductionYear":2025,"DateCreated":"2026-12-05T10:00:00Z"}]"""
        )

        val dao = FakeJellyfinDao()
        val policy = MediaAccessPolicy(null, null)
        val local = LocalMediaRepository(dao, policy)
        val remote = JellyfinMediaRemoteRepository(dao, policy, local, null)

        val result = remote.getLatest(baseUrl, "user-1", "jf-token")
        assertTrue(result.isSuccess)
        assertNull(MediaCaches.serverLatestCache.get("$baseUrl-user-1"))
    }

    @Test
    fun applyRemoteLibraryChanges_updatesSeededAllowedIdsSoNewMoviesAreNotHidden() = runBlocking {
        val baseUrl = server.url("/").toString().trimEnd('/')
        server.enqueue(
            MockResponse().setBody(
                """{"Items":[{"Id":"m2","Name":"Película Reciente","Type":"Movie","ProductionYear":2026,"DateCreated":"2026-12-06T01:20:00Z"}],"TotalRecordCount":1}"""
            )
        )

        val dao = FakeJellyfinDao()
        dao.insertOrUpdate(
            JellyfinMediaEntity(
                id = "m1",
                title = "Existente",
                type = "Movie",
                dateCreatedMs = 1_764_000_000_000L
            )
        )
        val allowedDao = FakeAllowedMediaDao()
        val policy = MediaAccessPolicy(allowedMediaDao = allowedDao)
        policy.saveAllowedIds("user-1", setOf("m1"))
        val local = LocalMediaRepository(dao, policy)
        val syncRepo = MediaSyncRepository(jellyfinDao = dao, accessPolicy = policy)

        val applied = syncRepo.applyRemoteLibraryChanges(
            serverUrl = baseUrl,
            userId = "user-1",
            token = "jf-token",
            upsertedIds = listOf("m2"),
            removedIds = emptyList()
        ).getOrThrow()

        assertTrue(applied)
        assertTrue(allowedDao.isAllowed("m2"))
        assertFalse(local.hasRealRestrictions())
        assertTrue(local.getLatestLocal(baseUrl, "user-1", 20).any { it.id == "m2" })
    }

    @Test
    fun getLatest_addsFetchedIdsToSeededAllowedIds() = runBlocking {
        val baseUrl = server.url("/").toString().trimEnd('/')
        MediaCaches.invalidateServerCaches()
        server.dispatcher = latestDispatcher(
            moviesSeriesBody = """{"Items":[{"Id":"new-movie","Name":"Nueva Alta","Type":"Movie","ProductionYear":2026,"DateCreated":"2026-12-06T01:25:00Z"}],"TotalRecordCount":1}"""
        )

        val dao = FakeJellyfinDao()
        val allowedDao = FakeAllowedMediaDao()
        val policy = MediaAccessPolicy(allowedMediaDao = allowedDao)
        policy.saveAllowedIds("user-1", setOf("existing-1"))
        val local = LocalMediaRepository(dao, policy)
        val remote = JellyfinMediaRemoteRepository(dao, policy, local, null)

        val items = remote.getLatest(baseUrl, "user-1", "jf-token").getOrThrow()
        assertEquals(listOf("new-movie"), items.map { it.id })
        assertTrue(allowedDao.isAllowed("new-movie"))
    }

    @Test
    fun getLatest_ranksExistingSeriesAboveMoviesWhenNewEpisodeArrives() = runBlocking {
        val baseUrl = server.url("/").toString().trimEnd('/')
        MediaCaches.invalidateServerCaches()
        server.dispatcher = latestDispatcher(
            moviesSeriesBody = """{"Items":[{"Id":"m1","Name":"Manolito Gafotas","Type":"Movie","ProductionYear":2001,"DateCreated":"2026-12-06T10:01:42Z"}],"TotalRecordCount":1}""",
            latestBody = """[{"Id":"sas-1","Name":"SAS Rogue Heroes","Type":"Series","ProductionYear":2022,"DateCreated":"2026-11-24T04:17:05Z"}]""",
            episodesBody = """{"Items":[{"Id":"ep-6","Name":"Episodio 6","Type":"Episode","SeriesId":"sas-1","DateCreated":"2026-12-06T10:32:00Z"}],"TotalRecordCount":1}"""
        )

        val dao = FakeJellyfinDao()
        val policy = MediaAccessPolicy(null, null)
        val local = LocalMediaRepository(dao, policy)
        val remote = JellyfinMediaRemoteRepository(dao, policy, local, null)

        val items = remote.getLatest(baseUrl, "user-1", "jf-token").getOrThrow()
        assertEquals(listOf("sas-1", "m1"), items.map { it.id })
        assertTrue((items[0].dateCreatedMs ?: 0L) > (items[1].dateCreatedMs ?: 0L))

        // También al leer solo desde Room sin caché remota, el episodio más reciente mantiene arriba la serie.
        MediaCaches.serverLatestCache.clear()
        dao.insertOrUpdate(
            JellyfinMediaEntity(
                id = "ep-6",
                title = "Episodio 6",
                type = "Episode",
                seriesId = "sas-1",
                dateCreatedMs = items[0].dateCreatedMs
            )
        )
        val localItems = local.getLatestLocal(baseUrl, "user-1", 20)
        assertEquals(listOf("sas-1", "m1"), localItems.map { it.id })
    }

    @Test
    fun applyRemoteLibraryChanges_episodeUpsertAllowsParentSeriesAndUpdatesLatestOrder() = runBlocking {
        val baseUrl = server.url("/").toString().trimEnd('/')
        MediaCaches.invalidateServerCaches()
        server.enqueue(
            MockResponse().setBody(
                """{"Items":[{"Id":"ep-new","Name":"Nuevo Episodio","Type":"Episode","SeriesId":"sas-1","DateCreated":"2026-12-06T11:00:00Z"}],"TotalRecordCount":1}"""
            )
        )

        val dao = FakeJellyfinDao()
        dao.insertOrUpdateAll(
            listOf(
                JellyfinMediaEntity(id = "m1", title = "Película", type = "Movie", dateCreatedMs = 1_765_015_302_000L),
                JellyfinMediaEntity(id = "sas-1", title = "SAS Rogue Heroes", type = "Series", dateCreatedMs = 1_763_957_825_000L)
            )
        )
        val allowedDao = FakeAllowedMediaDao()
        val policy = MediaAccessPolicy(allowedMediaDao = allowedDao)
        policy.saveAllowedIds("user-1", setOf("m1"))
        val local = LocalMediaRepository(dao, policy)
        val syncRepo = MediaSyncRepository(jellyfinDao = dao, accessPolicy = policy)

        val applied = syncRepo.applyRemoteLibraryChanges(
            serverUrl = baseUrl,
            userId = "user-1",
            token = "jf-token",
            upsertedIds = listOf("ep-new"),
            removedIds = emptyList()
        ).getOrThrow()

        assertTrue(applied)
        assertTrue(allowedDao.isAllowed("ep-new"))
        assertTrue(allowedDao.isAllowed("sas-1"))
        val localItems = local.getLatestLocal(baseUrl, "user-1", 20)
        assertEquals(listOf("sas-1", "m1"), localItems.map { it.id })
    }

    private fun latestDispatcher(
        onRequest: (String) -> Unit = {},
        moviesSeriesBody: String = """{"Items":[],"TotalRecordCount":0}""",
        moviesSeriesResponse: MockResponse? = null,
        latestBody: String = """[]""",
        episodesBody: String = """{"Items":[],"TotalRecordCount":0}"""
    ): Dispatcher = object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse {
            val path = request.path.orEmpty()
            onRequest(path)
            return when {
                path.contains("/Items/Latest") -> MockResponse().setBody(latestBody)
                path.contains("IncludeItemTypes=Episode") -> MockResponse().setBody(episodesBody)
                else -> moviesSeriesResponse ?: MockResponse().setBody(moviesSeriesBody)
            }
        }
    }

    private class FakeSyncStore(var prefs: UserPreferences) : ServerSyncPreferencesStore {
        override suspend fun readPreferences(): UserPreferences = prefs

        override suspend fun setTmdbServerConfigured(configured: Boolean) {
            prefs = prefs.copy(tmdbServerConfigured = configured)
        }

        override suspend fun applyServerTraktCredentials(
            accessToken: String,
            clientId: String,
            clientSecret: String,
            revision: Int
        ) {
            prefs = prefs.copy(
                traktAccessToken = accessToken,
                traktClientId = clientId,
                traktClientSecret = clientSecret,
                traktUseServer = true,
                traktServerRevision = revision
            )
        }

        override suspend fun clearServerSyncedTraktCredentials() {
            prefs = prefs.copy(
                traktAccessToken = "",
                traktServerRevision = 0,
                traktUseServer = true
            )
        }
    }
}
