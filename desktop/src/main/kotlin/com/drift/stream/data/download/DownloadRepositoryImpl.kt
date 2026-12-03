package com.drift.stream.data.download

import com.drift.stream.data.local.db.dao.DownloadDao
import com.drift.stream.data.local.db.entity.DownloadEntity
import com.drift.stream.data.profile.requireId
import com.drift.stream.data.profile.scopedFlow
import com.drift.stream.domain.model.DownloadFailure
import com.drift.stream.domain.model.DownloadItem
import com.drift.stream.domain.model.DownloadKind
import com.drift.stream.domain.model.DownloadSource
import com.drift.stream.domain.model.DownloadState
import com.drift.stream.domain.model.GalleryFailure
import com.drift.stream.domain.model.GalleryState
import com.drift.stream.domain.model.PauseReason
import com.drift.stream.domain.repository.ActiveProfileProvider
import com.drift.stream.domain.repository.DownloadRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class DownloadRepositoryImpl(
    private val dao: DownloadDao,
    private val activeProfile: ActiveProfileProvider,
    private val ioDispatcher: CoroutineDispatcher,
) : DownloadRepository {
    private val galleryFailures = ConcurrentHashMap<String, GalleryFailure>()

    override fun observeAll(): Flow<List<DownloadItem>> =
        activeProfile
            .scopedFlow { profileId ->
                dao.observeAll(profileId).map { list ->
                    list.map { DownloadMapper.toDomain(it, galleryFailures[it.id]) }
                }
            }.flowOn(ioDispatcher)

    override fun observeForMeta(metaId: String): Flow<List<DownloadItem>> =
        activeProfile
            .scopedFlow { profileId ->
                dao.observeForMeta(profileId, metaId).map { list ->
                    list.map { DownloadMapper.toDomain(it, galleryFailures[it.id]) }
                }
            }.flowOn(ioDispatcher)

    override fun observeEverything(): Flow<List<DownloadItem>> =
        dao
            .observeEverything()
            .map { list -> list.map { DownloadMapper.toDomain(it, galleryFailures[it.id]) } }
            .flowOn(ioDispatcher)

    override suspend fun get(id: String): DownloadItem? =
        withContext(ioDispatcher) {
            dao.get(id)?.let { DownloadMapper.toDomain(it, galleryFailures[it.id]) }
        }

    override suspend fun getAll(): List<DownloadItem> =
        withContext(ioDispatcher) {
            dao.getAll().map { DownloadMapper.toDomain(it, galleryFailures[it.id]) }
        }

    override suspend fun getAllForActiveProfile(): List<DownloadItem> =
        withContext(ioDispatcher) {
            dao
                .getAllForProfile(activeProfile.requireId())
                .map { DownloadMapper.toDomain(it, galleryFailures[it.id]) }
        }

    override suspend fun insert(item: DownloadItem): Unit =
        withContext(ioDispatcher) {
            if (item.galleryFailure != null) {
                galleryFailures[item.id] = item.galleryFailure
            } else if (item.galleryState != GalleryState.FAILED) {
                galleryFailures.remove(item.id)
            }
            dao.upsert(DownloadMapper.toEntity(item))
        }

    override suspend fun updateProgress(
        id: String,
        downloadedBytes: Long,
        totalBytes: Long,
        state: DownloadState,
        updatedAt: Long,
    ): Unit =
        withContext(ioDispatcher) {
            dao.updateProgress(
                id = id,
                downloadedBytes = downloadedBytes,
                totalBytes = totalBytes,
                state = state.name,
                updatedAt = updatedAt,
            )
        }

    override suspend fun updateState(
        id: String,
        state: DownloadState,
        updatedAt: Long,
        pauseReason: PauseReason?,
        failure: DownloadFailure?,
    ): Unit =
        withContext(ioDispatcher) {
            dao.updateState(
                id = id,
                state = state.name,
                updatedAt = updatedAt,
                pauseReason = pauseReason?.name,
                failure = failure?.name,
            )
        }

    override suspend fun delete(id: String): Unit =
        withContext(ioDispatcher) {
            galleryFailures.remove(id)
            dao.delete(id)
        }
}

