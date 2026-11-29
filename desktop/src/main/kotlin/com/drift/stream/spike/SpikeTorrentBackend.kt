package com.drift.stream.spike

import com.frostwire.jlibtorrent.Address
import com.frostwire.jlibtorrent.AlertListener
import com.frostwire.jlibtorrent.Entry
import com.frostwire.jlibtorrent.LibTorrent
import com.frostwire.jlibtorrent.Priority
import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.SessionParams
import com.frostwire.jlibtorrent.SettingsPack
import com.frostwire.jlibtorrent.Sha1Hash
import com.frostwire.jlibtorrent.TcpEndpoint
import com.frostwire.jlibtorrent.TorrentBuilder
import com.frostwire.jlibtorrent.TorrentFlags
import com.frostwire.jlibtorrent.TorrentHandle
import com.frostwire.jlibtorrent.TorrentInfo
import com.frostwire.jlibtorrent.alerts.Alert
import com.frostwire.jlibtorrent.alerts.AlertType
import com.frostwire.jlibtorrent.alerts.ListenSucceededAlert
import com.frostwire.jlibtorrent.swig.create_torrent
import com.frostwire.jlibtorrent.swig.error_code
import com.frostwire.jlibtorrent.swig.file_storage
import com.frostwire.jlibtorrent.swig.ip_filter
import com.frostwire.jlibtorrent.swig.libtorrent
import com.frostwire.jlibtorrent.swig.set_piece_hashes_listener
import com.frostwire.jlibtorrent.swig.settings_pack
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.file.Files
import java.util.Random
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.min

const val SPIKE_PIECE_LENGTH_BYTES = 16 * 1024
const val README_DUMMY_BYTES = 40_000
const val DEFAULT_UPLOAD_LIMIT_BYTES_PER_SEC = 20_000
const val TORRENT_STALL_TIMEOUT_MS = 30_000L

private const val LOOPBACK_INTERFACE = "127.0.0.1:0"
private const val LOOPBACK_HOST = "127.0.0.1"
private const val PAYLOAD_DIR_NAME = "payload"
private const val README_FILE_NAME = "readme.bin"
private const val CLIP_FILE_NAME = "stream.mp4"
private const val CLIP_EXTENSION = ".mp4"
private const val DUMMY_SEED = 42L
private const val METADATA_TIMEOUT_MS = 5_000L
private const val COMPLETE_TIMEOUT_MS = 60_000L
private const val LISTEN_TIMEOUT_SECONDS = 10L
private const val POLL_INTERVAL_MS = 50L
private const val PEER_CONNECT_RETRY_MS = 250L
private const val NANOS_PER_MS = 1_000_000L
private const val MIN_VALID_PORT = 1024
private const val PIECE_WAIT_READY_POLL_MS = 100L
private const val TICK_INTERVAL_MS = 100
private const val SEND_BUFFER_WATERMARK_BYTES = 8192
private const val GLOBAL_PEER_CLASS_MASK = 1L
private const val IPV4_MIN = "0.0.0.0"
private const val IPV4_MAX = "255.255.255.255"

data class TorrentLibraryInfo(
    val jlibtorrentVersion: String,
    val libtorrentVersion: String,
    val nativeLoadMs: Long,
)

data class TorrentVariantConfig(
    val clipFile: File,
    val uploadLimitBytesPerSec: Int = DEFAULT_UPLOAD_LIMIT_BYTES_PER_SEC,
    val headWindowPieces: Int = DEFAULT_HEAD_WINDOW_PIECES,
    val tailPieces: Int = DEFAULT_TAIL_PIECES,
    val deadlineSpacingMs: Int = DEFAULT_DEADLINE_SPACING_MS,
)

data class TorrentStartupMetrics(
    val metadataMs: Long,
    val peersConnected: Int,
    val pieceLength: Int,
    val pieceCount: Int,
    val magnetMetadataOk: Boolean,
)

data class TorrentShutdownMetrics(
    val stopMs: Long,
    val cleanupOk: Boolean,
)

object SpikeTorrentBackend {
    @Volatile
    private var cachedLibraryInfo: TorrentLibraryInfo? = null

