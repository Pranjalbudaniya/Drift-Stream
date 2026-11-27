package com.drift.stream.di

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.koin.dsl.module

val dispatchersModule =
    module {
        single<CoroutineDispatcher>(IoDispatcher) { Dispatchers.IO }
        single<CoroutineDispatcher>(DefaultDispatcher) { Dispatchers.Default }
        single<CoroutineDispatcher>(MainDispatcher) { Dispatchers.Main }
    }
