package com.drift.stream.di

import com.drift.stream.core.AppInfo
import com.drift.stream.platform.ClipboardWriter
import com.drift.stream.platform.JdkClipboardWriter
import com.drift.stream.platform.JdkUrlOpener
import com.drift.stream.platform.UrlOpener
import org.koin.dsl.module

val appModule =
    module {
        single { AppInfo.load() }
        single<UrlOpener> { JdkUrlOpener() }
        single<ClipboardWriter> { JdkClipboardWriter() }
    }
