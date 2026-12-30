package io.github.sudiptasn.streamshelf.ui.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ImageUrlsTest {
    @Test
    fun resizesTmdbAndMetahubTiersSafely() {
        assertEquals(
            "https://image.tmdb.org/t/p/w342/abc.jpg",
            posterThumbUrl("https://image.tmdb.org/t/p/original/abc.jpg"),
        )
        assertEquals(
            "https://image.tmdb.org/t/p/w500/abc.jpg",
            posterThumbUrl("https://image.tmdb.org/t/p/original/abc.jpg", large = true),
        )
        assertEquals(
            "https://images.metahub.space/poster/small/tt1234567/img",
            posterThumbUrl("https://images.metahub.space/poster/large/tt1234567/img"),
        )
        assertEquals(
            "https://images.metahub.space/poster/small/tt1234567/img",
            posterThumbUrl("https://images.metahub.space/poster/medium/tt1234567/img"),
        )
        assertEquals(
            "https://images.metahub.space/poster/medium/tt1234567/img",
            posterThumbUrl("https://images.metahub.space/poster/large/tt1234567/img", large = true),
        )
        assertEquals(
            "https://image.tmdb.org/t/p/w780/bg.jpg",
            backdropThumbUrl("https://image.tmdb.org/t/p/original/bg.jpg"),
        )
        assertEquals(
            "https://images.metahub.space/background/medium/tt1234567/img",
            backdropThumbUrl("https://images.metahub.space/background/large/tt1234567/img"),
        )
        assertEquals(
            "https://image.tmdb.org/t/p/w300/ep.jpg",
            episodeThumbUrl("https://image.tmdb.org/t/p/w1280/ep.jpg"),
        )
        assertEquals(
            "https://episodes.metahub.space/tt1234567/1/1/w300.jpg",
            episodeThumbUrl("https://episodes.metahub.space/tt1234567/1/1/w780.jpg"),
        )
        assertEquals(
            "https://episodes.metahub.space/tt1234567/1/1/w500.jpg",
            episodeThumbUrl("https://episodes.metahub.space/tt1234567/1/1/w780.jpg", large = true),
        )
        assertEquals("/storage/emulated/0/poster.jpg", posterThumbUrl("/storage/emulated/0/poster.jpg"))
        assertNull(posterThumbUrl(null))
    }
}
