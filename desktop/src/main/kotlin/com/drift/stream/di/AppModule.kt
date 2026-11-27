package com.drift.stream.di

import com.drift.stream.core.AppInfo
import org.koin.dsl.module

val appModule =
    module {
        single { AppInfo.load() }
    }
