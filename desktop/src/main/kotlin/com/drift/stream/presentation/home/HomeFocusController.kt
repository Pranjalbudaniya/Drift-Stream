package com.drift.stream.presentation.home

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val MAX_FOCUS_WAIT_FRAMES = 6

data class CardFocusKey(
    val rowKey: String,
    val index: Int,
)

data class FocusableRowMeta(
    val key: String,
    val itemCount: Int,
    val lazyColumnIndex: Int,
    val rowListState: LazyListState,
)

private enum class NavKeyAction {
    ACTIVATE,
    DELETE,
    LEFT,
    RIGHT,
    HOME,
    END,
    UP,
    DOWN,
    TAB,
}

@Stable
class HomeFocusController(
    private val columnState: LazyListState,
    private val scope: CoroutineScope,
    private val focusManager: FocusManager,
) {
    private val rowMetaByKey = mutableMapOf<String, FocusableRowMeta>()
    private var orderedRows: List<FocusableRowMeta> = emptyList()
    private var orderedColumnTabs: List<String> = emptyList()
    private val activeIndexByRow = mutableMapOf<String, Int>()
    private val cardRequesters = mutableMapOf<CardFocusKey, FocusRequester>()
    private val attached = mutableStateMapOf<CardFocusKey, Boolean>()
    private var scrollJob: Job? = null

    var tabEscapeRowKey by mutableStateOf<String?>(null)
        private set
    var tabEscapeKeepCol by mutableStateOf(-1)
        private set

    fun updateLayout(
        posterRows: List<FocusableRowMeta>,
        tabOrderKeys: List<String>,
    ) {
        orderedRows = posterRows
        orderedColumnTabs = tabOrderKeys
        rowMetaByKey.clear()
        for (row in posterRows) {
            rowMetaByKey[row.key] = row
        }
    }

    fun requesterFor(
        rowKey: String,
        index: Int,
    ): FocusRequester = cardRequesters.getOrPut(CardFocusKey(rowKey, index)) { FocusRequester() }

    fun setAttached(
        rowKey: String,
        index: Int,
        isAttached: Boolean,
    ) {
        val key = CardFocusKey(rowKey, index)
        if (isAttached) {
            attached[key] = true
        } else {
            attached.remove(key)
        }
    }

    fun recordFocused(
        rowKey: String,
        index: Int,
    ) {
        activeIndexByRow[rowKey] = index
    }

    fun canAcceptFocus(
        rowKey: String,
        index: Int,
    ): Boolean = tabEscapeRowKey != rowKey || index == tabEscapeKeepCol

    fun focusFirstRow(): Boolean {
        val firstKey = orderedColumnTabs.firstOrNull()
        val row = firstKey?.let { rowMetaByKey[it] } ?: return false
        val preferred = (activeIndexByRow[row.key] ?: 0).coerceIn(0, row.itemCount - 1)
        val col =
            if (attached[CardFocusKey(row.key, preferred)] == true) {
                preferred
            } else {
                row.rowListState.firstVisibleItemIndex.coerceIn(0, row.itemCount - 1)
            }
        focusCard(row.key, col)
        return true
    }

    fun handleCardKeyEvent(
        rowKey: String,
        index: Int,
        event: KeyEvent,
        onActivate: () -> Unit,
        onDelete: (() -> Unit)?,
    ): Boolean {
        val action = toNavKeyAction(event) ?: return false
        return when (action) {
            NavKeyAction.ACTIVATE -> {
                onActivate()
                true
            }

            NavKeyAction.DELETE -> {
                onDelete?.invoke()
                onDelete != null
            }

            NavKeyAction.TAB -> {
                handleTab(rowKey, index, backwards = event.isShiftPressed)
                true
            }

            else -> {
                dispatchDirectional(action, rowKey, index)
                true
            }
        }
    }

    private fun dispatchDirectional(
        action: NavKeyAction,
        rowKey: String,
        index: Int,
    ) {
        when (action) {
            NavKeyAction.LEFT -> focusCard(rowKey, index - 1)
            NavKeyAction.RIGHT -> focusCard(rowKey, index + 1)
            NavKeyAction.HOME -> focusCard(rowKey, 0)
            NavKeyAction.END -> focusCard(rowKey, (rowMetaByKey[rowKey]?.itemCount ?: 1) - 1)
            NavKeyAction.UP -> moveVertical(rowKey, index, delta = -1)
            NavKeyAction.DOWN -> moveVertical(rowKey, index, delta = 1)
            else -> Unit
        }
    }

    private fun moveVertical(
        currentRowKey: String,
        currentIndex: Int,
        delta: Int,
    ) {
        val currentIdx = orderedRows.indexOfFirst { it.key == currentRowKey }
        val targetRow = orderedRows.getOrNull(currentIdx + delta)
        if (currentIdx != -1 && targetRow != null && targetRow.itemCount > 0) {
            focusCard(targetRow.key, currentIndex.coerceIn(0, targetRow.itemCount - 1))
        }
    }

    private fun handleTab(
        rowKey: String,
        col: Int,
        backwards: Boolean,
    ) {
        val step = if (backwards) -1 else 1
        val posInTabs = orderedColumnTabs.indexOf(rowKey)
        val adjacentKey = if (posInTabs != -1) orderedColumnTabs.getOrNull(posInTabs + step) else null
        if (adjacentKey != null && adjacentKey in rowMetaByKey) {
            focusCard(adjacentKey, activeIndexByRow[adjacentKey] ?: 0)
            return
        }
        tabEscapeRowKey = rowKey
        tabEscapeKeepCol = col
        try {
            focusManager.moveFocus(if (backwards) FocusDirection.Previous else FocusDirection.Next)
        } finally {
            tabEscapeRowKey = null
            tabEscapeKeepCol = -1
        }
    }

    private fun focusCard(
        rowKey: String,
        targetIndex: Int,
    ) {
        val row = rowMetaByKey[rowKey]?.takeIf { it.itemCount > 0 } ?: return
        val col = targetIndex.coerceIn(0, row.itemCount - 1)
        activeIndexByRow[rowKey] = col

        val cardKey = CardFocusKey(rowKey, col)
        val requester = requesterFor(rowKey, col)
        val readyInView =
            attached[cardKey] == true &&
                isItemFullyVisible(columnState, row.lazyColumnIndex) &&
                isItemFullyVisible(row.rowListState, col)
        if (readyInView) {
            requester.requestFocus()
            return
        }
        scrollJob?.cancel()
        scrollJob =
            scope.launch {
                if (!isItemFullyVisible(columnState, row.lazyColumnIndex)) {
                    columnState.scrollToItem(row.lazyColumnIndex)
                }
                if (!isItemFullyVisible(row.rowListState, col)) {
                    row.rowListState.scrollToItem(col)
                }
                repeat(MAX_FOCUS_WAIT_FRAMES) {
                    withFrameNanos { }
                    if (attached[cardKey] == true) {
                        requester.requestFocus()
                        return@launch
                    }
                }
            }
    }
}

