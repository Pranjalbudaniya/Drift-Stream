package com.drift.stream.spike

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import kotlin.math.min

private const val HTTP_OK = 200
private const val HTTP_PARTIAL_CONTENT = 206
private const val HTTP_NOT_FOUND = 404
private const val HTTP_METHOD_NOT_ALLOWED = 405
private const val HTTP_RANGE_NOT_SATISFIABLE = 416
private const val STREAM_BUFFER_BYTES = 65_536
private const val HEAD_RESPONSE_NO_BODY = -1L

class LocalHttpServer(
    private val clipFile: File,
) : Closeable {
    private val executor = Executors.newCachedThreadPool()
    private val server: HttpServer =
        HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0).apply {
            executor = this@LocalHttpServer.executor
            createContext("/clip.mp4") { exchange -> handleClipRequest(exchange) }
            start()
        }

    val url: String = "http://127.0.0.1:${server.address.port}/clip.mp4"

    private fun handleClipRequest(exchange: HttpExchange) {
        val method = exchange.requestMethod.uppercase()
        when {
            !clipFile.isFile -> {
                exchange.sendResponseHeaders(HTTP_NOT_FOUND, HEAD_RESPONSE_NO_BODY)
                exchange.close()
            }

            method != "GET" && method != "HEAD" -> {
                exchange.sendResponseHeaders(HTTP_METHOD_NOT_ALLOWED, HEAD_RESPONSE_NO_BODY)
                exchange.close()
            }

            else -> {
                serveClipContent(exchange, method)
            }
        }
    }

    private fun serveClipContent(
        exchange: HttpExchange,
        method: String,
    ) {
        val totalLength = clipFile.length()
        val rangeHeader = exchange.requestHeaders.getFirst("Range")
        val byteRange = parseByteRange(rangeHeader, totalLength)
        if (rangeHeader != null && byteRange == null) {
            exchange.responseHeaders.set("Content-Range", "bytes */$totalLength")
            exchange.sendResponseHeaders(HTTP_RANGE_NOT_SATISFIABLE, HEAD_RESPONSE_NO_BODY)
            exchange.close()
            return
        }

        val start = byteRange?.first ?: 0L
        val end = byteRange?.last ?: (totalLength - 1L)
        val contentLength = (end - start) + 1L
        val statusCode = if (byteRange != null) HTTP_PARTIAL_CONTENT else HTTP_OK

        exchange.responseHeaders.set("Content-Type", "video/mp4")
        exchange.responseHeaders.set("Accept-Ranges", "bytes")
        if (byteRange != null) {
            exchange.responseHeaders.set("Content-Range", "bytes $start-$end/$totalLength")
        }

        try {
            if (method == "HEAD") {
                exchange.responseHeaders.set("Content-Length", contentLength.toString())
                exchange.sendResponseHeaders(statusCode, HEAD_RESPONSE_NO_BODY)
            } else {
                exchange.sendResponseHeaders(statusCode, contentLength)
                streamRangeToResponse(exchange, start, contentLength)
            }
        } catch (_: IOException) {
            // Clients like libVLC intentionally close open HTTP connections when seeking.
        } finally {
            exchange.close()
        }
    }

    private fun streamRangeToResponse(
        exchange: HttpExchange,
        startOffset: Long,
        bytesToSend: Long,
    ) {
        RandomAccessFile(clipFile, "r").use { raf ->
            raf.seek(startOffset)
            val buffer = ByteArray(STREAM_BUFFER_BYTES)
            var remaining = bytesToSend
            while (remaining > 0L) {
                val readSize = min(buffer.size.toLong(), remaining).toInt()
                val bytesRead = raf.read(buffer, 0, readSize)
                if (bytesRead <= 0) break
                exchange.responseBody.write(buffer, 0, bytesRead)
                remaining -= bytesRead
            }
        }
    }

    override fun close() {
        server.stop(0)
        executor.shutdownNow()
    }
}

private fun parseByteRange(
    header: String?,
    totalLength: Long,
): LongRange? {
    val trimmed = header?.trim()
    val spec =
        if (trimmed != null && trimmed.startsWith("bytes=") && totalLength > 0L) {
            trimmed.removePrefix("bytes=").substringBefore(',').trim()
        } else {
            null
        }
    val dashIndex = spec?.indexOf('-') ?: -1
    return if (spec != null && dashIndex >= 0) {
        val startPart = spec.substring(0, dashIndex).trim()
        val endPart = spec.substring(dashIndex + 1).trim()
        computeValidRange(startPart, endPart, totalLength)
    } else {
        null
    }
}

private fun toClosedRange(
    start: Long?,
    end: Long?,
    totalLength: Long,
): LongRange? =
    when {
        start == null || end == null -> null
        start !in 0L until totalLength -> null
        start > end -> null
        else -> start..min(end, totalLength - 1L)
    }

private fun computeValidRange(
    startPart: String,
    endPart: String,
    totalLength: Long,
): LongRange? =
    if (startPart.isEmpty()) {
        val suffix = endPart.toLongOrNull()
        if (suffix != null && suffix > 0L) {
            val start = (totalLength - suffix).coerceAtLeast(0L)
            start until totalLength
        } else {
            null
        }
    } else {
        val start = startPart.toLongOrNull()
        val end = if (endPart.isEmpty()) totalLength - 1L else endPart.toLongOrNull()
        toClosedRange(start, end, totalLength)
    }
