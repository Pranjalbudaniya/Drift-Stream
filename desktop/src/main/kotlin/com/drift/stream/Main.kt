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
import com.drift.stream.di.DefaultDispatcher
import com.drift.stream.di.appModule
import com.drift.stream.di.dataModule
import com.drift.stream.di.dispatchersModule
import com.drift.stream.di.imageModule
import com.drift.stream.di.networkModule
import com.drift.stream.di.settingsModule
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.usecase.EnsureDefaultAddons
import com.drift.stream.platform.WindowDefaults
import com.drift.stream.presentation.probe.runScrollProbeWindow
import com.drift.stream.presentation.theme.tokens.icons.DriftLogoTile
import com.drift.stream.resources.Res
import com.drift.stream.resources.app_name
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.core.Koin
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import java.awt.Dimension
import java.io.File
import kotlin.system.exitProcess

private const val DB_SELFTEST_FLAG = "--db-selftest"
private const val SCROLL_PROBE_FLAG = "--scroll-probe"
private val StartupLogger = System.getLogger("com.drift.stream.Startup")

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
    if (args.contains(SCROLL_PROBE_FLAG)) {
        runScrollProbeWindow()
        return
    }

    application {
        val startupScope =
            remember {
                val koin =
                    startKoin {
                        modules(dispatchersModule, appModule, settingsModule, dataModule, networkModule, imageModule)
                    }.koin
                launchStartupBootstrapAndSeeding(koin)
            }
        val windowState =
            rememberWindowState(
                width = WindowDefaults.defaultWidth,
                height = WindowDefaults.defaultHeight,
                position = WindowPosition(Alignment.Center),
            )
        Window(
            onCloseRequest = {
                startupScope.cancel()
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

private fun launchStartupBootstrapAndSeeding(koin: Koin): CoroutineScope {
    val scope = CoroutineScope(SupervisorJob() + koin.get<CoroutineDispatcher>(DefaultDispatcher))
    scope.launch {
        koin.get<DataBootstrap>().ensureInitialized()
        val outcome = koin.get<EnsureDefaultAddons>()()
        if (outcome is Outcome.Failure) {
            StartupLogger.log(
                System.Logger.Level.WARNING,
                "Default addon seeding failed: ${outcome.error}",
            )
        }
    }
    return scope
}
