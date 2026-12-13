package com.drift.stream.presentation.home

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import com.drift.stream.presentation.theme.tokens.ROW_SCROLL_PX_PER_UNIT

internal fun Modifier.rowScrollInput(
    state: LazyListState,
    onScrollActivity: () -> Unit = {},
): Modifier =
    pointerInput(state, onScrollActivity) {
        val pxPerUnit = ROW_SCROLL_PX_PER_UNIT.toPx()
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                if (event.type == PointerEventType.Scroll) {
                    val change = event.changes.firstOrNull { !it.isConsumed } ?: continue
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
            }
        }
    }
