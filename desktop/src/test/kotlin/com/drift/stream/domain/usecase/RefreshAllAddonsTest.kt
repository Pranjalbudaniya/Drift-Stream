package com.drift.stream.domain.usecase

import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.Outcome
import com.drift.stream.testutil.FakeUseCaseAddonRepository
import com.drift.stream.testutil.sampleTestAddon
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class RefreshAllAddonsTest {
    private val addonRepository = FakeUseCaseAddonRepository()
    private val refreshAllAddons = RefreshAllAddons(addonRepository)
    private val dummyAddon = sampleTestAddon(id = "dummy", name = "Dummy", url = "https://dummy.com/")

    @Test
    fun allSucceed_returnsTotalUpdatedAndEmptyFailedList() =
        runTest {
            addonRepository.addonsFlow.value =
                listOf(
                    sampleTestAddon("a", "Addon A", "https://a.com/"),
                    sampleTestAddon("b", "Addon B", "https://b.com/"),
                )
            addonRepository.onRefresh = { Outcome.Success(dummyAddon) }

            val summary = refreshAllAddons()
            assertEquals(2, summary.updated)
            assertTrue(summary.failed.isEmpty())
        }

    @Test
    fun someFail_listsFailedNamesAndUpdatesOthers() =
        runTest {
            addonRepository.addonsFlow.value =
                listOf(
                    sampleTestAddon("a", "Addon A", "https://a.com/"),
                    sampleTestAddon("b", "Addon B", "https://b.com/"),
                    sampleTestAddon("c", "Addon C", "https://c.com/"),
                )
            addonRepository.onRefresh = { url ->
                if (url == "https://b.com/") Outcome.Failure(AppError.Network) else Outcome.Success(dummyAddon)
            }

            val summary = refreshAllAddons()
            assertEquals(2, summary.updated)
            assertEquals(listOf("Addon B"), summary.failed)
        }

    @Test
    fun disabledAddons_areIncludedInRefresh() =
        runTest {
            addonRepository.addonsFlow.value =
                listOf(sampleTestAddon("a", "Disabled Addon", "https://a.com/", enabled = false))
            addonRepository.onRefresh = { Outcome.Success(dummyAddon) }

            val summary = refreshAllAddons()
            assertEquals(1, summary.updated)
            assertTrue(summary.failed.isEmpty())
        }

    @Test
    fun progressCounts_emitMonotonically() =
        runTest {
            addonRepository.addonsFlow.value =
                listOf(
                    sampleTestAddon("a", "Addon A", "https://a.com/"),
                    sampleTestAddon("b", "Addon B", "https://b.com/"),
                )
            addonRepository.onRefresh = { Outcome.Success(dummyAddon) }

            val progressCalls = mutableListOf<Pair<Int, Int>>()
            refreshAllAddons { done, total ->
                progressCalls.add(done to total)
            }

            assertEquals(listOf(1 to 2, 2 to 2), progressCalls)
        }

    @Test
    fun atMostThreeRunAtOnce() =
        runTest {
            addonRepository.addonsFlow.value =
                (1..6).map { sampleTestAddon("id$it", "Addon $it", "https://$it.com/") }

            val activeCount = AtomicInteger(0)
            var maxConcurrent = 0
            val lock = Any()

            addonRepository.onRefresh = {
                val current = activeCount.incrementAndGet()
                synchronized(lock) {
                    if (current > maxConcurrent) maxConcurrent = current
                }
                delay(50)
                activeCount.decrementAndGet()
                Outcome.Success(dummyAddon)
            }

            refreshAllAddons()
            assertEquals(3, maxConcurrent)
        }

    @Test
    fun secondCallWhileRunning_returnsAtOnce() =
        runTest {
            val testDispatcher = StandardTestDispatcher(testScheduler)
            addonRepository.addonsFlow.value = listOf(sampleTestAddon("a", "Addon A", "https://a.com/"))

            val barrier = CompletableDeferred<Unit>()
            addonRepository.onRefresh = {
                barrier.await()
                Outcome.Success(dummyAddon)
            }

            val job1 = async(testDispatcher) { refreshAllAddons() }
            testScheduler.advanceTimeBy(10)

            val job2 = async(testDispatcher) { refreshAllAddons() }
            testScheduler.advanceTimeBy(10)

            assertTrue(job2.isCompleted)
            val summary2 = job2.await()
            assertEquals(0, summary2.updated)
            assertTrue(summary2.failed.isEmpty())

            barrier.complete(Unit)
            testScheduler.advanceUntilIdle()
            assertEquals(1, job1.await().updated)
        }

    @Test
    fun cancellation_leavesItReadyForNewRun() =
        runTest {
            val testDispatcher = StandardTestDispatcher(testScheduler)
            addonRepository.addonsFlow.value = listOf(sampleTestAddon("a", "Addon A", "https://a.com/"))

            val barrier = CompletableDeferred<Unit>()
            addonRepository.onRefresh = {
                barrier.await()
                Outcome.Success(dummyAddon)
            }

            val job1 = launch(testDispatcher) { refreshAllAddons() }
            testScheduler.advanceTimeBy(10)
            job1.cancel()
            testScheduler.advanceUntilIdle()

            addonRepository.onRefresh = { Outcome.Success(dummyAddon) }
            val job2 = async(testDispatcher) { refreshAllAddons() }
            testScheduler.advanceUntilIdle()
            assertEquals(1, job2.await().updated)
        }
}
