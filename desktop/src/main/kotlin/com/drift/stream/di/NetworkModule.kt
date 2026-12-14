package com.drift.stream.di

import com.drift.stream.core.AppInfo
import com.drift.stream.data.remote.addon.AddonApi
import com.drift.stream.data.remote.addon.AddonRemoteDataSource
import com.drift.stream.data.remote.addon.DiscoverPageLoader
import com.drift.stream.data.remote.addon.HomeRowLoader
import com.drift.stream.platform.ensureDataDir
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.koin.dsl.module
import org.koin.dsl.onClose
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

private const val CONNECT_TIMEOUT_SECONDS = 8L
private const val READ_TIMEOUT_SECONDS = 15L
private const val CALL_TIMEOUT_SECONDS = 20L
private const val BYTES_PER_KIB = 1024L
private const val CACHE_SIZE_MIB = 20L
private const val CACHE_SIZE_BYTES = CACHE_SIZE_MIB * BYTES_PER_KIB * BYTES_PER_KIB
private const val CACHE_SUBDIR = "cache"
private const val HTTP_CACHE_DIR = "http"

val networkModule =
    module {
        single {
            Json {
                ignoreUnknownKeys = true
                isLenient = true
                coerceInputValues = true
                explicitNulls = false
            }
        }
        single<OkHttpClient> {
            val cacheDir =
                ensureDataDir()
                    .resolve(CACHE_SUBDIR)
                    .resolve(HTTP_CACHE_DIR)
                    .toFile()
            val osName = System.getProperty("os.name").orEmpty()
            val versionName = get<AppInfo>().versionName
            OkHttpClient
                .Builder()
                .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .cache(Cache(cacheDir, CACHE_SIZE_BYTES))
                .addInterceptor { chain ->
                    val request =
                        chain
                            .request()
                            .newBuilder()
                            .header("User-Agent", "DriftStream/Desktop $osName $versionName")
                            .build()
                    chain.proceed(request)
                }.build()
        } onClose { client ->
            client?.dispatcher?.executorService?.shutdown()
            client?.connectionPool?.evictAll()
            client?.cache?.close()
        }
        single<Retrofit> {
            val contentType = "application/json".toMediaType()
            Retrofit
                .Builder()
                .baseUrl("https://localhost/")
                .client(get())
                .addConverterFactory(get<Json>().asConverterFactory(contentType))
                .build()
        }
        single<AddonApi> { get<Retrofit>().create(AddonApi::class.java) }
        single {
            AddonRemoteDataSource(
                api = get(),
                json = get(),
                dispatcher = get<CoroutineDispatcher>(DefaultDispatcher),
            )
        }
        single { HomeRowLoader(remote = get()) }
        single { DiscoverPageLoader(remote = get()) }
    }
