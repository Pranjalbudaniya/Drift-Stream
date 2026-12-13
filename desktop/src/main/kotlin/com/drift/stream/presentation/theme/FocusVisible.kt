package com.drift.stream.presentation.theme

import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput

private val MODIFIER_KEYS =
    setOf(
        Key.ShiftLeft,
        Key.ShiftRight,
        Key.CtrlLeft,
        Key.CtrlRight,
        Key.AltLeft,
        Key.AltRight,
        Key.MetaLeft,
        Key.MetaRight,
    )

@Stable
class InputModality(
    keyboardActive: Boolean = false,
) {
    var keyboardActive: Boolean by mutableStateOf(keyboardActive)
}

private val UnhostedInputModality = InputModality(keyboardActive = true)

val LocalInputModality = compositionLocalOf { UnhostedInputModality }

fun focusRingVisible(
    focused: Boolean,
    textInput: Boolean,
    keyboardActive: Boolean,
): Boolean = focused && (textInput || keyboardActive)

fun Modifier.trackInputModality(modality: InputModality): Modifier {
    if (modality === UnhostedInputModality) return this
    return onPreviewKeyEvent { keyEvent ->
        if (keyEvent.type == KeyEventType.KeyDown && keyEvent.key !in MODIFIER_KEYS) {
            modality.keyboardActive = true
        }
        false
    }.pointerInput(modality) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Press) {
                    modality.keyboardActive = false
                }
            }
        }
    }
}