    fun ensureLoaded(): TorrentLibraryInfo {
        cachedLibraryInfo?.let { return it }
        val startNanos = System.nanoTime()
        val jlibVersion = LibTorrent.jlibtorrentVersion()
        val ltVersion = LibTorrent.version()
        val loadMs = ((System.nanoTime() - startNanos) / NANOS_PER_MS).coerceAtLeast(0L)
        return TorrentLibraryInfo(
            jlibtorrentVersion = jlibVersion,
            libtorrentVersion = ltVersion,
            nativeLoadMs = loadMs,
        ).also { cachedLibraryInfo = it }
    }

    fun startLoopbackSession(config: TorrentVariantConfig): SpikeTorrentSession {
        require(config.clipFile.isFile) { "Clip missing: ${config.clipFile.absolutePath}" }
        val rootDir = Files.createTempDirectory("pcs2-torrent-").toFile()
        val seederSaveDir = File(rootDir, "seeder").apply { mkdirs() }
        val payloadDir = File(seederSaveDir, PAYLOAD_DIR_NAME).apply { mkdirs() }
        val downloaderSaveDir = File(rootDir, "downloader").apply { mkdirs() }

        return try {
            val builtTorrent = buildClipTorrent(payloadDir, config.clipFile)
            val seederPortHolder = AtomicInteger(0)
            val seederReady = CountDownLatch(1)
            val seeder = startSession(config.uploadLimitBytesPerSec, seederPortHolder, seederReady)
            awaitSeederPort(seederReady, seederPortHolder)
            val seederPort = seederPortHolder.get()
            seeder.download(builtTorrent.torrentInfo, seederSaveDir, null, null, null, TorrentFlags.SEED_MODE)
            seeder.find(builtTorrent.torrentInfo.infoHashV1())?.setUploadLimit(config.uploadLimitBytesPerSec)

            val downloader = startSession(uploadLimitBytesPerSec = 0)
            val magnetUri =
                "magnet:?xt=urn:btih:${builtTorrent.infoHashHex}&x.pe=$LOOPBACK_HOST:$seederPort"
            val startedSession =
                attachDownloaderAndAwaitMetadata(
                    StartSessionArgs(
                        rootDir = rootDir,
                        seeder = seeder,
                        downloader = downloader,
                        seederPort = seederPort,
                        builtTorrent = builtTorrent,
                        downloaderSaveDir = downloaderSaveDir,
                        magnetUri = magnetUri,
                        config = config,
                    ),
                )
            startedSession
        } catch (error: IOException) {
            rootDir.deleteRecursively()
            throw error
        } catch (error: IllegalStateException) {
            rootDir.deleteRecursively()
            throw error
        }
    }
}

private data class BuiltTorrent(
    val torrentInfo: TorrentInfo,
    val infoHashHex: String,
    val expectedClipOffset: Long,
    val clipSizeBytes: Long,
    val clipRelativePath: String,
)

private data class StartSessionArgs(
    val rootDir: File,
    val seeder: SessionManager,
    val downloader: SessionManager,
    val seederPort: Int,
    val builtTorrent: BuiltTorrent,
    val downloaderSaveDir: File,
    val magnetUri: String,
    val config: TorrentVariantConfig,
)

internal data class SessionContext(
    val rootDir: File,
    val seeder: SessionManager,
    val downloader: SessionManager,
    val downloaderHandle: TorrentHandle,
    val downloaderSaveDir: File,
    val clipRelativePath: String,
    val clipOffsetBytes: Long,
    val clipSizeBytes: Long,
    val pieceLength: Int,
    val pieceCount: Int,
    val config: TorrentVariantConfig,
    val startup: TorrentStartupMetrics,
)

