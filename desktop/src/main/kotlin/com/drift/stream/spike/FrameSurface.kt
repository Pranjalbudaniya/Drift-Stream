package com.drift.stream.spike

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.embedded.videosurface.CallbackVideoSurface
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormat
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormatCallbackAdapter
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.RenderCallback
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.format.RV32BufferFormat
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.swing.SwingUtilities

private const val DOMINANT_CHANNEL_MIN = 150
private const val OTHER_CHANNEL_MAX = 100
private const val BYTES_PER_PIXEL = 4
private const val BYTE_MASK = 0xFF
private const val LEFT_THIRD_DIVISOR = 6
private const val MIDDLE_DIVISOR = 2
private const val RIGHT_THIRD_NUMERATOR = 5
private const val NANOS_PER_MS = 1_000_000.0
private const val SHIFT_RED = 16
private const val SHIFT_GREEN = 8

data class BarsResult(
    val redOk: Boolean,
    val greenOk: Boolean,
    val blueOk: Boolean,
) {
    val allOk: Boolean get() = redOk && greenOk && blueOk
}

data class FrameSurfaceStats(
    val deliveredFrames: Int,
    val mainWindowDraws: Int,
    val miniWindowDraws: Int,
    val barsOk: Boolean,
    val firstFrameMs: Long,
    val copyDurationsMs: List<Double>,
    val deliveryTimestampsMs: List<Long>,
)

fun classifyBars(
    bgra: ByteArray,
    width: Int,
    height: Int,
    rowBytes: Int,
): BarsResult {
    val row = height / MIDDLE_DIVISOR
    val leftX = width / LEFT_THIRD_DIVISOR
    val midX = width / MIDDLE_DIVISOR
    val rightX = (width * RIGHT_THIRD_NUMERATOR) / LEFT_THIRD_DIVISOR
    val neededBytes = row * rowBytes + (rightX + 1) * BYTES_PER_PIXEL
    val validDims = width > 0 && height > 0 && rowBytes >= width * BYTES_PER_PIXEL
    return if (!validDims || bgra.size < neededBytes) {
        BarsResult(redOk = false, greenOk = false, blueOk = false)
    } else {
        classifySampledPixels(
            left = bgraPixelAt(bgra, row, leftX, rowBytes),
            mid = bgraPixelAt(bgra, row, midX, rowBytes),
            right = bgraPixelAt(bgra, row, rightX, rowBytes),
        )
    }
}

fun classifyImageBitmapBars(bitmap: ImageBitmap): BarsResult {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) {
        return BarsResult(redOk = false, greenOk = false, blueOk = false)
    }
    val pixels = IntArray(width * height)
    bitmap.readPixels(buffer = pixels, startX = 0, startY = 0, width = width, height = height)
    val row = height / MIDDLE_DIVISOR
    val leftX = width / LEFT_THIRD_DIVISOR
    val midX = width / MIDDLE_DIVISOR
    val rightX = (width * RIGHT_THIRD_NUMERATOR) / LEFT_THIRD_DIVISOR
    return classifySampledPixels(
        left = argbPixelAt(pixels[row * width + leftX]),
        mid = argbPixelAt(pixels[row * width + midX]),
        right = argbPixelAt(pixels[row * width + rightX]),
    )
}

private fun classifySampledPixels(
    left: Triple<Int, Int, Int>,
    mid: Triple<Int, Int, Int>,
    right: Triple<Int, Int, Int>,
): BarsResult =
    BarsResult(
        redOk = left.let { (r, g, b) -> r >= DOMINANT_CHANNEL_MIN && g <= OTHER_CHANNEL_MAX && b <= OTHER_CHANNEL_MAX },
        greenOk =
            mid.let { (r, g, b) ->
                g >= DOMINANT_CHANNEL_MIN && r <= OTHER_CHANNEL_MAX && b <= OTHER_CHANNEL_MAX
            },
        blueOk =
            right.let { (r, g, b) ->
                b >= DOMINANT_CHANNEL_MIN && r <= OTHER_CHANNEL_MAX && g <= OTHER_CHANNEL_MAX
            },
    )

private fun argbPixelAt(argb: Int): Triple<Int, Int, Int> =
    Triple(
        (argb ushr SHIFT_RED) and BYTE_MASK,
        (argb ushr SHIFT_GREEN) and BYTE_MASK,
        argb and BYTE_MASK,
    )

private fun bgraPixelAt(
    bgra: ByteArray,
    row: Int,
    x: Int,
    rowBytes: Int,
): Triple<Int, Int, Int> {
    val offset = row * rowBytes + x * BYTES_PER_PIXEL
    val b = bgra[offset].toInt() and BYTE_MASK
    val g = bgra[offset + 1].toInt() and BYTE_MASK
    val r = bgra[offset + 2].toInt() and BYTE_MASK
    return Triple(r, g, b)
}

