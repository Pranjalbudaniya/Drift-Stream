package com.drift.stream.presentation.poster

import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent

interface PosterFocusController {
    fun requesterFor(
        rowKey: String,
        index: Int,
    ): FocusRequester

    fun setAttached(
        rowKey: String,
        index: Int,
        isAttached: Boolean,
    )

    fun recordFocused(
        rowKey: String,
        index: Int,
    )

    fun canAcceptFocus(
        rowKey: String,
        index: Int,
    ): Boolean

    fun handleCardKeyEvent(
        rowKey: String,
        index: Int,
        event: KeyEvent,
        onActivate: () -> Unit,
        onDelete: (() -> Unit)?,
    ): Boolean
}

internal fun Modifier.cardKeyNavigation(
    controller: PosterFocusController?,
    rowKey: String,
    index: Int,
    onActivate: () -> Unit,
    onDelete: (() -> Unit)? = null,
): Modifier {
    if (controller == null) return this
    return onPreviewKeyEvent { event ->
        controller.handleCardKeyEvent(
            rowKey = rowKey,
            index = index,
            event = event,
            onActivate = onActivate,
            onDelete = onDelete,
        )
    }
}
