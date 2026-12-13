package com.drift.stream.presentation.home

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import com.drift.stream.presentation.theme.tokens.ROW_SCROLL_PX_PER_UNIT
import com.drift.stream.presentation.theme.tokens.ROW_X11_STEP_DP
import java.awt.Toolkit

private const val X11_TOOLKIT_CLASS_NAME = "sun.awt.X11.XToolkit"

private val DefaultToolkitClassName: String by lazy {
    runCatching { Toolkit.getDefaultToolkit()::class.java.name }.getOrDefault("")
}

internal val LocalToolkitClassName = staticCompositionLocalOf { DefaultToolkitClassName }

internal fun isX11Toolkit(toolkitClassName: String): Boolean = toolkitClassName == X11_TOOLKIT_CLASS_NAME

@OptIn(ExperimentalComposeUiApi::class)
internal fun Modifier.rowScrollInput(
    state: LazyListState,
    onScrollActivity: () -> Unit = {},
    toolkitClassName: String = DefaultToolkitClassName,
): Modifier {
    val x11Enabled = isX11Toolkit(toolkitClassName)
    return pointerInput(state, onScrollActivity, x11Enabled) {
        val pxPerUnit = ROW_SCROLL_PX_PER_UNIT.toPx()
        val x11StepPx = ROW_X11_STEP_DP.toPx()
        val consumedButtons = mutableSetOf<PointerButton?>()
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                when {
                    event.type == PointerEventType.Scroll -> {
                        dispatchWheelScroll(
                            event = event,
                            state = state,
                            pxPerUnit = pxPerUnit,
                            onScrollActivity = onScrollActivity,
                        )
                    }

                    x11Enabled -> {
                        dispatchX11CarryOver(
                            event = event,
                            state = state,
                            stepPx = x11StepPx,
                            consumedButtons = consumedButtons,
                            onScrollActivity = onScrollActivity,
                        )
                    }
                }
            }
        }
    }
}

private fun dispatchWheelScroll(
    event: PointerEvent,
    state: LazyListState,
    pxPerUnit: Float,
    onScrollActivity: () -> Unit,
) {
    val change = event.changes.firstOrNull { !it.isConsumed } ?: return
    val delta = change.scrollDelta
    val dx =
        when {
            delta.x != 0f -> delta.x
            event.keyboardModifiers.isShiftPressed -> delta.y
            else -> 0f
        }
    if (dx != 0f) {
        onScrollActivity()
        state.dispatchRawDelta(dx * pxPerUnit)
        event.changes.forEach { it.consume() }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
private fun dispatchX11CarryOver(
    event: PointerEvent,
    state: LazyListState,
    stepPx: Float,
    consumedButtons: MutableSet<PointerButton?>,
    onScrollActivity: () -> Unit,
) {
    val button = event.button
    val isNavButton = button == PointerButton.Back || button == PointerButton.Forward
    if (!isNavButton) return

    if (event.type == PointerEventType.Press && event.changes.any { !it.isConsumed }) {
        val deltaPx = if (button == PointerButton.Back) -stepPx else stepPx
        onScrollActivity()
        state.dispatchRawDelta(deltaPx)
        event.changes.forEach { it.consume() }
        consumedButtons.add(button)
    } else if (event.type == PointerEventType.Release && consumedButtons.remove(button)) {
        event.changes.forEach { it.consume() }
    }
}
