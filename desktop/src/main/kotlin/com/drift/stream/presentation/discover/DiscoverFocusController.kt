package com.drift.stream.presentation.discover

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.drift.stream.presentation.home.hasShortcutModifiers
import com.drift.stream.presentation.poster.PosterFocusController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal const val DISCOVER_GRID_ROW_KEY = "discover_grid"
private const val MAX_GRID_FOCUS_WAIT_FRAMES = 6

@Stable
class DiscoverFocusController(
    private val gridState: LazyGridState,
    private val scope: CoroutineScope,
    private val focusManager: FocusManager,
) : PosterFocusController {
    private var itemCount = 0
    private var columns = 1
    private var visibleRows = 1
    private var activeIndex = 0
    private val requesters = mutableMapOf<Int, FocusRequester>()
    private val attached = mutableStateMapOf<Int, Boolean>()
    private var scrollJob: Job? = null

    var tabEscapeKeepIndex by mutableIntStateOf(-1)
        private set

    fun updateLayout(
        itemCount: Int,
        columns: Int,
        visibleRows: Int,
    ) {
        this.itemCount = itemCount.coerceAtLeast(0)
        this.columns = columns.coerceAtLeast(1)
        this.visibleRows = visibleRows.coerceAtLeast(1)
    }

    override fun requesterFor(
        rowKey: String,
        index: Int,
    ): FocusRequester = requesters.getOrPut(index) { FocusRequester() }

    override fun setAttached(
        rowKey: String,
        index: Int,
        isAttached: Boolean,
    ) {
        if (isAttached) {
            attached[index] = true
        } else {
            attached.remove(index)
        }
    }

    override fun recordFocused(
        rowKey: String,
        index: Int,
    ) {
        activeIndex = index
    }

    override fun canAcceptFocus(
        rowKey: String,
        index: Int,
    ): Boolean = tabEscapeKeepIndex == -1 || index == tabEscapeKeepIndex

    override fun handleCardKeyEvent(
        rowKey: String,
        index: Int,
        event: KeyEvent,
        onActivate: () -> Unit,
        onDelete: (() -> Unit)?,
    ): Boolean {
        if (event.type != KeyEventType.KeyDown || event.hasShortcutModifiers()) {
            return false
        }
        return when (event.key) {
            Key.Enter, Key.NumPadEnter, Key.Spacebar -> {
                onActivate()
                true
            }

            Key.Tab -> {
                handleTab(index, backwards = event.isShiftPressed)
                true
            }

            else -> {
                handleNavigationKey(event.key, index)
            }
        }
    }

    private fun handleNavigationKey(
        key: Key,
        index: Int,
    ): Boolean =
        when (key) {
            Key.DirectionLeft -> {
                focusItem(index - 1)
                true
            }

            Key.DirectionRight -> {
                focusItem(index + 1)
                true
            }

            Key.MoveHome -> {
                focusItem(0)
                true
            }

            Key.MoveEnd -> {
                focusItem(itemCount - 1)
                true
            }

            Key.DirectionUp -> {
                val target = index - columns
                if (target >= 0) {
                    focusItem(target)
                }
                true
            }

            Key.DirectionDown -> {
                val nextRowStart = ((index / columns) + 1) * columns
                if (nextRowStart < itemCount) {
                    focusItem((index + columns).coerceAtMost(itemCount - 1))
                }
                true
            }

            Key.PageUp -> {
                focusItem(index - visibleRows * columns)
                true
            }

            Key.PageDown -> {
                focusItem(index + visibleRows * columns)
                true
            }

            else -> {
                false
            }
        }

    private fun handleTab(
        index: Int,
        backwards: Boolean,
    ) {
        tabEscapeKeepIndex = index
        try {
            focusManager.moveFocus(if (backwards) FocusDirection.Previous else FocusDirection.Next)
        } finally {
            tabEscapeKeepIndex = -1
        }
    }

    private fun focusItem(targetIndex: Int) {
        if (itemCount <= 0) return
        val target = targetIndex.coerceIn(0, itemCount - 1)
        activeIndex = target
        val requester = requesterFor(DISCOVER_GRID_ROW_KEY, target)
        if (attached[target] == true && isGridItemVisible(gridState, target)) {
            requester.requestFocus()
            return
        }
        scrollJob?.cancel()
        scrollJob =
            scope.launch {
                gridState.scrollToItem(target)
                repeat(MAX_GRID_FOCUS_WAIT_FRAMES) {
                    withFrameNanos { }
                    if (attached[target] == true) {
                        requester.requestFocus()
                        return@launch
                    }
                }
            }
    }
}

internal fun calculateGridColumnCount(
    viewportWidthPx: Int,
    horizontalPaddingPx: Int,
    minCardWidthPx: Int,
    spacingPx: Int,
): Int {
    val available = (viewportWidthPx - horizontalPaddingPx).coerceAtLeast(0)
    val cellPitch = (minCardWidthPx + spacingPx).coerceAtLeast(1)
    return maxOf((available + spacingPx) / cellPitch, 1)
}

internal fun countVisibleGridRows(
    gridState: LazyGridState,
    itemCount: Int,
): Int {
    val visibleRows =
        gridState.layoutInfo.visibleItemsInfo
            .asSequence()
            .filter { it.index < itemCount && it.row >= 0 }
            .map { it.row }
            .distinct()
            .count()
    return visibleRows.coerceAtLeast(1)
}

private fun isGridItemVisible(
    gridState: LazyGridState,
    index: Int,
): Boolean {
    val info = gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return false
    val start = gridState.layoutInfo.viewportStartOffset
    val end = gridState.layoutInfo.viewportEndOffset
    return info.offset.y >= start && (info.offset.y + info.size.height) <= end
}
