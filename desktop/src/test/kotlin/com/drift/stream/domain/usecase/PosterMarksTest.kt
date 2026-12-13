package com.drift.stream.domain.usecase

import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.PosterMark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PosterMarksTest {
    @Test
    fun watchedMovieId_givesWatched() {
        val marks =
            buildPosterMarks(
                statuses = emptyMap(),
                watchedMovieIds = setOf("movie-1"),
            )
        assertEquals(PosterMark.WATCHED, marks["movie-1"])
    }

    @Test
    fun completed_givesWatched() {
        val marks =
            buildPosterMarks(
                statuses = mapOf("series-1" to ListStatus.COMPLETED),
                watchedMovieIds = emptySet(),
            )
        assertEquals(PosterMark.WATCHED, marks["series-1"])
    }

    @Test
    fun watching_givesWatching() {
        val marks =
            buildPosterMarks(
                statuses = mapOf("item-1" to ListStatus.WATCHING),
                watchedMovieIds = emptySet(),
            )
        assertEquals(PosterMark.WATCHING, marks["item-1"])
    }

    @Test
    fun watched_beatsWatching() {
        val marks =
            buildPosterMarks(
                statuses = mapOf("movie-1" to ListStatus.WATCHING),
                watchedMovieIds = setOf("movie-1"),
            )
        assertEquals(PosterMark.WATCHED, marks["movie-1"])
    }

    @Test
    fun otherStatuses_giveNoMark() {
        val marks =
            buildPosterMarks(
                statuses =
                    mapOf(
                        "p" to ListStatus.PLAN_TO_WATCH,
                        "h" to ListStatus.ON_HOLD,
                        "d" to ListStatus.DROPPED,
                    ),
                watchedMovieIds = emptySet(),
            )
        assertNull(marks["p"])
        assertNull(marks["h"])
        assertNull(marks["d"])
    }

    @Test
    fun watchedSeriesRowAlone_givesNoMark() {
        val marks =
            buildPosterMarks(
                statuses = emptyMap(),
                watchedMovieIds = emptySet(),
            )
        assertNull(marks["series-1"])
    }
}
