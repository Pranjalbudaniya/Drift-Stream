package com.drift.stream.presentation.probe

import androidx.compose.runtime.Immutable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.areAnyPressed
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isBackPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isForwardPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import java.awt.Toolkit
import java.util.concurrent.TimeUnit

internal const val MAX_PROBE_LOG_LINES = 300
private const val BUTTON_PRIMARY = 0
private const val BUTTON_SECONDARY = 1
private const val BUTTON_TERTIARY = 2
private const val BUTTON_BACK = 3
private const val BUTTON_FORWARD = 4
private const val UNSET_VALUE = "<unset>"

@Immutable
internal data class ProbeEnvironmentInfo(
    val osName: String,
    val osVersion: String,
    val javaVersion: String,
    val javaVendor: String,
    val javaVmName: String,
    val toolkitClass: String,
    val xdgSessionType: String?,
    val waylandDisplay: String?,
    val display: String?,
    val gdkBackend: String?,
)

@Immutable
internal data class ScrollModifiers(
    val shift: Boolean = false,
    val ctrl: Boolean = false,
    val alt: Boolean = false,
)

@Immutable
internal data class AwtWheelData(
    val wheelRotation: Int,
    val preciseWheelRotation: Double,
    val scrollAmount: Int,
    val scrollType: Int,
    val shift: Boolean,
)

internal fun formatProbeHeader(env: ProbeEnvironmentInfo): String {
    val lineOs = "os=${env.osName.orUnset()} ${env.osVersion.orUnset()}"
    val lineJava =
        "java=${env.javaVersion.orUnset()} | vendor=${env.javaVendor.orUnset()} | " +
            "vm=${env.javaVmName.orUnset()}"
    val lineToolkit = "toolkit=${env.toolkitClass.orUnset()}"
    val lineSession =
        "session=${env.xdgSessionType.orUnset()} | wayland=${env.waylandDisplay.orUnset()} | " +
            "display=${env.display.orUnset()} | gdk=${env.gdkBackend.orUnset()}"
    return listOf(lineOs, lineJava, lineToolkit, lineSession).joinToString("\n")
}

internal fun formatScrollLine(
    elapsedMs: Long,
    dx: Float,
    dy: Float,
    modifiers: ScrollModifiers = ScrollModifiers(),
): String =
    "t=$elapsedMs compose scroll dx=${formatFloat(dx)} dy=${formatFloat(dy)} " +
        "shift=${modifiers.shift} ctrl=${modifiers.ctrl} alt=${modifiers.alt}"

internal fun formatAwtWheelLine(
    elapsedMs: Long,
    data: AwtWheelData,
): String =
    "t=$elapsedMs awt wheel rot=${data.wheelRotation} precise=${formatDouble(data.preciseWheelRotation)} " +
        "amount=${data.scrollAmount} type=${data.scrollType} shift=${data.shift}"

internal fun formatPointerButtonLine(
    elapsedMs: Long,
    action: String,
    button: Int,
    delta: Offset? = null,
): String =
    if (delta == null) {
        "t=$elapsedMs compose $action button=$button"
    } else {
        "t=$elapsedMs compose $action button=$button dx=${formatFloat(delta.x)} dy=${formatFloat(delta.y)}"
    }

internal fun currentProbeEnvironment(): ProbeEnvironmentInfo =
    ProbeEnvironmentInfo(
        osName = System.getProperty("os.name").orEmpty(),
        osVersion = System.getProperty("os.version").orEmpty(),
        javaVersion = System.getProperty("java.version").orEmpty(),
        javaVendor = System.getProperty("java.vendor").orEmpty(),
        javaVmName = System.getProperty("java.vm.name").orEmpty(),
        toolkitClass = Toolkit.getDefaultToolkit()::class.java.name,
        xdgSessionType = System.getenv("XDG_SESSION_TYPE"),
        waylandDisplay = System.getenv("WAYLAND_DISPLAY"),
        display = System.getenv("DISPLAY"),
        gdkBackend = System.getenv("GDK_BACKEND"),
    )

@OptIn(ExperimentalComposeUiApi::class)
internal fun handleComposeProbeEvent(
    event: PointerEvent,
    clockState: ProbeTimestampClock,
    onLine: (String) -> Unit,
) {
    when (event.type) {
        PointerEventType.Scroll -> {
            val delta = event.changes.firstOrNull()?.scrollDelta ?: Offset.Zero
            val elapsed = clockState.nextElapsedMs()
            onLine(
                formatScrollLine(
                    elapsedMs = elapsed,
                    dx = delta.x,
                    dy = delta.y,
                    modifiers =
                        ScrollModifiers(
                            shift = event.keyboardModifiers.isShiftPressed,
                            ctrl = event.keyboardModifiers.isCtrlPressed,
                            alt = event.keyboardModifiers.isAltPressed,
                        ),
                ),
            )
        }

        PointerEventType.Press -> {
            val btn = event.button?.index ?: activeButtonIndex(event.buttons)
            onLine(formatPointerButtonLine(clockState.nextElapsedMs(), "press", btn))
        }

        PointerEventType.Release -> {
            val btn = event.button?.index ?: BUTTON_PRIMARY
            onLine(formatPointerButtonLine(clockState.nextElapsedMs(), "release", btn))
        }

        PointerEventType.Move -> {
            if (event.buttons.areAnyPressed) {
                val change = event.changes.firstOrNull()
                val moveDelta = if (change != null) change.position - change.previousPosition else Offset.Zero
                val btn = activeButtonIndex(event.buttons)
                onLine(formatPointerButtonLine(clockState.nextElapsedMs(), "drag", btn, moveDelta))
            }
        }
    }
}

private fun activeButtonIndex(buttons: PointerButtons): Int =
    when {
        buttons.isPrimaryPressed -> BUTTON_PRIMARY
        buttons.isSecondaryPressed -> BUTTON_SECONDARY
        buttons.isTertiaryPressed -> BUTTON_TERTIARY
        buttons.isBackPressed -> BUTTON_BACK
        buttons.isForwardPressed -> BUTTON_FORWARD
        else -> -1
    }

internal class ProbeTimestampClock {
    private var previousNs: Long? = null

    @Synchronized
    fun nextElapsedMs(): Long {
        val now = System.nanoTime()
        val prev = previousNs
        previousNs = now
        return if (prev == null) 0L else TimeUnit.NANOSECONDS.toMillis(now - prev)
    }

    @Synchronized
    fun reset() {
        previousNs = null
    }
}

private fun String?.orUnset(): String = if (this.isNullOrBlank()) UNSET_VALUE else this

private fun formatFloat(value: Float): String = (if (value == 0f) 0f else value).toString()

private fun formatDouble(value: Double): String = (if (value == 0.0) 0.0 else value).toString()
