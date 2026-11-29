package com.drift.stream.spike

const val DEFAULT_HEAD_WINDOW_PIECES = 12
const val DEFAULT_TAIL_PIECES = 4
const val DEFAULT_DEADLINE_SPACING_MS = 200

data class PieceDeadline(
    val piece: Int,
    val deadlineMs: Int,
)

/**
 * Ported from `piecesForRange` in Android `domain/usecase/StreamWindow.kt`, adapted to
 * inclusive byte bounds. Returns [IntRange.EMPTY] when inputs describe an invalid range.
 */
fun pieceRangeForBytes(
    fileOffsetInTorrent: Long,
    pieceLength: Int,
    start: Long,
    endInclusive: Long,
): IntRange {
    val validInputs =
        pieceLength > 0 &&
            fileOffsetInTorrent >= 0L &&
            start >= 0L &&
            endInclusive >= start
    return if (!validInputs) {
        IntRange.EMPTY
    } else {
        val absoluteStart = fileOffsetInTorrent + start
        val absoluteEnd = fileOffsetInTorrent + endInclusive
        val firstPiece = (absoluteStart / pieceLength).toInt()
        val lastPiece = (absoluteEnd / pieceLength).toInt()
        firstPiece..lastPiece
    }
}

/**
 * Combines Android `TargetPieces.kt` (`targetPieces` head + tail priority without duplicates)
 * and `StreamWindow.kt` (`deadlineMsFor` 1-based monotonic deadlines).
 */
fun planDeadlines(
    filePieces: IntRange,
    startPiece: Int,
    headWindow: Int = DEFAULT_HEAD_WINDOW_PIECES,
    tailPieces: Int = DEFAULT_TAIL_PIECES,
    spacingMs: Int = DEFAULT_DEADLINE_SPACING_MS,
): List<PieceDeadline> {
    val firstPiece = filePieces.first
    val lastPiece = filePieces.last
    if (filePieces.isEmpty() || firstPiece < 0) {
        return emptyList()
    }
    val clampedStart = startPiece.coerceIn(firstPiece, lastPiece)
    val orderedPieces = LinkedHashSet<Int>()
    if (headWindow > 0) {
        val headEnd = minOf(lastPiece.toLong(), clampedStart.toLong() + headWindow.toLong() - 1L).toInt()
        for (piece in clampedStart..headEnd) {
            orderedPieces.add(piece)
        }
    }
    if (tailPieces > 0) {
        val tailStart = maxOf(firstPiece.toLong(), lastPiece.toLong() - tailPieces.toLong() + 1L).toInt()
        for (piece in tailStart..lastPiece) {
            orderedPieces.add(piece)
        }
    }
    val stepMs = spacingMs.coerceAtLeast(1).toLong()
    return orderedPieces.mapIndexed { index, piece ->
        PieceDeadline(piece = piece, deadlineMs = positiveDeadlineMs(index, stepMs))
    }
}

private fun positiveDeadlineMs(
    index: Int,
    stepMs: Long,
): Int {
    val maxInt = Int.MAX_VALUE.toLong()
    val position = index.toLong() + 1L
    val product = if (position > maxInt / stepMs) maxInt else position * stepMs
    return product.coerceIn(1L, maxInt).toInt()
}