class FrameSurface(
    private val enableComposeBitmap: Boolean = true,
) {
    private val _imageBitmap = mutableStateOf<ImageBitmap?>(null)
    val imageBitmap: State<ImageBitmap?> = _imageBitmap

    private val deliveredFramesCounter = AtomicInteger(0)
    private val mainWindowDrawsCounter = AtomicInteger(0)
    private val miniWindowDrawsCounter = AtomicInteger(0)
    private val playStartNanos = AtomicLong(0L)
    private val firstFrameNanos = AtomicLong(0L)
    private val lastBarsOk = AtomicBoolean(false)

    private val timestampsLock = Any()
    private val deliveryTimestampsMs = ArrayList<Long>(INITIAL_METRICS_CAPACITY)
    private val copyDurationsMs = ArrayList<Double>(INITIAL_METRICS_CAPACITY)

    private var frameStaging: ByteArray = ByteArray(0)
    private var edtUploadBuffer: ByteArray = ByteArray(0)
    private val pendingBytesRef = AtomicReference<PendingFrame?>(null)
    private val edtPublishScheduled = AtomicBoolean(false)
    private var skiaBitmap: Bitmap? = null
    private var skiaWidth: Int = 0
    private var skiaHeight: Int = 0

    val deliveredCount: Int
        get() = deliveredFramesCounter.get()

    val mainDrawsCount: Int
        get() = mainWindowDrawsCounter.get()

    val miniDrawsCount: Int
        get() = miniWindowDrawsCounter.get()

    private val bufferFormatCallback =
        object : BufferFormatCallbackAdapter() {
            override fun getBufferFormat(
                sourceWidth: Int,
                sourceHeight: Int,
            ): BufferFormat = RV32BufferFormat(sourceWidth, sourceHeight)
        }

    private val renderCallback =
        object : RenderCallback {
            override fun lock(mediaPlayer: MediaPlayer) = Unit

            override fun display(
                mediaPlayer: MediaPlayer,
                nativeBuffers: Array<ByteBuffer>,
                bufferFormat: BufferFormat,
                displayWidth: Int,
                displayHeight: Int,
            ) {
                onNativeFrame(nativeBuffers[0], bufferFormat, displayWidth, displayHeight)
            }

            override fun unlock(mediaPlayer: MediaPlayer) = Unit
        }

    fun createVideoSurface(factory: MediaPlayerFactory): CallbackVideoSurface =
        factory.videoSurfaces().newVideoSurface(bufferFormatCallback, renderCallback, true)

    fun markPlayStarted() {
        playStartNanos.compareAndSet(0L, System.nanoTime())
    }

    fun recordMainWindowDraw() {
        mainWindowDrawsCounter.incrementAndGet()
    }

    fun recordMiniWindowDraw() {
        miniWindowDrawsCounter.incrementAndGet()
    }

    fun snapshotStats(): FrameSurfaceStats {
        val start = playStartNanos.get()
        val first = firstFrameNanos.get()
        val firstMs =
            if (start == 0L || first == 0L) {
                -1L
            } else {
                ((first - start) / NANOS_PER_MS).toLong().coerceAtLeast(0L)
            }
        val (copies, timestamps) =
            synchronized(timestampsLock) {
                copyDurationsMs.toList() to deliveryTimestampsMs.toList()
            }
        return FrameSurfaceStats(
            deliveredFrames = deliveredFramesCounter.get(),
            mainWindowDraws = mainWindowDrawsCounter.get(),
            miniWindowDraws = miniWindowDrawsCounter.get(),
            barsOk = lastBarsOk.get(),
            firstFrameMs = firstMs,
            copyDurationsMs = copies,
            deliveryTimestampsMs = timestamps,
        )
    }

    private fun onNativeFrame(
        nativeBuffer: ByteBuffer,
        bufferFormat: BufferFormat,
        width: Int,
        height: Int,
    ) {
        if (width <= 0 || height <= 0) return
        val nowNs = System.nanoTime()
        firstFrameNanos.compareAndSet(0L, nowNs)
        val copyStartNs = System.nanoTime()
        val rowBytes = width * BYTES_PER_PIXEL
        val totalBytes = rowBytes * height
        if (frameStaging.size != totalBytes) {
            frameStaging = ByteArray(totalBytes)
        }
        val pitch = bufferFormat.pitches.firstOrNull() ?: rowBytes
        nativeBuffer.rewind()
        if (pitch == rowBytes) {
            nativeBuffer.get(frameStaging, 0, totalBytes)
        } else {
            for (row in 0 until height) {
                nativeBuffer.position(row * pitch)
                nativeBuffer.get(frameStaging, row * rowBytes, rowBytes)
            }
        }
        lastBarsOk.set(classifyBars(frameStaging, width, height, rowBytes).allOk)

        if (enableComposeBitmap) {
            if (edtUploadBuffer.size != totalBytes) {
                edtUploadBuffer = ByteArray(totalBytes)
            }
            System.arraycopy(frameStaging, 0, edtUploadBuffer, 0, totalBytes)
            pendingBytesRef.set(PendingFrame(edtUploadBuffer, width, height, rowBytes))
            scheduleEdtPublish()
        }
        val copyMs = (System.nanoTime() - copyStartNs) / NANOS_PER_MS
        val arrivalMs = (nowNs / NANOS_PER_MS).toLong()
        synchronized(timestampsLock) {
            deliveryTimestampsMs.add(arrivalMs)
            copyDurationsMs.add(copyMs)
        }
        deliveredFramesCounter.incrementAndGet()
    }

    private fun scheduleEdtPublish() {
        if (edtPublishScheduled.compareAndSet(false, true)) {
            SwingUtilities.invokeLater {
                edtPublishScheduled.set(false)
                val frame = pendingBytesRef.getAndSet(null) ?: return@invokeLater
                publishFrameOnEdt(frame)
            }
        }
    }

    private fun publishFrameOnEdt(frame: PendingFrame) {
        val bitmap =
            skiaBitmap?.takeIf { skiaWidth == frame.width && skiaHeight == frame.height }
                ?: Bitmap().also {
                    skiaBitmap?.close()
                    skiaBitmap = it
                    skiaWidth = frame.width
                    skiaHeight = frame.height
                }
        val info = ImageInfo(frame.width, frame.height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
        bitmap.installPixels(info, frame.bytes, frame.rowBytes)
        _imageBitmap.value = bitmap.asComposeImageBitmap()
    }

    private class PendingFrame(
        val bytes: ByteArray,
        val width: Int,
        val height: Int,
        val rowBytes: Int,
    )

    companion object {
        private const val INITIAL_METRICS_CAPACITY = 512
    }
}
