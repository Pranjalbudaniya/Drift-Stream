package com.drift.stream.presentation.home

import androidx.compose.ui.input.key.KeyEvent
import com.drift.stream.presentation.poster.FocusableRowMeta
import com.drift.stream.presentation.poster.PosterRowFocusController
import com.drift.stream.presentation.poster.hasShortcutModifiers as posterHasShortcutModifiers

internal typealias HomeFocusController = PosterRowFocusController
internal typealias HomeFocusableRowMeta = FocusableRowMeta

internal fun KeyEvent.hasShortcutModifiers(): Boolean = posterHasShortcutModifiers()
