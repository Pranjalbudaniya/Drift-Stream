package com.drift.stream.spike

import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FrameChecksTest {
    @Test
    fun PX1_bgraBars_redGreenBlueAreDetected() {
        val width = 12
        val height = 4
        val rowBytes = width * 4 + 16
        val bgra = ByteArray(height * rowBytes)

        for (y in 0 until height) {
            for (x in 0 until width) {
                val offset = y * rowBytes + x * 4
                when {
                    x < width / 3 -> {
                        bgra[offset] = 0
                        bgra[offset + 1] = 0
                        bgra[offset + 2] = 240.toByte()
                    }

                    x < (2 * width) / 3 -> {
                        bgra[offset] = 0
                        bgra[offset + 1] = 240.toByte()
                        bgra[offset + 2] = 0
                    }

                    else -> {
                        bgra[offset] = 240.toByte()
                        bgra[offset + 1] = 0
                        bgra[offset + 2] = 0
                    }
                }
                bgra[offset + 3] = 255.toByte()
            }
        }

        val result = classifyBars(bgra, width, height, rowBytes)
        assertTrue(result.redOk)
        assertTrue(result.greenOk)
        assertTrue(result.blueOk)
        assertTrue(result.allOk)
    }

    @Test
    fun PX2_swappedChannels_areRejected() {
        val width = 12
        val height = 4
        val rowBytes = width * 4
        val rgba = ByteArray(height * rowBytes)

        for (y in 0 until height) {
            for (x in 0 until width) {
                val offset = y * rowBytes + x * 4
                when {
                    x < width / 3 -> {
                        rgba[offset] = 240.toByte()
                        rgba[offset + 1] = 0
                        rgba[offset + 2] = 0
                    }

                    x < (2 * width) / 3 -> {
                        rgba[offset] = 0
                        rgba[offset + 1] = 240.toByte()
                        rgba[offset + 2] = 0
                    }

                    else -> {
                        rgba[offset] = 0
                        rgba[offset + 1] = 0
                        rgba[offset + 2] = 240.toByte()
                    }
                }
                rgba[offset + 3] = 255.toByte()
            }
        }

        val result = classifyBars(rgba, width, height, rowBytes)
        assertFalse(result.redOk)
        assertTrue(result.greenOk)
        assertFalse(result.blueOk)
        assertFalse(result.allOk)
    }

    @Test
    fun PX3_blackFrame_isRejected() {
        val width = 12
        val height = 4
        val rowBytes = width * 4
        val black = ByteArray(height * rowBytes)

        val result = classifyBars(black, width, height, rowBytes)
        assertFalse(result.redOk)
        assertFalse(result.greenOk)
        assertFalse(result.blueOk)
        assertFalse(result.allOk)
    }
}
