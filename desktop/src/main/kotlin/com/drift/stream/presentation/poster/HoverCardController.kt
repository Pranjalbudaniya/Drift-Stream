package com.drift.stream.presentation.poster

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalWindowInfo
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.presentation.theme.tokens.HOVER_CARD_DELAY_MS
import com.drift.stream.presentation.theme.tokens.HOVER_CARD_GRACE_MS
import kotlinx.coroutines.delay

@Immutable
data class PosterHoverConfig(
    val item: MetaPreview,
    val controller: HoverCardController,
    val onPlay: () -> Unit,
    val onDetails: () -> Unit,
    val onToggleWatchlist: () -> Unit,
)

@Immutable
data class HoverCardTarget(
    val cardKey: String,
    val item: MetaPreview,
)

@Stable
class HoverCardController {
    var hoveredTarget by mutableStateOf<HoverCardTarget?>(null)
        private set
    var openTarget by mutableStateOf<HoverCardTarget?>(null)
        private set
    var cardHovered by mutableStateOf(false)
        private set
    var dragInProgress by mutableStateOf(false)
        private set
    var overlayBlocked by mutableStateOf(false)
        private set

    fun onPosterEnter(target: HoverCardTarget) {
        if (dragInProgress || overlayBlocked) return
        hoveredTarget = target
    }

    fun onPosterExit(
        cardKey: String,
        disposed: Boolean = false,
    ) {
        if (hoveredTarget?.cardKey == cardKey) {
            hoveredTarget = null
        }
        if (disposed && openTarget?.cardKey == cardKey) {
            openTarget = null
            cardHovered = false
        }
    }

    fun onCardHoverChanged(hovered: Boolean) {
        cardHovered = hovered
    }

    fun setDragging(dragging: Boolean) {
        dragInProgress = dragging
        if (dragging) {
            hoveredTarget = null
            openTarget = null
            cardHovered = false
        }
    }

    fun setBlocked(blocked: Boolean) {
        overlayBlocked = blocked
        if (blocked) {
            hoveredTarget = null
            openTarget = null
            cardHovered = false
        }
    }

    fun dismiss(clearHover: Boolean = false): Boolean {
        val hadOpen = openTarget != null
        openTarget = null
        cardHovered = false
        if (clearHover) {
            hoveredTarget = null
        }
        return hadOpen
    }

    fun openIfMatched(cardKey: String) {
        val candidate = hoveredTarget ?: return
        if (!dragInProgress && !overlayBlocked && candidate.cardKey == cardKey) {
            cardHovered = false
            openTarget = candidate
        }
    }

    fun closeIfLeft(cardKey: String) {
        val current = openTarget ?: return
        if (current.cardKey == cardKey && !cardHovered && hoveredTarget?.cardKey != cardKey) {
            openTarget = null
        }
    }
}

@Composable
internal fun HoverCardEffects(
    controller: HoverCardController,
    menusOrDialogOpen: Boolean,
) {
    val windowInfo = LocalWindowInfo.current
    var wasWindowFocused by remember { mutableStateOf(windowInfo.isWindowFocused) }
    LaunchedEffect(windowInfo.isWindowFocused) {
        if (windowInfo.isWindowFocused) {
            wasWindowFocused = true
        }
    }
    val windowLostFocus = wasWindowFocused && !windowInfo.isWindowFocused

    LaunchedEffect(menusOrDialogOpen, windowLostFocus) {
        controller.setBlocked(menusOrDialogOpen || windowLostFocus)
    }

    val hoveredKey = controller.hoveredTarget?.cardKey
    LaunchedEffect(hoveredKey, controller.dragInProgress, controller.overlayBlocked) {
        val key = hoveredKey ?: return@LaunchedEffect
        if (controller.dragInProgress || controller.overlayBlocked) return@LaunchedEffect
        if (controller.openTarget?.cardKey == key) return@LaunchedEffect
        delay(HOVER_CARD_DELAY_MS)
        controller.openIfMatched(key)
    }

    val openKey = controller.openTarget?.cardKey
    val pointerInsidePosterOrCard = openKey != null && (controller.cardHovered || hoveredKey == openKey)
    LaunchedEffect(openKey, pointerInsidePosterOrCard) {
        val key = openKey ?: return@LaunchedEffect
        if (!pointerInsidePosterOrCard) {
            delay(HOVER_CARD_GRACE_MS)
            controller.closeIfLeft(key)
        }
    }
}
