package com.drift.stream.spike

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TorrentPiecesTest {
    @Test
    fun `TP1_pieceRange_fileAtOffsetZero`() {
        val pieceLength = 16 * 1024
        val range =
            pieceRangeForBytes(
                fileOffsetInTorrent = 0L,
                pieceLength = pieceLength,
                start = 0L,
                endInclusive = (pieceLength * 2 - 1).toLong(),
            )
        assertEquals(0..1, range)
    }

    @Test
    fun `TP2_pieceRange_fileAfterUnalignedFile_crossesPieceBoundaries`() {
        val pieceLength = 16 * 1024
        val readmeBytes = 40_000L
        // 40,000 = 2 * 16,384 + 7,232, so byte 9,151 finishes piece 2 and byte 9,152 enters piece 3.
        val insidePieceTwo =
            pieceRangeForBytes(
                fileOffsetInTorrent = readmeBytes,
                pieceLength = pieceLength,
                start = 0L,
                endInclusive = 9151L,
            )
        assertEquals(2..2, insidePieceTwo)

        val crossingIntoPieceThree =
            pieceRangeForBytes(
                fileOffsetInTorrent = readmeBytes,
                pieceLength = pieceLength,
                start = 0L,
                endInclusive = 9152L,
            )
        assertEquals(2..3, crossingIntoPieceThree)
    }

    @Test
    fun `TP3_deadlinePlan_headAndTail_uniqueOrderedInRange`() {
        val first = 2
        val last = 12
        val plan =
            planDeadlines(
                filePieces = first..last,
                startPiece = 0,
                headWindow = 4,
                tailPieces = 3,
                spacingMs = 150,
            )
        assertEquals(listOf(2, 3, 4, 5, 10, 11, 12), plan.map { it.piece })
        assertEquals(listOf(150, 300, 450, 600, 750, 900, 1050), plan.map { it.deadlineMs })
        assertEquals(plan.size, plan.map { it.piece }.toSet().size)
        assertTrue(plan.all { it.piece in first..last })
        assertEquals(plan.map { it.deadlineMs }.sorted(), plan.map { it.deadlineMs })

        // When head and tail overlap near the end of the file, pieces must not duplicate.
        val overlapped =
            planDeadlines(
                filePieces = first..last,
                startPiece = 9,
                headWindow = 4,
                tailPieces = 4,
                spacingMs = 100,
            )
        assertEquals(listOf(9, 10, 11, 12), overlapped.map { it.piece })
    }
}
