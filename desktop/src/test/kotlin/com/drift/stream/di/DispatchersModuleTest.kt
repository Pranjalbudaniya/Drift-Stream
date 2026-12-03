package com.drift.stream.di

import com.drift.stream.core.AppInfo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Test
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class DispatchersModuleTest {
    @After
    fun tearDown() {
        stopKoin()
    }

    @Test
    fun DM1_dispatchers_areProvidedWithNamedQualifiers() {
        val koin =
            startKoin {
                modules(dispatchersModule)
            }.koin

        val io = koin.get<CoroutineDispatcher>(IoDispatcher)
        val default = koin.get<CoroutineDispatcher>(DefaultDispatcher)
        val main = koin.get<CoroutineDispatcher>(MainDispatcher)

        assertSame(Dispatchers.IO, io)
        assertSame(Dispatchers.Default, default)
        assertSame(Dispatchers.Main, main)
        assertNotSame(io, default)
    }

    @Test
    fun DM2_koinStartsAndStopsCleanly() {
        val firstKoin =
            startKoin {
                modules(dispatchersModule, appModule)
            }.koin
        val firstAppInfo = firstKoin.get<AppInfo>()
        assertNotNull(firstAppInfo)
        assertEquals("0.1.0", firstAppInfo.versionName)
        stopKoin()

        val secondKoin =
            startKoin {
                modules(dispatchersModule, appModule)
            }.koin
        val secondAppInfo = secondKoin.get<AppInfo>()
        assertNotNull(secondAppInfo)
        assertEquals("0.1.0", secondAppInfo.versionName)
        stopKoin()
    }
}
