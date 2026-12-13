package com.drift.stream.data.remote.addon

import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.HomeRowSpec
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.Outcome
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

class HomeRowLoader(
    private val remote: AddonRemoteDataSource,
    private val clock: () -> Long,
    private val semaphore: Semaphore,
) {
    constructor(remote: AddonRemoteDataSource) : this(
        remote = remote,
        clock = { System.currentTimeMillis() },
        semaphore = Semaphore(CONCURRENCY_LIMIT),
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    suspend fun load(
        spec: HomeRowSpec,
        force: Boolean = false,
    ): Outcome<List<MetaPreview>> {
        val fastHit = cachedValue(spec.key, force)
        if (fastHit != null) return Outcome.Success(fastHit)

        return semaphore.withPermit {
            val lockedHit = cachedValue(spec.key, force)
            if (lockedHit != null) {
                Outcome.Success(lockedHit)
            } else {
                fetchAndCache(spec)
            }
        }
    }

    private fun cachedValue(
        key: String,
        force: Boolean,
    ): List<MetaPreview>? =
        cache[key]
            ?.takeIf { !force && (clock() - it.timestampMs) < CACHE_TTL_MS }
            ?.items

    private suspend fun fetchAndCache(spec: HomeRowSpec): Outcome<List<MetaPreview>> {
        val result =
            withTimeoutOrNull(TIMEOUT_MS) {
                remote.catalog(
                    transportUrl = spec.transportUrl,
                    type = spec.type,
                    catalogId = spec.catalogId,
                )
            } ?: return Outcome.Failure(AppError.Timeout)

        return when (result) {
            is Outcome.Success -> {
                val items = result.value.items.take(MAX_ITEMS_PER_ROW)
                cache[spec.key] = CacheEntry(items = items, timestampMs = clock())
                Outcome.Success(items)
            }

            is Outcome.Failure -> {
                result
            }
        }
    }

    fun clear(key: String) {
        cache.remove(key)
    }

    fun clearAll() {
        cache.clear()
    }

    private data class CacheEntry(
        val items: List<MetaPreview>,
        val timestampMs: Long,
    )

    companion object {
        const val CACHE_TTL_MS = 5 * 60 * 1000L
        const val TIMEOUT_MS = 8_000L
        const val CONCURRENCY_LIMIT = 4
        const val MAX_ITEMS_PER_ROW = 50
    }
}
