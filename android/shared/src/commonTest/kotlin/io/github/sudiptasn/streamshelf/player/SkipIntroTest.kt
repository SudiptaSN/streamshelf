package io.github.sudiptasn.streamshelf.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SkipIntroTest {
    @Test
    fun parsesIntroAndOutroSegmentsFromIntroDbJson() {
        val json = """{"imdb_id":"tt0944947","season":1,"episode":1,"intro":{"start_ms":85000,"end_ms":178000},"outro":{"start_ms":3420000,"end_ms":3500000}}"""
        val seg = parseEpisodeSegments(json)
        assertNotNull(seg)
        assertEquals(85_000L..178_000L, seg.intro)
        assertEquals(3_420_000L, seg.outroStartMs)

        // Too-short intro (<= 2s) is ignored; outro still parsed.
        val shortIntro = """{"intro":{"start_ms":1000,"end_ms":2500},"outro":{"start_ms":900000}}"""
        val seg2 = parseEpisodeSegments(shortIntro)
        assertNotNull(seg2)
        assertNull(seg2.intro)
        assertEquals(900_000L, seg2.outroStartMs)

        assertNull(parseEpisodeSegments("{}"))
        assertNull(parseEpisodeSegments("not json"))
    }

    @Test
    fun externalIntroFallbackAndPositionLifecycleWork() {
        val skip = SkipIntro()
        skip.setExternalIntro(60_000L..150_000L)

        // Before intro: not offered.
        skip.onPosition(30_000L, 1_200_000L)
        assertFalse(skip.offered)
        assertFalse(skip.fresh)

        // Entering intro: offered and fresh.
        skip.onPosition(61_000L, 1_200_000L)
        assertTrue(skip.offered)
        assertTrue(skip.fresh)

        // After 10s inside intro: still offered, no longer fresh.
        skip.onPosition(72_000L, 1_200_000L)
        assertTrue(skip.offered)
        assertFalse(skip.fresh)

        // Within last 2s of intro: hidden so skip doesn't land back inside.
        skip.onPosition(148_500L, 1_200_000L)
        assertFalse(skip.offered)

        // Back inside intro and tapping skip jumps to end + 1.
        skip.onPosition(80_000L, 1_200_000L)
        assertTrue(skip.offered)
        assertEquals(150_001L, skip.skip())
        assertFalse(skip.offered)

        // Still inside after skipping: stays hidden.
        skip.onPosition(100_000L, 1_200_000L)
        assertFalse(skip.offered)

        // Reset clears everything cleanly.
        skip.reset()
        skip.onPosition(80_000L, 1_200_000L)
        assertFalse(skip.offered)
    }

    @Test
    fun embeddedChapterIntroTakesPrecedenceOverExternalIntro() {
        val skip = SkipIntro()
        skip.setExternalIntro(90_000L..180_000L)
        skip.onChapters(
            listOf(
                Chapter(title = "Cold Open", startMs = 0L),
                Chapter(title = "Opening Credits", startMs = 15_000L),
                Chapter(title = "Act 1", startMs = 65_000L),
            ),
        )
        skip.onPosition(20_000L, 1_200_000L)
        assertTrue(skip.offered)
        assertEquals(65_000L, skip.skip())
    }

    @Test
    fun parsesIntroHaterSegmentsAndFallbackEpisodeNumbers() {
        val body = """[{"start":88.5,"end":127,"label":"Intro","confidence":0.99},{"start":1320,"end":1326.5,"label":"Credits"}]"""
        val seg = parseIntroHaterSegments(body)
        assertNotNull(seg)
        assertEquals(88_500L..127_000L, seg.intro)
        assertEquals(1_320_000L, seg.outroStartMs)

        assertNull(parseIntroHaterSegments("[]"))
        assertNull(parseIntroHaterSegments("""[{"start":10,"end":11,"label":"Intro"}]"""))

        assertEquals(6 to 1, resolveEpisodeNumbers("tt0108778:6:1", null, null))
        assertEquals(2 to 5, resolveEpisodeNumbers("tt0108778:9:9", 2, 5))
        assertNull(resolveEpisodeNumbers("tt0108778", null, null))
    }
}
