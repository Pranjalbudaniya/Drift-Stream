package com.drift.stream.presentation.probe

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.ThemeMode
import com.drift.stream.platform.ClipboardWriter
import com.drift.stream.platform.JdkClipboardWriter
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.InputModality
import com.drift.stream.presentation.theme.LocalInputModality
import com.drift.stream.presentation.theme.tokens.icons.DriftLogoTile
import com.drift.stream.presentation.theme.trackInputModality
import com.drift.stream.resources.Res
import com.drift.stream.resources.scroll_probe_clear
import com.drift.stream.resources.scroll_probe_copy
import com.drift.stream.resources.scroll_probe_title
import org.jetbrains.compose.resources.stringResource
import java.awt.AWTEvent
import java.awt.EventQueue
import java.awt.Toolkit
import java.awt.event.AWTEventListener
import java.awt.event.MouseWheelEvent
import javax.swing.SwingUtilities

private const val TARGET_PROMPT = "Swipe or scroll here"

fun runScrollProbeWindow() {
    application {
        val dimensions = DriftTheme.dimensions
        val windowState =
            rememberWindowState(
                width = dimensions.probeWindowWidth,
                height = dimensions.probeWindowHeight,
                position = WindowPosition(Alignment.Center),
            )
        Window(
            onCloseRequest = ::exitApplication,
            state = windowState,
            icon = rememberVectorPainter(DriftLogoTile),
            title = stringResource(Res.string.scroll_probe_title),
        ) {
            val inputModality = remember { InputModality() }
            val env = remember { currentProbeEnvironment() }
            val clipboard = remember { JdkClipboardWriter() }
            CompositionLocalProvider(LocalInputModality provides inputModality) {
                Box(modifier = Modifier.fillMaxSize().trackInputModality(inputModality)) {
                    DriftTheme {
                        ScrollProbeScreen(
                            env = env,
                            clipboard = clipboard,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ScrollProbeScreen(
    env: ProbeEnvironmentInfo,
    clipboard: ClipboardWriter,
) {
    val lines = remember { mutableStateListOf<String>() }
    val clockState = remember { ProbeTimestampClock() }
    val headerText = remember(env) { formatProbeHeader(env) }

    val appendLine: (String) -> Unit =
        remember(lines, clockState) {
            { formatted ->
                if (lines.size >= MAX_PROBE_LOG_LINES) {
                    lines.removeAt(0)
                }
                lines.add(formatted)
            }
        }

    RegisterAwtWheelProbe(clockState = clockState, onLine = appendLine)

    Surface(modifier = Modifier.fillMaxSize()) {
        val spacing = DriftTheme.spacing
        Column(
            modifier = Modifier.fillMaxSize().padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            ProbeHeaderSection(
                headerText = headerText,
                onCopy = { clipboard.copy("$headerText\n\n${lines.joinToString("\n")}") },
                onClear = {
                    lines.clear()
                    clockState.reset()
                },
            )
            ProbeTargetArea(
                clockState = clockState,
                onLine = appendLine,
            )
            ProbeLogList(
                lines = lines,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun RegisterAwtWheelProbe(
    clockState: ProbeTimestampClock,
    onLine: (String) -> Unit,
) {
    DisposableEffect(clockState, onLine) {
        val toolkit = Toolkit.getDefaultToolkit()
        val listener =
            AWTEventListener { event ->
                val wheel = event as? MouseWheelEvent ?: return@AWTEventListener
                val elapsed = clockState.nextElapsedMs()
                val line =
                    formatAwtWheelLine(
                        elapsedMs = elapsed,
                        data =
                            AwtWheelData(
                                wheelRotation = wheel.wheelRotation,
                                preciseWheelRotation = wheel.preciseWheelRotation,
                                scrollAmount = wheel.scrollAmount,
                                scrollType = wheel.scrollType,
                                shift = wheel.isShiftDown,
                            ),
                    )
                if (EventQueue.isDispatchThread()) {
                    onLine(line)
                } else {
                    SwingUtilities.invokeLater { onLine(line) }
                }
            }
        toolkit.addAWTEventListener(listener, AWTEvent.MOUSE_WHEEL_EVENT_MASK)
        onDispose { toolkit.removeAWTEventListener(listener) }
    }
}

@Composable
private fun ProbeHeaderSection(
    headerText: String,
    onCopy: () -> Unit,
    onClear: () -> Unit,
) {
    val spacing = DriftTheme.spacing
    val shapes = DriftTheme.shapes
    var copyFocused by remember { mutableStateOf(false) }
    var clearFocused by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Text(
            text = headerText,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Button(
                onClick = onCopy,
                shape = shapes.button,
                modifier =
                    Modifier
                        .onFocusChanged { copyFocused = it.isFocused }
                        .driftFocusRing(focused = copyFocused, shape = shapes.button),
            ) {
                Text(stringResource(Res.string.scroll_probe_copy))
            }
            OutlinedButton(
                onClick = onClear,
                shape = shapes.button,
                modifier =
                    Modifier
                        .onFocusChanged { clearFocused = it.isFocused }
                        .driftFocusRing(focused = clearFocused, shape = shapes.button),
            ) {
                Text(stringResource(Res.string.scroll_probe_clear))
            }
        }
    }
}

@Composable
private fun ProbeTargetArea(
    clockState: ProbeTimestampClock,
    onLine: (String) -> Unit,
) {
    val dimensions = DriftTheme.dimensions
    val shapes = DriftTheme.shapes
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .fillMaxWidth()
                .height(dimensions.probeTargetHeight)
                .background(MaterialTheme.colorScheme.surfaceVariant, shapes.card)
                .border(dimensions.probeBorderWidth, MaterialTheme.colorScheme.outline, shapes.card)
                .pointerInput(clockState, onLine) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            handleComposeProbeEvent(event, clockState, onLine)
                        }
                    }
                },
    ) {
        Text(
            text = TARGET_PROMPT,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ProbeLogList(
    lines: List<String>,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    val shapes = DriftTheme.shapes
    val listState = rememberLazyListState()

    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) {
            listState.scrollToItem(lines.lastIndex)
        }
    }

    LazyColumn(
        state = listState,
        modifier =
            modifier
                .border(dimensions.probeBorderWidth, MaterialTheme.colorScheme.outlineVariant, shapes.card)
                .padding(spacing.sm),
    ) {
        items(lines) { line ->
            Text(
                text = line,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

@Preview
@Composable
internal fun ScrollProbeLightPreview() {
    PreviewProbe(ThemeMode.LIGHT)
}

@Preview
@Composable
internal fun ScrollProbeDarkPreview() {
    PreviewProbe(ThemeMode.DARK)
}

@Composable
private fun PreviewProbe(mode: ThemeMode) {
    val inputModality = remember { InputModality() }
    val env =
        ProbeEnvironmentInfo(
            osName = "Linux",
            osVersion = "6.8",
            javaVersion = "21.0.5",
            javaVendor = "Eclipse Adoptium",
            javaVmName = "OpenJDK 64-Bit Server VM",
            toolkitClass = "sun.awt.X11.XToolkit",
            xdgSessionType = "wayland",
            waylandDisplay = "wayland-0",
            display = ":0",
            gdkBackend = null,
        )
    CompositionLocalProvider(LocalInputModality provides inputModality) {
        DriftTheme(settings = AppSettings(themeMode = mode)) {
            ScrollProbeScreen(
                env = env,
                clipboard =
                    object : ClipboardWriter {
                        override fun copy(text: String): Boolean = true
                    },
            )
        }
    }
}