internal object DownloadMapper {
    fun toDomain(
        entity: DownloadEntity,
        failure: GalleryFailure? = null,
    ): DownloadItem {
        val parsedKind = parseEnum(entity.kind, DownloadKind.HTTP)
        val parsedState = parseEnum(entity.state, DownloadState.FAILED)
        val parsedFailure =
            entity.failure?.let { parseEnum(it, DownloadFailure.UNKNOWN) }
                ?: if (parsedState == DownloadState.FAILED) DownloadFailure.UNKNOWN else null
        val parsedPauseReason = entity.pauseReason?.let { parseEnumOrNull<PauseReason>(it) }
        val parsedGalleryState = parseEnum(entity.galleryState, GalleryState.NONE)
        return DownloadItem(
            id = entity.id,
            kind = parsedKind,
            source = toSource(entity, parsedKind),
            metaId = entity.metaId,
            type = entity.type,
            title = entity.title,
            metaName = entity.metaName,
            posterUrl = entity.posterUrl,
            videoId = entity.videoId,
            season = entity.season,
            episode = entity.episode,
            fileNameHint = entity.fileNameHint,
            fileName = entity.fileName,
            totalBytes = entity.totalBytes,
            downloadedBytes = entity.downloadedBytes,
            state = parsedState,
            pauseReason = parsedPauseReason,
            failure = parsedFailure,
            filePath = entity.filePath,
            supportsResume = entity.supportsResume,
            etag = entity.etag,
            lastModified = entity.lastModified,
            allowMetered = entity.allowMetered,
            galleryState = parsedGalleryState,
            galleryUri = entity.galleryUri,
            galleryFailure = failure,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt,
            completedAt = entity.completedAt,
            profileId = entity.profileId,
        )
    }

    fun toEntity(item: DownloadItem): DownloadEntity {
        val isTorrent = item.source is DownloadSource.Torrent
        val torrentSource = item.source as? DownloadSource.Torrent
        val httpSource = item.source as? DownloadSource.Http
        return DownloadEntity(
            id = item.id,
            kind = if (isTorrent) DownloadKind.TORRENT.name else DownloadKind.HTTP.name,
            url = httpSource?.url,
            headersJson = httpSource?.headers?.let { DownloadJson.serializeMap(it) },
            infoHash = torrentSource?.infoHash,
            trackersJson = torrentSource?.trackers?.let { DownloadJson.serializeList(it) },
            fileIdx = torrentSource?.fileIdx,
            metaId = item.metaId,
            type = item.type,
            title = item.title,
            metaName = item.metaName,
            posterUrl = item.posterUrl,
            videoId = item.videoId,
            season = item.season,
            episode = item.episode,
            fileNameHint = item.fileNameHint,
            fileName = item.fileName,
            totalBytes = item.totalBytes,
            downloadedBytes = item.downloadedBytes,
            state = item.state.name,
            pauseReason = item.pauseReason?.name,
            failure = item.failure?.name,
            filePath = item.filePath,
            supportsResume = item.supportsResume,
            etag = item.etag,
            lastModified = item.lastModified,
            allowMetered = item.allowMetered,
            createdAt = item.createdAt,
            updatedAt = item.updatedAt,
            completedAt = item.completedAt,
            galleryUri = item.galleryUri,
            galleryState = item.galleryState.name,
            profileId = item.profileId,
        )
    }

    private fun toSource(
        entity: DownloadEntity,
        kind: DownloadKind,
    ): DownloadSource =
        if (kind == DownloadKind.TORRENT) {
            val trackers = entity.trackersJson?.let { DownloadJson.parseList(it) }.orEmpty()
            DownloadSource.Torrent(
                infoHash = entity.infoHash.orEmpty(),
                trackers = trackers,
                fileIdx = entity.fileIdx,
            )
        } else {
            val headers = entity.headersJson?.let { DownloadJson.parseMap(it) }.orEmpty()
            DownloadSource.Http(
                url = entity.url.orEmpty(),
                headers = headers,
            )
        }

    private inline fun <reified T : Enum<T>> parseEnum(
        raw: String,
        default: T,
    ): T = runCatching { enumValueOf<T>(raw) }.getOrDefault(default)

    private inline fun <reified T : Enum<T>> parseEnumOrNull(raw: String): T? =
        runCatching { enumValueOf<T>(raw) }.getOrNull()
}
