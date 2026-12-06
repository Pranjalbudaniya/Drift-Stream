package com.drift.stream.data.remote.addon

import com.drift.stream.di.appModule
import com.drift.stream.di.dispatchersModule
import com.drift.stream.di.networkModule
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.Outcome
import com.drift.stream.platform.DATA_DIR_OVERRIDE_PROPERTY
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val HTTP_OK = 200
private const val HTTP_NOT_FOUND = 404

class AddonHttpStackTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private var previousDataDir: String? = null
    private var server: HttpServer? = null

    @After
    fun tearDown() {
        server?.stop(0)
        server = null
        stopKoin()
        val prev = previousDataDir
        if (prev == null) {
            System.clearProperty(DATA_DIR_OVERRIDE_PROPERTY)
        } else {
            System.setProperty(DATA_DIR_OVERRIDE_PROPERTY, prev)
        }
    }

    @Test
    fun manifest_overLocalHttp_fetchesValidManifest_andSendsUserAgent() =
        runTest {
            val harness = startStack(HTTP_OK, readFixture("cinemeta_manifest.json"))
            val outcome = harness.dataSource.manifest("http://127.0.0.1:${harness.port}/manifest.json")

            assertTrue(outcome is Outcome.Success)
            assertEquals("Cinemeta", outcome.value.name)
            assertEquals(listOf("/manifest.json"), harness.recordedPaths)
            assertTrue(harness.recordedUserAgents.single().startsWith("DriftStream/Desktop "))
        }

    @Test
    fun catalog_overLocalHttp_encodesExtraSegmentInRequestPath() =
        runTest {
            val harness = startStack(HTTP_OK, readFixture("cinemeta_catalog_movie_top.json"))
            val outcome =
                harness.dataSource.catalog(
                    transportUrl = "http://127.0.0.1:${harness.port}/manifest.json",
                    type = "movie",
                    catalogId = "top",
                    extra = mapOf("genre" to "Action"),
                )

            assertTrue(outcome is Outcome.Success)
            assertTrue(outcome.value.items.isNotEmpty())
            assertEquals(listOf("/catalog/movie/top/genre=Action.json"), harness.recordedPaths)
        }

    @Test
    fun manifest_onHttp404_returnsAppErrorNotFound() =
        runTest {
            val harness = startStack(HTTP_NOT_FOUND, """{"error":"not found"}""")
            val outcome = harness.dataSource.manifest("http://127.0.0.1:${harness.port}/manifest.json")

            assertEquals(Outcome.Failure(AppError.NotFound), outcome)
            assertEquals(listOf("/manifest.json"), harness.recordedPaths)
        }

    private fun startStack(
        statusCode: Int,
        responseBody: String,
    ): HttpHarness {
        previousDataDir = System.getProperty(DATA_DIR_OVERRIDE_PROPERTY)
        System.setProperty(DATA_DIR_OVERRIDE_PROPERTY, tempFolder.newFolder("http-cache").absolutePath)

        val recordedPaths = CopyOnWriteArrayList<String>()
        val recordedUserAgents = CopyOnWriteArrayList<String>()
        val payload = responseBody.toByteArray(StandardCharsets.UTF_8)
        val localServer =
            HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
                createContext("/") { exchange ->
                    recordedPaths.add(exchange.requestURI.rawPath)
                    recordedUserAgents.add(exchange.requestHeaders.getFirst("User-Agent").orEmpty())
                    exchange.responseHeaders.add("Content-Type", "application/json")
                    exchange.sendResponseHeaders(statusCode, payload.size.toLong())
                    exchange.responseBody.use { it.write(payload) }
                }
                start()
            }
        server = localServer

        val koin =
            startKoin {
                modules(dispatchersModule, appModule, networkModule)
            }.koin
        return HttpHarness(
            port = localServer.address.port,
            dataSource = koin.get(),
            recordedPaths = recordedPaths,
            recordedUserAgents = recordedUserAgents,
        )
    }

    private fun readFixture(filename: String): String {
        val stream =
            javaClass.classLoader?.getResourceAsStream("fixtures/$filename")
                ?: error("Fixture not found: $filename")
        return stream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
    }
}

private class HttpHarness(
    val port: Int,
    val dataSource: AddonRemoteDataSource,
    val recordedPaths: List<String>,
    val recordedUserAgents: List<String>,
)
