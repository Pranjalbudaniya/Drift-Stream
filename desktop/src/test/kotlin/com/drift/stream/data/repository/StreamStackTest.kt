package com.drift.stream.data.repository

import com.drift.stream.data.remote.addon.AddonApi
import com.drift.stream.data.remote.addon.AddonRemoteDataSource
import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.AddonManifest
import com.drift.stream.domain.model.AddonSource
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.ManifestHints
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.model.ResourceSpec
import com.drift.stream.domain.model.StreamFilters
import com.drift.stream.domain.model.StreamKind
import com.drift.stream.domain.model.StreamSort
import com.drift.stream.domain.model.TypeFilter
import com.drift.stream.domain.repository.AddonRepository
import com.drift.stream.domain.repository.ContentPrefsRepository
import com.drift.stream.domain.usecase.StreamOrdering
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val HTTP_OK = 200
private const val HTTP_SERVER_ERROR = 500

class StreamStackTest {
    private var server: HttpServer? = null
    private var okHttpClient: OkHttpClient? = null

    @After
    fun tearDown() {
        server?.stop(0)
        server = null
        okHttpClient?.let { client ->
            client.dispatcher.executorService.shutdown()
            client.connectionPool.evictAll()
        }
        okHttpClient = null
    }

    @Test
    fun SK1_realHttpStack_emitsParsedGoodStreamsAndHttp500Failure_doneTrue() =
        runBlocking {
            val harness = startStack()
            val states = harness.repository.streams("movie", "tt123456").toList()

            assertTrue(states.size >= 2)
            assertFalse(states.first().done)
            assertEquals(0, states.first().answered)
            assertEquals(2, states.first().total)

            val finalState = states.last()
            assertTrue(finalState.done)
            assertEquals(2, finalState.answered)
            assertEquals(2, finalState.total)
            assertEquals(4, finalState.items.size)
            assertTrue(finalState.items.all { it.addonNames == listOf("Good Addon") })
            assertEquals(1, finalState.failures.size)
            assertEquals("Bad Addon", finalState.failures.single().addonName)
            assertEquals(AppError.Http(HTTP_SERVER_ERROR), finalState.failures.single().error)
            assertTrue(
                harness.recordedPaths.containsAll(
                    listOf("/good/stream/movie/tt123456.json", "/bad/stream/movie/tt123456.json"),
                ),
            )
        }

    @Test
    fun SK2_realHttpStack_parsedStreamsSortAndFilterByPureRules() =
        runBlocking {
            val harness = startStack()
            val items =
                harness.repository
                    .streams("movie", "tt123456")
                    .toList()
                    .last()
                    .items

            val sortedByQuality = StreamOrdering.sort(items, StreamSort.QUALITY)
            assertEquals(listOf(1080, 720, null, null), sortedByQuality.map { it.resolution })
            assertEquals("Direct Stream", sortedByQuality[0].stream.name)

            val only1080 = StreamOrdering.applyFilters(items, StreamFilters(resolution = 1080))
            assertEquals(1, only1080.size)
            assertEquals(StreamKind.Direct, only1080.single().kind)
            assertEquals("movie.1080p.mp4", only1080.single().fileName)

            val onlyTorrent = StreamOrdering.applyFilters(items, StreamFilters(type = TypeFilter.TORRENT))
            assertEquals(1, onlyTorrent.size)
            assertEquals(StreamKind.Torrent, onlyTorrent.single().kind)
            assertEquals(720, onlyTorrent.single().resolution)

            val onlyDirect = StreamOrdering.applyFilters(items, StreamFilters(type = TypeFilter.DIRECT))
            assertEquals(2, onlyDirect.size)
            assertTrue(onlyDirect.none { it.kind == StreamKind.ExternalLink })
        }

    private fun startStack(): StackHarness {
        val mixedJson = readFixture("streams_mixed.json").toByteArray(StandardCharsets.UTF_8)
        val errorJson = """{"error":"internal error"}""".toByteArray(StandardCharsets.UTF_8)
        val recordedPaths = CopyOnWriteArrayList<String>()

        val localServer =
            HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
                createContext("/good/") { exchange ->
                    recordedPaths.add(exchange.requestURI.rawPath)
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(HTTP_OK, mixedJson.size.toLong())
                    exchange.responseBody.use { it.write(mixedJson) }
                }
                createContext("/bad/") { exchange ->
                    recordedPaths.add(exchange.requestURI.rawPath)
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(HTTP_SERVER_ERROR, errorJson.size.toLong())
                    exchange.responseBody.use { it.write(errorJson) }
                }
                start()
            }
        server = localServer

