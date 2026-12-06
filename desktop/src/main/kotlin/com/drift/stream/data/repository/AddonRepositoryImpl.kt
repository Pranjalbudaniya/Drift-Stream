package com.drift.stream.data.repository

import com.drift.stream.data.local.db.DriftDatabase
import com.drift.stream.data.local.db.TransactionRunner
import com.drift.stream.data.local.db.dao.SharedAddonRow
import com.drift.stream.data.local.db.entity.AddonEntity
import com.drift.stream.data.local.db.entity.ProfileAddonPrefEntity
import com.drift.stream.data.profile.requireId
import com.drift.stream.data.profile.scopedFlow
import com.drift.stream.data.remote.addon.AddonMappers
import com.drift.stream.data.remote.addon.AddonRemoteDataSource
import com.drift.stream.data.remote.addon.AddonUrlBuilder
import com.drift.stream.data.remote.addon.FetchedManifest
import com.drift.stream.data.remote.addon.ManifestDto
import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.AddonManifest
import com.drift.stream.domain.model.AddonOwner
import com.drift.stream.domain.model.AddonSource
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.repository.ActiveProfileProvider
import com.drift.stream.domain.repository.AddonQueryRepository
import com.drift.stream.domain.repository.AddonRepository
import com.drift.stream.domain.repository.ContentPrefsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class AddonQueryDelegate(
    val database: DriftDatabase,
    val activeProfile: ActiveProfileProvider,
    val remoteDataSource: AddonRemoteDataSource,
    private val json: Json,
    private val contentPrefsRepository: ContentPrefsRepository,
    val ioDispatcher: CoroutineDispatcher,
) : AddonQueryRepository {
    private val addonDao = database.addonDao()

    override fun observeAll(): Flow<List<Addon>> =
        activeProfile
            .scopedFlow { profileId ->
                combine(
                    addonDao.observeAll(profileId),
                    addonDao.observeSharedByOthers(profileId),
                ) { ownEntities, sharedRows ->
                    val own = ownEntities.mapNotNull { it.toDomain(json) }
                    val shared = sharedRows.mapNotNull { it.toDomain(json) }
                    own + shared
                }
            }.flowOn(ioDispatcher)

    override fun observeEnabled(): Flow<List<Addon>> =
        activeProfile
            .scopedFlow { profileId ->
                combine(
                    addonDao.observeAll(profileId),
                    addonDao.observeSharedByOthers(profileId),
                ) { ownEntities, sharedRows ->
                    val ownEnabled = ownEntities.filter { it.enabled }.mapNotNull { it.toDomain(json) }
                    val sharedEnabled =
                        sharedRows
                            .filter { it.enabledForMe }
                            .mapNotNull { it.toDomain(json) }
                            .sortedWith(
                                compareBy(
                                    { (it.owner as? AddonOwner.Other)?.profileId ?: Long.MAX_VALUE },
                                    { it.position },
                                ),
                            )
                    ownEnabled + sharedEnabled
                }
            }.flowOn(ioDispatcher)

    override fun observeActive(): Flow<List<Addon>> =
        combine(observeEnabled(), contentPrefsRepository.familyMode) { enabled, familyMode ->
            if (familyMode) enabled.filterNot { it.isAdult } else enabled
        }.distinctUntilChanged()

    override fun observeHiddenSharedCount(): Flow<Int> =
        activeProfile
            .scopedFlow { profileId -> addonDao.observeHiddenSharedCount(profileId) }
            .flowOn(ioDispatcher)

    override suspend fun get(transportUrl: String): Addon? =
        withContext(ioDispatcher) {
            val profileId = activeProfile.requireId()
            val normalizedUrl = AddonUrlBuilder.normalize(transportUrl)?.toString() ?: transportUrl
            addonDao.get(profileId, normalizedUrl)?.toDomain(json)
        }

    override suspend fun fetchManifest(transportUrl: String): Outcome<AddonManifest> {
        val normalizedBaseUrl =
            AddonUrlBuilder.normalize(transportUrl)?.toString()
                ?: return Outcome.Failure(AppError.InvalidUrl)
        return remoteDataSource.manifest(normalizedBaseUrl)
    }
}

