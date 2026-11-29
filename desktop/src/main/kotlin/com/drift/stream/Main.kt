package com.drift.stream

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.drift.stream.di.appModule
import com.drift.stream.di.dispatchersModule
import com.drift.stream.platform.WindowDefaults
import com.drift.stream.resources.Res
import com.drift.stream.resources.app_name
import com.drift.stream.spike.runTorrentSelfTest
import com.drift.stream.spike.runVlcSelfTest
import org.jetbrains.compose.resources.stringResource
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import java.awt.Dimension
import kotlin.system.exitProcess

private const val SELF_TEST_FLAG = "--vlc-selftest"
private const val TORRENT_SELF_TEST_FLAG = "--torrent-selftest"

fun main(args: Array<String>) {
    when (args.firstOrNull()) {
        SELF_TEST_FLAG -> exitProcess(runVlcSelfTest(args))
        TORRENT_SELF_TEST_FLAG -> exitProcess(runTorrentSelfTest(args))
    }
    launchDesktopApp()
}

private fun launchDesktopApp() =
    application {
        remember {
            startKoin {
                modules(dispatchersModule, appModule)
            }
        }
        val windowState =
            rememberWindowState(
                width = WindowDefaults.defaultWidth,
                height = WindowDefaults.defaultHeight,
                position = WindowPosition(Alignment.Center),
            )
        Window(
            onCloseRequest = {
                stopKoin()
                exitApplication()
            },
            state = windowState,
            title = stringResource(Res.string.app_name),
        ) {
            LaunchedEffect(window) {
                window.minimumSize =
                    Dimension(
                        WindowDefaults.MIN_WIDTH_PX,
                        WindowDefaults.MIN_HEIGHT_PX,
                    )
            }
            App()
        }
    }
