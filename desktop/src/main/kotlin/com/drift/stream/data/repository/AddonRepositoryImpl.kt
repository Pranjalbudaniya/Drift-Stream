package com.drift.stream.data.repository

import com.drift.stream.data.local.db.TransactionRunner
import com.drift.stream.data.local.db.dao.AddonDao
import com.drift.stream.data.local.db.dao.ProfileAddonPrefsDao
import com.drift.stream.data.local.db.dao.SharedAddonRow
import com.drift.stream.data.local.db.entity.AddonEntity
import com.drift.stream.data.local.db.entity.ProfileAddonPrefEntity
import com.drift.stream.data.profile.requireId
import com.drift.stream.data.profile.scopedFlow
import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.AddonManifest
import com.drift.stream.domain.model.AddonOwner
import com.drift.stream.domain.model.ManifestHints
import com.drift.stream.domain.repository.ActiveProfileProvider
import com.drift.stream.domain.repository.AddonRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

class AddonRepositoryImpl(
    private val addonDao: AddonDao,
    private val profileAddonPrefsDao: ProfileAddonPrefsDao,
    private val transactionRunner: TransactionRunner,
    private val activeProfile: ActiveProfileProvider,
    private val ioDispatcher: CoroutineDispatcher,
) : AddonRepository {
    override fun observeAll(): Flow<List<Addon>> =
        activeProfile
            .scopedFlow { profileId ->
                combine(
                    addonDao.observeAll(profileId),
                    addonDao.observeSharedByOthers(profileId),
                ) { ownEntities, sharedRows ->
                    val own = ownEntities.map { it.toDomain() }
                    val shared = sharedRows.map { it.toDomain() }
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
                    val ownEnabled = ownEntities.filter { it.enabled }.map { it.toDomain() }
                    val sharedEnabled =
                        sharedRows
                            .filter { it.enabledForMe }
                            .map { it.toDomain() }
                            .sortedWith(
                                compareBy(
                                    { (it.owner as? AddonOwner.Other)?.profileId ?: Long.MAX_VALUE },
                                    { it.position },
                                ),
                            )
                    ownEnabled + sharedEnabled
                }
            }.flowOn(ioDispatcher)

    override fun observeHiddenSharedCount(): Flow<Int> =
        activeProfile
            .scopedFlow { profileId -> addonDao.observeHiddenSharedCount(profileId) }
            .flowOn(ioDispatcher)

    override suspend fun get(transportUrl: String): Addon? =
        withContext(ioDispatcher) {
            addonDao.get(activeProfile.requireId(), transportUrl)?.toDomain()
        }

    override suspend fun upsert(addon: Addon): Unit =
        withContext(ioDispatcher) {
            val profileId = activeProfile.requireId()
            transactionRunner.run {
                val existing = addonDao.get(profileId, addon.transportUrl)
                val position = existing?.position ?: addonDao.getAllForProfile(profileId).size
                addonDao.upsert(
                    AddonEntity(
                        transportUrl = addon.transportUrl,
                        id = addon.manifest.id,
                        name = addon.manifest.name,
                        version = addon.manifest.version,
                        manifestJson = "{}",
                        enabled = addon.enabled,
                        position = position,
                        source = addon.source,
                        installedAt = existing?.installedAt ?: addon.installedAt,
                        profileId = profileId,
                        shared = addon.shared,
                    ),
                )
            }
        }

    override suspend fun remove(transportUrl: String): Unit =
        withContext(ioDispatcher) {
            val profileId = activeProfile.requireId()
            transactionRunner.run {
                if (addonDao.get(profileId, transportUrl) == null) return@run
                addonDao.delete(profileId, transportUrl)
                val remaining = addonDao.getAllForProfile(profileId)
                val renumbered = remaining.mapIndexed { index, entity -> entity.copy(position = index) }
                addonDao.updateAll(renumbered)
                profileAddonPrefsDao.deleteForAddon(profileId, transportUrl)
            }
        }

    override suspend fun setEnabled(
        transportUrl: String,
        enabled: Boolean,
    ): Unit =
        withContext(ioDispatcher) {
            val profileId = activeProfile.requireId()
            if (addonDao.get(profileId, transportUrl) != null) {
                addonDao.setEnabled(profileId, transportUrl, enabled)
            }
        }

    override suspend fun move(
        transportUrl: String,
        toPosition: Int,
    ): Unit =
        withContext(ioDispatcher) {
            val profileId = activeProfile.requireId()
            transactionRunner.run {
                val all = addonDao.getAllForProfile(profileId)
                val urls = all.map { it.transportUrl }
                if (transportUrl !in urls) return@run
                val newOrder = AddonReorder.reorder(urls, transportUrl, toPosition)
                val byUrl = all.associateBy { it.transportUrl }
                val updated = newOrder.mapIndexed { index, url -> byUrl.getValue(url).copy(position = index) }
                addonDao.updateAll(updated)
            }
        }

    override suspend fun setShared(
        transportUrl: String,
        shared: Boolean,
    ): Boolean =
        withContext(ioDispatcher) {
            val profileId = activeProfile.requireId()
            transactionRunner.run {
                val rows =
                    if (addonDao.get(profileId, transportUrl) != null) {
                        addonDao.setShared(profileId, transportUrl, shared)
                    } else {
                        0
                    }
                if (rows > 0 && !shared) {
                    profileAddonPrefsDao.deleteForAddon(profileId, transportUrl)
                }
                rows > 0
            }
        }

    override suspend fun setSharedEnabled(
        ownerProfileId: Long,
        transportUrl: String,
        enabled: Boolean,
    ): Unit =
        withContext(ioDispatcher) {
            val profileId = activeProfile.requireId()
            profileAddonPrefsDao.upsert(
                ProfileAddonPrefEntity(
                    profileId = profileId,
                    ownerProfileId = ownerProfileId,
                    transportUrl = transportUrl,
                    enabled = enabled,
                ),
            )
        }
}

private fun AddonEntity.toDomain(
    overrideEnabled: Boolean? = null,
    owner: AddonOwner = AddonOwner.Own,
): Addon =
    Addon(
        transportUrl = transportUrl,
        manifest =
            AddonManifest(
                id = id,
                version = version,
                name = name,
                description = "",
                logo = null,
                background = null,
                types = emptyList(),
                idPrefixes = null,
                resources = emptyList(),
                catalogs = emptyList(),
                behaviorHints =
                    ManifestHints(
                        adult = false,
                        p2p = false,
                        configurable = false,
                        configurationRequired = false,
                    ),
            ),
        enabled = overrideEnabled ?: enabled,
        position = position,
        source = source,
        installedAt = installedAt,
        shared = shared,
        owner = owner,
    )

private fun SharedAddonRow.toDomain(): Addon =
    addon.toDomain(
        overrideEnabled = enabledForMe,
        owner = AddonOwner.Other(profileId = addon.profileId, name = ownerName),
    )
