package com.drift.stream

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.drift.stream.data.bootstrap.DataBootstrap
import com.drift.stream.data.bootstrap.runDbSelfTest
import com.drift.stream.di.appModule
import com.drift.stream.di.dataModule
import com.drift.stream.di.dispatchersModule
import com.drift.stream.di.settingsModule
import com.drift.stream.platform.WindowDefaults
import com.drift.stream.presentation.theme.tokens.icons.DriftLogoTile
import com.drift.stream.resources.Res
import com.drift.stream.resources.app_name
import org.jetbrains.compose.resources.stringResource
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import java.awt.Dimension
import java.io.File
import kotlin.system.exitProcess

private const val DB_SELFTEST_FLAG = "--db-selftest"

fun main(args: Array<String>) {
    val selfTestIndex = args.indexOf(DB_SELFTEST_FLAG)
    if (selfTestIndex != -1) {
        val dataDirArg = args.getOrNull(selfTestIndex + 1)
        if (dataDirArg.isNullOrBlank()) {
            System.err.println("Usage: drift-stream $DB_SELFTEST_FLAG <dataDir>")
            exitProcess(1)
        }
        val ok = runDbSelfTest(File(dataDirArg))
        if (!ok) {
            exitProcess(1)
        }
        return
    }

    application {
        remember {
            val koin =
                startKoin {
                    modules(dispatchersModule, appModule, settingsModule, dataModule)
                }.koin
            koin.get<DataBootstrap>().start()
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
            icon = rememberVectorPainter(DriftLogoTile),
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
}