internal fun KeyEvent.hasShortcutModifiers(): Boolean = isCtrlPressed || isAltPressed || isMetaPressed

private fun toNavKeyAction(event: KeyEvent): NavKeyAction? {
    if (event.type != KeyEventType.KeyDown || event.hasShortcutModifiers()) {
        return null
    }
    return KEY_ACTION_MAP[event.key]
}

private val KEY_ACTION_MAP: Map<Key, NavKeyAction> =
    mapOf(
        Key.Enter to NavKeyAction.ACTIVATE,
        Key.NumPadEnter to NavKeyAction.ACTIVATE,
        Key.Spacebar to NavKeyAction.ACTIVATE,
        Key.Delete to NavKeyAction.DELETE,
        Key.DirectionLeft to NavKeyAction.LEFT,
        Key.DirectionRight to NavKeyAction.RIGHT,
        Key.MoveHome to NavKeyAction.HOME,
        Key.MoveEnd to NavKeyAction.END,
        Key.DirectionUp to NavKeyAction.UP,
        Key.DirectionDown to NavKeyAction.DOWN,
        Key.Tab to NavKeyAction.TAB,
    )

private fun isItemFullyVisible(
    listState: LazyListState,
    index: Int,
): Boolean {
    val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return false
    val start = listState.layoutInfo.viewportStartOffset
    val end = listState.layoutInfo.viewportEndOffset
    return info.offset >= start && (info.offset + info.size) <= end
}

internal fun Modifier.cardKeyNavigation(
    controller: HomeFocusController?,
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
