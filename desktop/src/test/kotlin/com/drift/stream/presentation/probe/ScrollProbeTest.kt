package com.drift.stream.presentation.probe

import org.junit.Assert.assertTrue
import org.junit.Test

class ScrollProbeTest {
    @Test
    fun SP1_scrollLines_formatVerticalAndHorizontalEvents() {
        val vertical =
            formatScrollLine(
                elapsedMs = 12L,
                dx = 0f,
                dy = 1f,
                modifiers = ScrollModifiers(),
            )
        assertTrue(vertical.contains("t=12"))
        assertTrue(vertical.contains("compose scroll"))
        assertTrue(vertical.contains("dx=0.0"))
        assertTrue(vertical.contains("dy=1.0"))
        assertTrue(vertical.contains("shift=false"))
        assertTrue(vertical.contains("ctrl=false"))
        assertTrue(vertical.contains("alt=false"))

        val horizontal =
            formatScrollLine(
                elapsedMs = 45L,
                dx = -2.5f,
                dy = 0f,
                modifiers = ScrollModifiers(shift = true, ctrl = false, alt = true),
            )
        assertTrue(horizontal.contains("t=45"))
        assertTrue(horizontal.contains("compose scroll"))
        assertTrue(horizontal.contains("dx=-2.5"))
        assertTrue(horizontal.contains("dy=0.0"))
        assertTrue(horizontal.contains("shift=true"))
        assertTrue(horizontal.contains("ctrl=false"))
        assertTrue(horizontal.contains("alt=true"))

        val awtWheel =
            formatAwtWheelLine(
                elapsedMs = 7L,
                data =
                    AwtWheelData(
                        wheelRotation = -1,
                        preciseWheelRotation = -0.25,
                        scrollAmount = 3,
                        scrollType = 0,
                        shift = true,
                    ),
            )
        assertTrue(awtWheel.contains("t=7"))
        assertTrue(awtWheel.contains("awt wheel"))
        assertTrue(awtWheel.contains("rot=-1"))
        assertTrue(awtWheel.contains("precise=-0.25"))
        assertTrue(awtWheel.contains("amount=3"))
        assertTrue(awtWheel.contains("type=0"))
        assertTrue(awtWheel.contains("shift=true"))
    }

    @Test
    fun SP2_probeHeader_alwaysContainsRequiredKeys() {
        val populated =
            formatProbeHeader(
                ProbeEnvironmentInfo(
                    osName = "Linux",
                    osVersion = "6.8",
                    javaVersion = "21.0.5",
                    javaVendor = "Adoptium",
                    javaVmName = "OpenJDK 64-Bit Server VM",
                    toolkitClass = "sun.awt.X11.XToolkit",
                    xdgSessionType = "wayland",
                    waylandDisplay = "wayland-1",
                    display = ":1",
                    gdkBackend = "x11",
                ),
            )
        val blank =
            formatProbeHeader(
                ProbeEnvironmentInfo(
                    osName = "",
                    osVersion = "",
                    javaVersion = "",
                    javaVendor = "",
                    javaVmName = "",
                    toolkitClass = "",
                    xdgSessionType = null,
                    waylandDisplay = null,
                    display = null,
                    gdkBackend = null,
                ),
            )
        listOf(populated, blank).forEach { header ->
            assertTrue("Expected toolkit key in:\n$header", header.contains("toolkit="))
            assertTrue("Expected session key in:\n$header", header.contains("session="))
            assertTrue("Expected java key in:\n$header", header.contains("java="))
        }
    }
}
