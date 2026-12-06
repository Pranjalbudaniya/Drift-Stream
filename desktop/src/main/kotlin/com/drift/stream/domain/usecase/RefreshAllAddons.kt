package com.drift.stream.domain.usecase

import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.repository.AddonRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger

private const val MAX_CONCURRENT_REFRESHES = 3

data class RefreshSummary(
    val updated: Int,
    val failed: List<String>,
)

class RefreshAllAddons(
    private val addonRepository: AddonRepository,
) {
    private val mutex = Mutex()

    suspend operator fun invoke(onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): RefreshSummary =
        if (!mutex.tryLock()) {
            RefreshSummary(updated = 0, failed = emptyList())
        } else {
            try {
                executeRefresh(onProgress)
            } finally {
                mutex.unlock()
            }
        }

    private suspend fun executeRefresh(onProgress: (done: Int, total: Int) -> Unit): RefreshSummary {
        val installed = addonRepository.observeAll().first()
        val total = installed.size
        if (total == 0) {
            return RefreshSummary(updated = 0, failed = emptyList())
        }

        val semaphore = Semaphore(MAX_CONCURRENT_REFRESHES)
        val completedCount = AtomicInteger(0)
        val failedNames = mutableListOf<String>()
        val lock = Any()

        coroutineScope {
            installed
                .map { addon ->
                    async {
                        semaphore.withPermit {
                            val outcome = addonRepository.refresh(addon.transportUrl)
                            val currentDone = completedCount.incrementAndGet()
                            if (outcome is Outcome.Failure) {
                                synchronized(lock) { failedNames.add(addon.manifest.name) }
                            }
                            onProgress(currentDone, total)
                        }
                    }
                }.awaitAll()
        }

        val failedList = synchronized(lock) { failedNames.toList() }
        return RefreshSummary(updated = total - failedList.size, failed = failedList)
    }
}