class SpikeTorrentSession internal constructor(
    context: SessionContext,
) : Closeable {
    private val rootDir: File = context.rootDir
    private val seeder: SessionManager = context.seeder
    private val downloader: SessionManager = context.downloader
    private val downloaderHandle: TorrentHandle = context.downloaderHandle
    private val downloaderSaveDir: File = context.downloaderSaveDir
    private val clipRelativePath: String = context.clipRelativePath
    private val clipOffsetBytes: Long = context.clipOffsetBytes
    private val clipSizeBytes: Long = context.clipSizeBytes
    private val pieceLength: Int = context.pieceLength
    private val config: TorrentVariantConfig = context.config
    val startup: TorrentStartupMetrics = context.startup
    private val firstClipPiece: Int
    private val lastClipPiece: Int
    private val deadlineLock = ReentrantLock()
    private val maxPeersObserved = AtomicInteger(startup.peersConnected)
    private val sessionStartNanos: Long = System.nanoTime()

    @Volatile
    private var downloadCompletedNanos: Long = 0L

    @Volatile
    private var closed: Boolean = false

    @Volatile
    private var lastTargetedStartPiece: Int = -1

    init {
        val clipPieces = pieceRangeForBytes(clipOffsetBytes, pieceLength, 0L, clipSizeBytes - 1L)
        firstClipPiece = clipPieces.first
        lastClipPiece = clipPieces.last
        applyDeadlinesLocked(firstClipPiece)
    }

    val clipFileOnDisk: File
        get() = File(downloaderSaveDir, clipRelativePath)

    fun createByteSource(): ByteSource = TorrentClipByteSource()

    fun samplePeersConnected(): Int {
        pollProgress()
        return maxPeersObserved.get()
    }

    fun pollProgress() {
        val valid = !closed && downloaderHandle.isValid
        if (!valid) return
        val peers = downloaderHandle.status().numPeers()
        maxPeersObserved.updateAndGet { prev -> maxOf(prev, peers) }
        if (downloadCompletedNanos == 0L) {
            val complete =
                (firstClipPiece..lastClipPiece).all { downloaderHandle.havePiece(it) } &&
                    clipFileOnDisk.isFile &&
                    clipFileOnDisk.length() >= clipSizeBytes
            if (complete) {
                downloadCompletedNanos = System.nanoTime()
            }
        }
    }

    fun downloadedClipPct(): Double {
        if (clipSizeBytes <= 0L) return 0.0
        var haveBytes = 0L
        val valid = !closed && downloaderHandle.isValid
        for (piece in firstClipPiece..lastClipPiece) {
            if (valid && downloaderHandle.havePiece(piece)) {
                val pieceStart = piece.toLong() * pieceLength.toLong()
                val pieceEndExclusive = pieceStart + pieceLength.toLong()
                val overlapStart = maxOf(pieceStart, clipOffsetBytes)
                val overlapEnd = minOf(pieceEndExclusive, clipOffsetBytes + clipSizeBytes)
                if (overlapEnd > overlapStart) {
                    haveBytes += overlapEnd - overlapStart
                }
            }
        }
        val pct = haveBytes.toDouble() * PERCENT_SCALE / clipSizeBytes.toDouble()
        return pct.coerceIn(0.0, PERCENT_SCALE)
    }

    fun awaitDownloadComplete(timeoutMs: Long = COMPLETE_TIMEOUT_MS): Long {
        val deadline = System.nanoTime() + timeoutMs * NANOS_PER_MS
        while (System.nanoTime() < deadline && !closed) {
            pollProgress()
            val completed = downloadCompletedNanos
            if (completed > 0L) {
                return ((completed - sessionStartNanos) / NANOS_PER_MS).coerceAtLeast(0L)
            }
            Thread.sleep(POLL_INTERVAL_MS)
        }
        throw IOException("Timed out waiting for torrent download completion after ${timeoutMs}ms")
    }

    fun shutdownAndCleanup(): TorrentShutdownMetrics {
        if (closed) {
            return TorrentShutdownMetrics(stopMs = 0L, cleanupOk = !rootDir.exists())
        }
        closed = true
        val startNanos = System.nanoTime()
        val dlThread = Thread({ downloader.stop() }, "pcs2-dl-stop").apply { start() }
        val seedThread = Thread({ seeder.stop() }, "pcs2-seed-stop").apply { start() }
        dlThread.join()
        seedThread.join()
        val stopMs = ((System.nanoTime() - startNanos) / NANOS_PER_MS).coerceAtLeast(0L)
        val deleted = rootDir.deleteRecursively()
        val cleanupOk = deleted && !rootDir.exists()
        return TorrentShutdownMetrics(stopMs = stopMs, cleanupOk = cleanupOk)
    }

    override fun close() {
        shutdownAndCleanup()
    }

    private fun retargetIfMissing(pieces: IntRange) {
        if (pieces.isEmpty()) return
        val anyMissing = pieces.any { !downloaderHandle.havePiece(it) }
        if (!anyMissing) return
        val targetStart = pieces.first
        deadlineLock.withLock {
            if (targetStart != lastTargetedStartPiece) {
                applyDeadlinesLocked(targetStart)
            }
        }
    }

    private fun applyDeadlinesLocked(startPiece: Int) {
        if (closed || !downloaderHandle.isValid) return
        val plan =
            planDeadlines(
                filePieces = firstClipPiece..lastClipPiece,
                startPiece = startPiece,
                headWindow = config.headWindowPieces,
                tailPieces = config.tailPieces,
                spacingMs = config.deadlineSpacingMs,
            )
        downloaderHandle.clearPieceDeadlines()
        for (deadline in plan) {
            if (!downloaderHandle.havePiece(deadline.piece)) {
                downloaderHandle.setPieceDeadline(deadline.piece, deadline.deadlineMs)
            }
        }
        lastTargetedStartPiece = startPiece
    }

    private fun awaitPieces(pieces: IntRange) {
        if (pieces.isEmpty()) return
        var lastHaveCount = -1
        var stalledMs = 0L
        while (!closed) {
            samplePeersConnected()
            val valid = downloaderHandle.isValid
            val haveCount = if (valid) pieces.count { downloaderHandle.havePiece(it) } else 0
            if (haveCount >= pieces.count() && clipFileOnDisk.isFile) {
                return
            }
            if (haveCount > lastHaveCount) {
                lastHaveCount = haveCount
                stalledMs = 0L
            } else {
                stalledMs += POLL_INTERVAL_MS
            }
            if (stalledMs >= TORRENT_STALL_TIMEOUT_MS) {
                throw IOException("Torrent stalled waiting for pieces $pieces")
            }
            Thread.sleep(POLL_INTERVAL_MS)
        }
        throw IOException("Torrent session closed while awaiting pieces $pieces")
    }

    private inner class TorrentClipByteSource : ByteSource {
        override val size: Long
            get() = clipSizeBytes

        override fun read(
            offset: Long,
            length: Int,
        ): ByteArray {
            val outOfBounds = offset < 0L || offset >= clipSizeBytes || length <= 0
            if (closed || outOfBounds) {
                return ByteArray(0)
            }
            val absoluteOffset = clipOffsetBytes + offset
            val firstPiece = (absoluteOffset / pieceLength).toInt()
            val bytesLeftInPiece = ((firstPiece.toLong() + 1L) * pieceLength.toLong() - absoluteOffset).toInt()
            val toRead = minOf(length.toLong(), clipSizeBytes - offset, bytesLeftInPiece.toLong()).toInt()
            val neededPieces = firstPiece..firstPiece
            retargetIfMissing(neededPieces)
            awaitPieces(neededPieces)
            return readSliceFromDisk(offset, toRead)
        }

        private fun readSliceFromDisk(
            offset: Long,
            length: Int,
        ): ByteArray {
            val file = clipFileOnDisk
            awaitFileLength(file, offset + length.toLong())
            RandomAccessFile(file, "r").use { raf ->
                val buffer = ByteArray(length)
                raf.seek(offset)
                var total = 0
                while (total < length && !closed) {
                    val read = raf.read(buffer, total, length - total)
                    if (read <= 0) break
                    total += read
                }
                return if (total == length) buffer else buffer.copyOf(total)
            }
        }

        private fun awaitFileLength(
            file: File,
            requiredBytes: Long,
        ) {
            val deadline = System.nanoTime() + PIECE_WAIT_READY_POLL_MS * NANOS_PER_MS * 10L
            while (!closed && !hasRequiredBytes(file, requiredBytes) && System.nanoTime() < deadline) {
                Thread.sleep(POLL_INTERVAL_MS)
            }
            if (!hasRequiredBytes(file, requiredBytes)) {
                throw IOException("Downloaded file truncated at ${file.length()} bytes (need $requiredBytes)")
            }
        }

        private fun hasRequiredBytes(
            file: File,
            requiredBytes: Long,
        ): Boolean = file.isFile && file.length() >= requiredBytes
    }
}

