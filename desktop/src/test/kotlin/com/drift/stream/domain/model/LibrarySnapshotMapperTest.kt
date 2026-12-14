package com.drift.stream.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibrarySnapshotMapperTest {
    @Test
    fun toLibrarySnapshot_carriesAllFields() {
        val preview =
            MetaPreview(
                id = "tt0133093",
                type = "movie",
                name = "The Matrix",
                poster = "https://example.com/poster.jpg",
                posterShape = PosterShape.POSTER,
                background = "https://example.com/bg.jpg",
                logo = "https://example.com/logo.png",
                description = "Description",
                releaseInfo = "1999",
                imdbRating = "8.7",
                genres = listOf("Action", "Sci-Fi"),
            )

        val snapshot = preview.toLibrarySnapshot()

        assertEquals("tt0133093", snapshot.id)
        assertEquals("movie", snapshot.type)
        assertEquals("The Matrix", snapshot.name)
        assertEquals("https://example.com/poster.jpg", snapshot.poster)
        assertEquals("https://example.com/bg.jpg", snapshot.background)
    }

    @Test
    fun toLibrarySnapshot_keepsNullOptionalMediaFields() {
        val preview =
            MetaPreview(
                id = "tt2",
                type = "series",
                name = "Untitled",
                poster = null,
                posterShape = PosterShape.SQUARE,
                background = null,
                logo = null,
                description = null,
                releaseInfo = null,
                imdbRating = null,
                genres = emptyList(),
            )

        val snapshot = preview.toLibrarySnapshot()

        assertEquals("tt2", snapshot.id)
        assertEquals("series", snapshot.type)
        assertEquals("Untitled", snapshot.name)
        assertNull(snapshot.poster)
        assertNull(snapshot.background)
    }
}