class AddonRepositoryImpl internal constructor(
    private val queryDelegate: AddonQueryDelegate,
    private val transactionRunner: TransactionRunner,
    private val clock: () -> Long,
) : AddonRepository,
    AddonQueryRepository by queryDelegate {
    constructor(
        queryDelegate: AddonQueryDelegate,
        transactionRunner: TransactionRunner,
    ) : this(
        queryDelegate = queryDelegate,
        transactionRunner = transactionRunner,
        clock = { System.currentTimeMillis() },
    )

    private val addonDao = queryDelegate.database.addonDao()
    private val profileAddonPrefsDao = queryDelegate.database.profileAddonPrefsDao()
    private val activeProfile = queryDelegate.activeProfile
    private val remoteDataSource = queryDelegate.remoteDataSource
    private val ioDispatcher = queryDelegate.ioDispatcher

    override suspend fun install(transportUrl: String): Outcome<Addon> =
        withContext(ioDispatcher) {
            val normalizedBaseUrl =
                AddonUrlBuilder.normalize(transportUrl)?.toString()
                    ?: return@withContext Outcome.Failure(AppError.InvalidUrl)
            val profileId = activeProfile.requireId()
            when (val fetchOutcome = remoteDataSource.manifestWithRaw(normalizedBaseUrl)) {
                is Outcome.Failure -> fetchOutcome
                is Outcome.Success -> persistInstalled(profileId, normalizedBaseUrl, fetchOutcome.value)
            }
        }

    override suspend fun refresh(transportUrl: String): Outcome<Addon> =
        withContext(ioDispatcher) {
            val normalizedBaseUrl = AddonUrlBuilder.normalize(transportUrl)?.toString()
            val profileId = activeProfile.requireId()
            if (normalizedBaseUrl == null || addonDao.get(profileId, normalizedBaseUrl) == null) {
                val error = if (normalizedBaseUrl == null) AppError.InvalidUrl else AppError.NotFound
                return@withContext Outcome.Failure(error)
            }
            when (val fetchOutcome = remoteDataSource.manifestWithRaw(normalizedBaseUrl)) {
                is Outcome.Failure -> fetchOutcome
                is Outcome.Success -> persistRefreshed(profileId, normalizedBaseUrl, fetchOutcome.value)
            }
        }

    override suspend fun remove(transportUrl: String): Unit =
        withContext(ioDispatcher) {
            val normalizedBaseUrl = AddonUrlBuilder.normalize(transportUrl)?.toString() ?: transportUrl
            val profileId = activeProfile.requireId()
            transactionRunner.run {
                if (addonDao.get(profileId, normalizedBaseUrl) == null) return@run
                addonDao.delete(profileId, normalizedBaseUrl)
                val remaining = addonDao.getAllForProfile(profileId)
                addonDao.updateAll(remaining.mapIndexed { index, entity -> entity.copy(position = index) })
                profileAddonPrefsDao.deleteForAddon(profileId, normalizedBaseUrl)
            }
        }

    override suspend fun setEnabled(
        transportUrl: String,
        enabled: Boolean,
    ): Unit =
        withContext(ioDispatcher) {
            val normalizedBaseUrl = AddonUrlBuilder.normalize(transportUrl)?.toString() ?: transportUrl
            val profileId = activeProfile.requireId()
            if (addonDao.get(profileId, normalizedBaseUrl) != null) {
                addonDao.setEnabled(profileId, normalizedBaseUrl, enabled)
            }
        }

    override suspend fun move(
        transportUrl: String,
        toPosition: Int,
    ): Unit =
        withContext(ioDispatcher) {
            val normalizedBaseUrl = AddonUrlBuilder.normalize(transportUrl)?.toString() ?: transportUrl
            val profileId = activeProfile.requireId()
            transactionRunner.run {
                val all = addonDao.getAllForProfile(profileId)
                val urls = all.map { it.transportUrl }
                if (normalizedBaseUrl !in urls) return@run
                val newOrder = AddonReorder.reorder(urls, normalizedBaseUrl, toPosition)
                val byUrl = all.associateBy { it.transportUrl }
                addonDao.updateAll(newOrder.mapIndexed { index, url -> byUrl.getValue(url).copy(position = index) })
            }
        }

    override suspend fun setShared(
        transportUrl: String,
        shared: Boolean,
    ): Outcome<Unit> =
        withContext(ioDispatcher) {
            val normalizedBaseUrl = AddonUrlBuilder.normalize(transportUrl)?.toString() ?: transportUrl
            val profileId = activeProfile.requireId()
            transactionRunner.run {
                val updatedRows =
                    if (addonDao.get(profileId, normalizedBaseUrl) != null) {
                        addonDao.setShared(profileId, normalizedBaseUrl, shared)
                    } else {
                        0
                    }
                if (updatedRows <= 0) {
                    Outcome.Failure(AppError.NotFound)
                } else {
                    if (!shared) profileAddonPrefsDao.deleteForAddon(profileId, normalizedBaseUrl)
                    Outcome.Success(Unit)
                }
            }
        }

    override suspend fun setSharedEnabled(
        ownerProfileId: Long,
        transportUrl: String,
        enabled: Boolean,
    ): Unit =
        withContext(ioDispatcher) {
            val normalizedBaseUrl = AddonUrlBuilder.normalize(transportUrl)?.toString() ?: transportUrl
            val profileId = activeProfile.requireId()
            profileAddonPrefsDao.upsert(
                ProfileAddonPrefEntity(
                    profileId = profileId,
                    ownerProfileId = ownerProfileId,
                    transportUrl = normalizedBaseUrl,
                    enabled = enabled,
                ),
            )
        }

    private suspend fun persistInstalled(
        profileId: Long,
        normalizedBaseUrl: String,
        fetched: FetchedManifest,
    ): Outcome<Addon> {
        val manifest = fetched.manifest
        if (manifest.resources.isEmpty()) return Outcome.Failure(AppError.Parse)
        return transactionRunner.run {
            val existing = addonDao.get(profileId, normalizedBaseUrl)
            val entity =
                existing?.copy(
                    id = manifest.id,
                    name = manifest.name,
                    version = manifest.version,
                    manifestJson = fetched.rawJson,
                ) ?: AddonEntity(
                    transportUrl = normalizedBaseUrl,
                    id = manifest.id,
                    name = manifest.name,
                    version = manifest.version,
                    manifestJson = fetched.rawJson,
                    enabled = true,
                    position = addonDao.getAllForProfile(profileId).size,
                    source = AddonSource.LOCAL,
                    installedAt = clock(),
                    profileId = profileId,
                    shared = false,
                )
            addonDao.upsert(entity)
            Outcome.Success(entity.toAddon(manifest))
        }
    }

    private suspend fun persistRefreshed(
        profileId: Long,
        normalizedBaseUrl: String,
        fetched: FetchedManifest,
    ): Outcome<Addon> {
        val manifest = fetched.manifest
        if (manifest.resources.isEmpty()) return Outcome.Failure(AppError.Parse)
        return transactionRunner.run {
            val current = addonDao.get(profileId, normalizedBaseUrl)
            if (current == null) {
                Outcome.Failure(AppError.NotFound)
            } else {
                val updated =
                    current.copy(
                        id = manifest.id,
                        name = manifest.name,
                        version = manifest.version,
                        manifestJson = fetched.rawJson,
                    )
                addonDao.upsert(updated)
                Outcome.Success(updated.toAddon(manifest))
            }
        }
    }
}

private fun AddonEntity.toAddon(manifest: AddonManifest): Addon =
    Addon(
        transportUrl = transportUrl,
        manifest = manifest,
        enabled = enabled,
        position = position,
        source = source,
        installedAt = installedAt,
        shared = shared,
        owner = AddonOwner.Own,
    )

private fun AddonEntity.toDomain(
    json: Json,
    overrideEnabled: Boolean? = null,
    owner: AddonOwner = AddonOwner.Own,
): Addon? =
    try {
        val dto = json.decodeFromString<ManifestDto>(manifestJson)
        Addon(
            transportUrl = transportUrl,
            manifest = AddonMappers.mapManifest(dto, json),
            enabled = overrideEnabled ?: enabled,
            position = position,
            source = source,
            installedAt = installedAt,
            shared = shared,
            owner = owner,
        )
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

private fun SharedAddonRow.toDomain(json: Json): Addon? =
    addon.toDomain(
        json = json,
        overrideEnabled = enabledForMe,
        owner = AddonOwner.Other(profileId = addon.profileId, name = ownerName),
    )