private const val PERCENT_SCALE = 100.0

private fun buildClipTorrent(
    payloadDir: File,
    clipFile: File,
): BuiltTorrent {
    val readmeFile = File(payloadDir, README_FILE_NAME)
    val dummyBytes = ByteArray(README_DUMMY_BYTES)
    Random(DUMMY_SEED).nextBytes(dummyBytes)
    readmeFile.writeBytes(dummyBytes)

    val clipTarget = File(payloadDir, CLIP_FILE_NAME)
    clipFile.copyTo(clipTarget, overwrite = true)

    val ec = error_code()
    val fsInput = file_storage()
    fsInput.add_file_ex(ec, "$PAYLOAD_DIR_NAME/$README_FILE_NAME", readmeFile.length())
    fsInput.add_file_ex(ec, "$PAYLOAD_DIR_NAME/$CLIP_FILE_NAME", clipTarget.length())
    val creator = create_torrent(fsInput, SPIKE_PIECE_LENGTH_BYTES, TorrentBuilder.V1_ONLY)
    libtorrent.set_piece_hashes_ex(
        creator,
        payloadDir.parentFile.absolutePath,
        set_piece_hashes_listener(),
        ec,
    )
    if (ec.value() != 0) {
        throw IOException("Failed to hash torrent pieces: ${ec.message()}")
    }
    val ti = TorrentInfo(Entry(creator.generate()).bencode())
    val fs = ti.files()
    var clipPath = "$PAYLOAD_DIR_NAME/$CLIP_FILE_NAME"
    var clipOffset = -1L
    var clipSize = -1L
    for (idx in 0 until ti.numFiles()) {
        val path = fs.filePath(idx)
        if (path.endsWith(CLIP_EXTENSION)) {
            clipPath = path
            clipOffset = fs.fileOffset(idx)
            clipSize = fs.fileSize(idx)
        }
    }
    check(clipOffset == README_DUMMY_BYTES.toLong()) {
        "Expected clip offset $README_DUMMY_BYTES after readme.bin, got $clipOffset ($clipPath)"
    }
    return BuiltTorrent(
        torrentInfo = ti,
        infoHashHex = ti.infoHashV1().toHex().lowercase(),
        expectedClipOffset = clipOffset,
        clipSizeBytes = clipSize,
        clipRelativePath = clipPath,
    )
}

