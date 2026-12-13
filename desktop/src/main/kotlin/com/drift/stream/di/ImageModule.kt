package com.drift.stream.di

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.disk.DiskCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.drift.stream.platform.ensureDataDir
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import org.koin.dsl.module
import org.koin.dsl.onClose

private const val IMAGE_CACHE_SUBDIR = "cache"
private const val IMAGES_DIR = "images"
private const val BYTES_PER_KIB = 1024L
private const val IMAGE_DISK_CACHE_MIB = 256L
const val IMAGE_DISK_CACHE_MAX_BYTES: Long = IMAGE_DISK_CACHE_MIB * BYTES_PER_KIB * BYTES_PER_KIB

val imageModule =
    module {
        single<ImageLoader> {
            val cacheDir =
                ensureDataDir()
                    .resolve(IMAGE_CACHE_SUBDIR)
                    .resolve(IMAGES_DIR)
                    .toFile()
                    .toOkioPath()
            val okHttpClient: OkHttpClient = get()
            ImageLoader
                .Builder(PlatformContext.INSTANCE)
                .components {
                    add(OkHttpNetworkFetcherFactory(callFactory = { okHttpClient }))
                }.diskCache {
                    DiskCache
                        .Builder()
                        .directory(cacheDir)
                        .maxSizeBytes(IMAGE_DISK_CACHE_MAX_BYTES)
                        .build()
                }.build()
        } onClose { loader ->
            loader?.shutdown()
        }
    }
