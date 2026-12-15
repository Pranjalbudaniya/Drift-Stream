package com.drift.stream.domain.usecase

import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.MetaDetail
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.domain.model.Video
import com.drift.stream.domain.repository.MetaRepository
import com.drift.stream.domain.repository.MetaResult
import com.drift.stream.domain.repository.MetaSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NextEpisodeFinderTest {
    private data class GetMetaCall(
        val type: String,
        val id: String,
        val forceRefresh: Boolean,
    )

    private class FakeMetaRepository : MetaRepository {
        val calls = mutableListOf<GetMetaCall>()
        var response: suspend (String, String, Boolean) -> Outcome<MetaResult> = { _, _, _ ->
            Outcome.Failure(AppError.NotFound)
        }

        override suspend fun getMeta(
            type: String,
            id: String,
            forceRefresh: Boolean,
        ): Outcome<MetaResult> {
            calls.add(GetMetaCall(type, id, forceRefresh))
            return response(type, id, forceRefresh)
        }
    }

    private val metaRepository = FakeMetaRepository()
    private val clockTime = 1_800_000_000_000L
    private val finder = NextEpisodeFinder(metaRepository, clock = { clockTime })

    private fun testMeta(
        videos: List<Video>,
        type: String = "series",
    ) = MetaDetail(
        id = "s1",
        type = type,
        name = "Series",
        poster = null,
        posterShape = PosterShape.POSTER,
        background = null,
        logo = null,
        description = null,
        releaseInfo = "2020",
        released = "2020-01-01",
        runtime = null,
        imdbRating = null,
        genres = emptyList(),
        cast = emptyList(),
        directors = emptyList(),
        country = null,
        language = null,
        website = null,
        links = emptyList(),
        trailers = emptyList(),
        videos = videos,
        defaultVideoId = null,
    )

    private fun video(
        season: Int?,
        episode: Int?,
        released: String? = "2020-01-01T00:00:00.000Z",
        id: String = "s1:$season:$episode",
        title: String = "Ep $episode",
    ) = Video(
        id = id,
        title = title,
        released = released,
        season = season,
        episode = episode,
        thumbnail = null,
        overview = null,
    )

    @Test
    fun NF1_series_cachedMeta_returnsTheNextEpisode() =
        runTest {
            val v1 = video(1, 1)
            val v2 = video(1, 2)
            val meta = testMeta(listOf(v1, v2))
            metaRepository.response = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.CACHE)) }

            val next = finder.find("series", "s1", "s1:1:1")
            assertNotNull(next)
            assertEquals("s1:1:2", next?.videoId)
            assertEquals(1, next?.season)
            assertEquals(2, next?.episode)
            assertEquals("Ep 2", next?.episodeTitle)
        }

    @Test
    fun NF2_movie_returnsNull_withoutCallingTheRepository() =
        runTest {
            val nextMovie = finder.find("movie", "m1", "m1")
            val nextMovieUpper = finder.find("MOVIE", "m1", "m1")

            assertNull(nextMovie)
            assertNull(nextMovieUpper)
            assertEquals(0, metaRepository.calls.size)
        }

    @Test
    fun NF3_metaFailure_returnsNull() =
        runTest {
            metaRepository.response = { _, _, _ -> Outcome.Failure(AppError.Network) }

            val next = finder.find("series", "s1", "s1:1:1")
            assertNull(next)
        }

    @Test
    fun NF4_noNextEpisode_returnsNull() =
        runTest {
            val v1 = video(1, 1)
            val meta = testMeta(listOf(v1))
            metaRepository.response = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }

            val next = finder.find("series", "s1", "s1:1:1")
            assertNull(next)
        }

    @Test
    fun NF5_forceRefreshIsFalse() =
        runTest {
            val v1 = video(1, 1)
            val v2 = video(1, 2)
            val meta = testMeta(listOf(v1, v2))
            metaRepository.response = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }

            finder.find("series", "s1", "s1:1:1")
            assertEquals(1, metaRepository.calls.size)
            assertEquals("series", metaRepository.calls[0].type)
            assertEquals("s1", metaRepository.calls[0].id)
            assertFalse(metaRepository.calls[0].forceRefresh)
        }

    @Test(expected = CancellationException::class)
    fun NF6_cancellation_propagates() =
        runTest {
            metaRepository.response = { _, _, _ -> throw CancellationException("Cancelled") }

            finder.find("series", "s1", "s1:1:1")
        }

    @Test
    fun NF7_staleMeta_isStillUsed() =
        runTest {
            val v1 = video(1, 1)
            val v2 = video(1, 2)
            val meta = testMeta(listOf(v1, v2))
            metaRepository.response = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.STALE)) }

            val next = finder.find("series", "s1", "s1:1:1")
            assertNotNull(next)
            assertEquals("s1:1:2", next?.videoId)
        }

    @Test
    fun NG4_finder_usesForceRefreshFalse() =
        runTest {
            val v1 = video(1, 1)
            val v2 = video(1, 2)
            val meta = testMeta(listOf(v1, v2))
            metaRepository.response = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }

            finder.find("series", "s1", "s1:1:1")
            assertEquals(1, metaRepository.calls.size)
            assertFalse(metaRepository.calls[0].forceRefresh)
        }

    @Test
    fun NG5_finder_staleMetaIsStillUsed() =
        runTest {
            val v1 = video(1, 1)
            val v2 = video(1, 2)
            val meta = testMeta(listOf(v1, v2))
            metaRepository.response = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.STALE)) }

            val next = finder.find("series", "s1", "s1:1:1")
            assertNotNull(next)
            assertEquals("s1:1:2", next?.videoId)
        }
}