        val json =
            Json {
                ignoreUnknownKeys = true
                isLenient = true
                coerceInputValues = true
                explicitNulls = false
            }
        val client = OkHttpClient.Builder().build()
        okHttpClient = client
        val retrofit =
            Retrofit
                .Builder()
                .baseUrl("http://127.0.0.1:${localServer.address.port}/")
                .client(client)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
        val api = retrofit.create(AddonApi::class.java)
        val remoteDataSource = AddonRemoteDataSource(api, json, Dispatchers.Default)

        val goodUrl = "http://127.0.0.1:${localServer.address.port}/good/manifest.json"
        val badUrl = "http://127.0.0.1:${localServer.address.port}/bad/manifest.json"
        val addons = listOf(streamAddon("good", "Good Addon", goodUrl), streamAddon("bad", "Bad Addon", badUrl))

        val repository =
            StreamRepositoryImpl(
                addonRepository = StaticAddonRepository(addons),
                remoteDataSource = remoteDataSource,
                contentPrefsRepository = StaticContentPrefsRepository(familyMode = true),
                ioDispatcher = Dispatchers.IO,
                defaultDispatcher = Dispatchers.Default,
            )

        return StackHarness(repository = repository, recordedPaths = recordedPaths)
    }

    private fun streamAddon(
        id: String,
        name: String,
        transportUrl: String,
    ): Addon =
        Addon(
            transportUrl = transportUrl,
            manifest =
                AddonManifest(
                    id = id,
                    version = "1.0.0",
                    name = name,
                    description = "Stack test addon",
                    logo = null,
                    background = null,
                    types = listOf("movie"),
                    idPrefixes = listOf("tt"),
                    resources =
                        listOf(
                            ResourceSpec(name = "stream", types = listOf("movie"), idPrefixes = listOf("tt")),
                        ),
                    catalogs = emptyList(),
                    behaviorHints =
                        ManifestHints(
                            adult = false,
                            p2p = true,
                            configurable = false,
                            configurationRequired = false,
                        ),
                ),
            enabled = true,
            position = 0,
            source = AddonSource.LOCAL,
            installedAt = 0L,
        )

    private fun readFixture(filename: String): String {
        val stream =
            javaClass.classLoader?.getResourceAsStream("fixtures/$filename")
                ?: error("Fixture not found: $filename")
        return stream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
    }
}

private class StackHarness(
    val repository: StreamRepositoryImpl,
    val recordedPaths: List<String>,
)

private class StaticContentPrefsRepository(
    familyMode: Boolean,
) : ContentPrefsRepository {
    override val familyMode: Flow<Boolean> = flowOf(familyMode)

    override suspend fun setFamilyMode(enabled: Boolean) = Unit
}

private class StaticAddonRepository(
    addons: List<Addon>,
) : AddonRepository {
    private val flow = MutableStateFlow(addons)

    override fun observeAll(): Flow<List<Addon>> = flow

    override fun observeEnabled(): Flow<List<Addon>> = flow

    override fun observeActive(): Flow<List<Addon>> = flow

    override fun observeHiddenSharedCount(): Flow<Int> = MutableStateFlow(0)

    override suspend fun get(transportUrl: String): Addon? = null

    override suspend fun fetchManifest(transportUrl: String): Outcome<AddonManifest> =
        Outcome.Failure(AppError.NotFound)

    override suspend fun install(transportUrl: String): Outcome<Addon> = Outcome.Failure(AppError.NotFound)

    override suspend fun refresh(transportUrl: String): Outcome<Addon> = Outcome.Failure(AppError.NotFound)

    override suspend fun remove(transportUrl: String) = Unit

    override suspend fun setEnabled(
        transportUrl: String,
        enabled: Boolean,
    ) = Unit

    override suspend fun move(
        transportUrl: String,
        toPosition: Int,
    ) = Unit

    override suspend fun setShared(
        transportUrl: String,
        shared: Boolean,
    ): Outcome<Unit> = Outcome.Success(Unit)

    override suspend fun setSharedEnabled(
        ownerProfileId: Long,
        transportUrl: String,
        enabled: Boolean,
    ) = Unit
}
