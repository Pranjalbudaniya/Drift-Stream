package com.drift.stream.testutil

import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.AddonManifest
import com.drift.stream.domain.model.AddonOwner
import com.drift.stream.domain.model.AddonSource
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.ManifestHints
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.repository.AddonRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class FakeUseCaseAddonRepository(
    initialAddons: List<Addon> = emptyList(),
) : AddonRepository {
    val addonsFlow = MutableStateFlow(initialAddons)
    val installedUrls = mutableListOf<String>()
    val refreshedUrls = mutableListOf<String>()
    val removedUrls = mutableListOf<String>()
    val enabledCalls = mutableListOf<Pair<String, Boolean>>()
    val moveCalls = mutableListOf<Pair<String, Int>>()
    var onFetchManifest: suspend (String) -> Outcome<AddonManifest> = { Outcome.Failure(AppError.NotFound) }
    var onInstall: suspend (String) -> Outcome<Addon> = { Outcome.Failure(AppError.NotFound) }
    var onRefresh: suspend (String) -> Outcome<Addon> = { Outcome.Failure(AppError.NotFound) }

    override fun observeAll(): Flow<List<Addon>> = addonsFlow.asStateFlow()

    override fun observeEnabled(): Flow<List<Addon>> = addonsFlow.asStateFlow()

    override fun observeActive(): Flow<List<Addon>> = addonsFlow.asStateFlow()

    override fun observeHiddenSharedCount(): Flow<Int> = MutableStateFlow(0).asStateFlow()

    override suspend fun get(transportUrl: String): Addon? =
        addonsFlow.value.firstOrNull {
            it.transportUrl ==
                transportUrl
        }

    override suspend fun fetchManifest(transportUrl: String): Outcome<AddonManifest> = onFetchManifest(transportUrl)

    override suspend fun install(transportUrl: String): Outcome<Addon> {
        installedUrls.add(transportUrl)
        return onInstall(transportUrl)
    }

    override suspend fun refresh(transportUrl: String): Outcome<Addon> {
        refreshedUrls.add(transportUrl)
        return onRefresh(transportUrl)
    }

    override suspend fun remove(transportUrl: String) {
        removedUrls.add(transportUrl)
    }

    override suspend fun setEnabled(
        transportUrl: String,
        enabled: Boolean,
    ) {
        enabledCalls.add(transportUrl to enabled)
    }

    override suspend fun move(
        transportUrl: String,
        toPosition: Int,
    ) {
        moveCalls.add(transportUrl to toPosition)
    }

    override suspend fun setShared(
        transportUrl: String,
        shared: Boolean,
    ): Outcome<Unit> = Outcome.Success(Unit)

    override suspend fun setSharedEnabled(
        ownerProfileId: Long,
        transportUrl: String,
        enabled: Boolean,
    ) = Unit
}

internal fun sampleTestAddon(
    id: String = "org.stremio.cinemeta",
    name: String = "Cinemeta",
    url: String = "https://v3-cinemeta.strem.io/",
    enabled: Boolean = true,
    owner: AddonOwner = AddonOwner.Own,
): Addon =
    Addon(
        transportUrl = url,
        manifest =
            AddonManifest(
                id = id,
                version = "3.0.14",
                name = name,
                description = "Official",
                logo = null,
                background = null,
                types = listOf("movie"),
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
        enabled = enabled,
        position = 0,
        source = AddonSource.LOCAL,
        installedAt = 1_000L,
        owner = owner,
    )
