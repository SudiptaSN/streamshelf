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

    @Test
    fun fittedAddressMatchesRenderedDimensionsAcrossCdns() {
        // Portrait 1080p phone card (~319x478 px) picks w342 for TMDB poster and small for Metahub.
        assertEquals(
            "https://image.tmdb.org/t/p/w342/abc.jpg",
            fittedAddress("https://image.tmdb.org/t/p/original/abc.jpg", 319, 478),
        )
        // High-DPI portrait card (~406x609 px) upgrades cleanly to w500.
        assertEquals(
            "https://image.tmdb.org/t/p/w500/abc.jpg",
            fittedAddress("https://image.tmdb.org/t/p/original/abc.jpg", 406, 609),
        )
        // Already small enough -> returns null (no redundant rewrite).
        assertNull(fittedAddress("https://image.tmdb.org/t/p/w342/abc.jpg", 319, 478))
        // Episode thumb (~308x173 px) picks w300 on Metahub.
        assertEquals(
            "https://episodes.metahub.space/tt0903747/1/1/w300.jpg",
            fittedAddress("https://episodes.metahub.space/tt0903747/1/1/w780.jpg", 308, 173),
        )
        // Metahub poster & background tier sizing.
        assertEquals(
            "https://images.metahub.space/poster/small/tt0903747/img",
            fittedAddress("https://images.metahub.space/poster/large/tt0903747/img", 320, 480),
        )
        assertEquals(
            "https://images.metahub.space/background/medium/tt0903747/img",
            fittedAddress("https://images.metahub.space/background/large/tt0903747/img", 800, 450),
        )
        // Small backdrop URLs for touch-hold pre-warming.
        assertEquals(
            "https://images.metahub.space/background/small/tt0903747/img",
            smallBackdropOf("https://images.metahub.space/background/large/tt0903747/img"),
        )
        assertEquals(
            "https://image.tmdb.org/t/p/w300/bg.jpg",
            smallBackdropOf("https://image.tmdb.org/t/p/w1280/bg.jpg"),
        )
    }
}