private fun startSession(
    uploadLimitBytesPerSec: Int,
    listenPortHolder: AtomicInteger? = null,
    listenReadyLatch: CountDownLatch? = null,
): SessionManager {
    val settings =
        SettingsPack().apply {
            listenInterfaces(LOOPBACK_INTERFACE)
            setEnableDht(false)
            setEnableLsd(false)
            setBoolean(settings_pack.bool_types.enable_upnp.swigValue(), false)
            setBoolean(settings_pack.bool_types.enable_natpmp.swigValue(), false)
            setBoolean(settings_pack.bool_types.allow_multiple_connections_per_ip.swigValue(), true)
            setBoolean(settings_pack.bool_types.rate_limit_ip_overhead.swigValue(), true)
            allowMultipleConnectionsPerPid(true)
            uploadRateLimit(uploadLimitBytesPerSec)
            tickInterval(TICK_INTERVAL_MS)
            sendBufferWatermark(SEND_BUFFER_WATERMARK_BYTES)
        }
    val sm = SessionManager()
    if (listenPortHolder != null && listenReadyLatch != null) {
        sm.addListener(
            object : AlertListener {
                override fun types(): IntArray = intArrayOf(AlertType.LISTEN_SUCCEEDED.swig())

                override fun alert(alert: Alert<*>) {
                    val listenAlert = alert as? ListenSucceededAlert ?: return
                    val port = listenAlert.port()
                    if (listenAlert.address().isLoopback && port >= MIN_VALID_PORT) {
                        listenPortHolder.compareAndSet(0, port)
                        listenReadyLatch.countDown()
                    }
                }
            },
        )
    }
    sm.start(SessionParams(settings))
    sm.applySettings(settings)
    if (uploadLimitBytesPerSec > 0) {
        val filter = ip_filter()
        filter.add_rule(Address(IPV4_MIN).swig(), Address(IPV4_MAX).swig(), GLOBAL_PEER_CLASS_MASK)
        sm.swig().set_peer_class_filter(filter)
    }
    return sm
}

