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
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.min

private const val DEFAULT_CLIP_ROUTE = "/clip.mp4"
private const val HTTP_OK = 200
private const val HTTP_PARTIAL_CONTENT = 206
private const val HTTP_NOT_FOUND = 404
private const val HTTP_METHOD_NOT_ALLOWED = 405
private const val HTTP_RANGE_NOT_SATISFIABLE = 416
private const val STREAM_BUFFER_BYTES = 65_536
private const val HEAD_RESPONSE_NO_BODY = -1L

interface ByteSource : Closeable {
    val size: Long
    val contentType: String get() = "video/mp4"

    fun read(
        offset: Long,
        length: Int,
    ): ByteArray

    override fun close() = Unit
}

class FileByteSource(
    private val file: File,
    override val contentType: String = "video/mp4",
) : ByteSource {
    override val size: Long
        get() = if (file.isFile) file.length() else -1L

    override fun read(
        offset: Long,
        length: Int,
    ): ByteArray {
        if (!file.isFile || offset < 0L || length <= 0) {
            return ByteArray(0)
        }
        return RandomAccessFile(file, "r").use { raf ->
            val fileLength = raf.length()
            if (offset >= fileLength) {
                ByteArray(0)
            } else {
                val targetLength = min(length.toLong(), fileLength - offset).toInt()
                val buffer = ByteArray(targetLength)
                raf.seek(offset)
                val readBytes = raf.read(buffer, 0, targetLength)
                if (readBytes <= 0) {
                    ByteArray(0)
                } else if (readBytes == targetLength) {
                    buffer
                } else {
                    buffer.copyOf(readBytes)
                }
            }
        }
    }
}

class LocalHttpServer(
    private val source: ByteSource,
    routePath: String = DEFAULT_CLIP_ROUTE,
) : Closeable {
    constructor(clipFile: File) : this(FileByteSource(clipFile), DEFAULT_CLIP_ROUTE)

    private val normalizedPath = if (routePath.startsWith("/")) routePath else "/$routePath"
    private val rangeRequestCounter = AtomicInteger(0)
    private val executor = Executors.newCachedThreadPool()
    private val server: HttpServer =
        HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0).apply {
            executor = this@LocalHttpServer.executor
            createContext(normalizedPath) { exchange -> handleClipRequest(exchange) }
            start()
        }

    val url: String = "http://127.0.0.1:${server.address.port}$normalizedPath"
    val httpRangeRequests: Int
        get() = rangeRequestCounter.get()

    private fun handleClipRequest(exchange: HttpExchange) {
        val method = exchange.requestMethod.uppercase()
        when {
            source.size < 0L -> {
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
        rangeRequestCounter.incrementAndGet()
        val totalLength = source.size
        val rangeResult = parseRange(exchange.requestHeaders.getFirst(HTTP_RANGE_HEADER), totalLength)
        if (rangeResult is RangeResult.NotSatisfiable) {
            exchange.responseHeaders.set(HTTP_CONTENT_RANGE_HEADER, "bytes */$totalLength")
            exchange.sendResponseHeaders(HTTP_RANGE_NOT_SATISFIABLE, HEAD_RESPONSE_NO_BODY)
            exchange.close()
            return
        }

        val partial = rangeResult as? RangeResult.Partial
        val start = partial?.start ?: 0L
        val end = partial?.endInclusive ?: (totalLength - 1L).coerceAtLeast(-1L)
        val contentLength = if (end < start) 0L else (end - start) + 1L
        val statusCode = if (partial != null) HTTP_PARTIAL_CONTENT else HTTP_OK

        exchange.responseHeaders.set("Content-Type", source.contentType)
        exchange.responseHeaders.set("Accept-Ranges", "bytes")
        if (partial != null) {
            exchange.responseHeaders.set(HTTP_CONTENT_RANGE_HEADER, "bytes $start-$end/$totalLength")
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
        var offset = startOffset
        var remaining = bytesToSend
        while (remaining > 0L) {
            val readSize = min(STREAM_BUFFER_BYTES.toLong(), remaining).toInt()
            val chunk = source.read(offset, readSize)
            if (chunk.isEmpty()) break
            exchange.responseBody.write(chunk, 0, chunk.size)
            exchange.responseBody.flush()
            offset += chunk.size
            remaining -= chunk.size
        }
    }

    override fun close() {
        server.stop(0)
        executor.shutdownNow()
        source.close()
    }
}