private fun awaitSeederPort(
    readyLatch: CountDownLatch,
    portHolder: AtomicInteger,
) {
    val ok = readyLatch.await(LISTEN_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    val port = portHolder.get()
    if (!ok || port < MIN_VALID_PORT) {
        throw IOException("Seeder failed to bind valid loopback TCP port (port=$port)")
    }
}

private fun attachDownloaderAndAwaitMetadata(args: StartSessionArgs): SpikeTorrentSession {
    val targetHash = Sha1Hash(args.builtTorrent.infoHashHex)
    val metadataStartNanos = System.nanoTime()
    args.downloader.download(args.magnetUri, args.downloaderSaveDir, TorrentFlags.AUTO_MANAGED)

    val (handle, magnetOk, peersObserved) = awaitMetadataOrFallback(args, targetHash)
    val metadataMs = ((System.nanoTime() - metadataStartNanos) / NANOS_PER_MS).coerceAtLeast(0L)
    val ti = handle.torrentFile() ?: args.builtTorrent.torrentInfo

    val fs = ti.files()
    var clipIndex = -1
    var clipOffset = args.builtTorrent.expectedClipOffset
    var clipSize = args.builtTorrent.clipSizeBytes
    var clipRelPath = args.builtTorrent.clipRelativePath
    val numFiles = ti.numFiles()
    for (idx in 0 until numFiles) {
        if (fs.filePath(idx).endsWith(CLIP_EXTENSION)) {
            clipIndex = idx
            clipOffset = fs.fileOffset(idx)
            clipSize = fs.fileSize(idx)
            clipRelPath = fs.filePath(idx)
        }
    }
    check(clipIndex >= 0) { "Clip entry not found inside torrent metadata" }

    val priorities = Array(numFiles) { idx -> if (idx == clipIndex) Priority.FOUR else Priority.IGNORE }
    handle.prioritizeFiles(priorities)

    return SpikeTorrentSession(
        SessionContext(
            rootDir = args.rootDir,
            seeder = args.seeder,
            downloader = args.downloader,
            downloaderHandle = handle,
            downloaderSaveDir = args.downloaderSaveDir,
            clipRelativePath = clipRelPath,
            clipOffsetBytes = clipOffset,
            clipSizeBytes = clipSize,
            pieceLength = ti.pieceLength(),
            pieceCount = ti.numPieces(),
            config = args.config,
            startup =
                TorrentStartupMetrics(
                    metadataMs = metadataMs,
                    peersConnected = maxOf(peersObserved, handle.status().numPeers()),
                    pieceLength = ti.pieceLength(),
                    pieceCount = ti.numPieces(),
                    magnetMetadataOk = magnetOk,
                ),
        ),
    )
}

private fun awaitMetadataOrFallback(
    args: StartSessionArgs,
    targetHash: Sha1Hash,
): Triple<TorrentHandle, Boolean, Int> {
    val seederEndpoint = TcpEndpoint(LOOPBACK_HOST, args.seederPort)
    val deadline = System.nanoTime() + METADATA_TIMEOUT_MS * NANOS_PER_MS
    var nextConnectNanos = 0L
    var peakPeers = 0
    var handle: TorrentHandle? = args.downloader.find(targetHash)

    while (System.nanoTime() < deadline) {
        val current = args.downloader.find(targetHash)
        if (current != null && current.isValid) {
            handle = current
            peakPeers = maxOf(peakPeers, current.status().numPeers())
            if (current.status().hasMetadata() && current.torrentFile() != null) {
                return Triple(current, true, peakPeers)
            }
            val now = System.nanoTime()
            if (now >= nextConnectNanos) {
                current.swig().connect_peer(seederEndpoint.swig())
                nextConnectNanos = now + PEER_CONNECT_RETRY_MS * NANOS_PER_MS
            }
        }
        Thread.sleep(POLL_INTERVAL_MS)
    }

    handle?.let { args.downloader.remove(it) }
    args.downloader.download(
        args.builtTorrent.torrentInfo,
        args.downloaderSaveDir,
        null,
        null,
        listOf(seederEndpoint),
        TorrentFlags.AUTO_MANAGED,
    )
    val fallbackDeadline = System.nanoTime() + METADATA_TIMEOUT_MS * NANOS_PER_MS
    while (System.nanoTime() < fallbackDeadline) {
        val fallback = args.downloader.find(targetHash)
        if (fallback != null && fallback.isValid && fallback.torrentFile() != null) {
            fallback.swig().connect_peer(seederEndpoint.swig())
            return Triple(fallback, false, maxOf(peakPeers, fallback.status().numPeers()))
        }
        Thread.sleep(POLL_INTERVAL_MS)
    }
    throw IOException("Failed to attach torrent metadata via magnet or .torrent fallback")
}
