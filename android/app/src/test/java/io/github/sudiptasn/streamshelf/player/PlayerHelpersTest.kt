package io.github.sudiptasn.streamshelf.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerHelpersTest {

    @Test
    fun audioDelayIsClamped() {
        assertEquals(-1_000L, clampAudioDelayMs(-2_500L))
        assertEquals(0L, clampAudioDelayMs(0L))
        assertEquals(250L, clampAudioDelayMs(250L))
        assertEquals(1_000L, clampAudioDelayMs(1_500L))
    }

    @Test
    fun bufferScalesWithDeviceMemory() {
        val mib = 1024L * 1024L
        val gib = 1024L * mib
        assertEquals((96L * mib).toInt(), computeTargetBufferBytes(512L * mib, 8L * gib))
        assertEquals((64L * mib).toInt(), computeTargetBufferBytes(256L * mib, 4L * gib))
        assertEquals((32L * mib).toInt(), computeTargetBufferBytes(192L * mib, 3L * gib))
        assertEquals((16L * mib).toInt(), computeTargetBufferBytes(48L * mib, 2L * gib))
    }

    @Test
    fun displayModePrefersExactOrIntegerMultipleSameResolution() {
        val mode60 = DisplayModeInfo(1, 1920, 1080, 60f)
        val mode24 = DisplayModeInfo(2, 1920, 1080, 23.976f)
        val mode120 = DisplayModeInfo(3, 1920, 1080, 120f)
        val mode4k24 = DisplayModeInfo(4, 3840, 2160, 23.976f)

        // From 60Hz, 23.976fps prefers exact 23.976Hz at the same resolution over 4K or 120Hz.
        assertEquals(mode24, chooseBestDisplayMode(23.976f, mode60, listOf(mode60, mode4k24, mode120, mode24)))

        // Already at 120Hz (5x 24fps): no switch needed.
        assertNull(chooseBestDisplayMode(24f, mode120, listOf(mode120, mode60, mode24)))

        // Only 120Hz available from 90Hz: picks integer multiple 120Hz.
        val mode90 = DisplayModeInfo(5, 1920, 1080, 90f)
        assertEquals(mode120, chooseBestDisplayMode(24f, mode90, listOf(mode90, mode120)))

        // Invalid fps or empty modes returns null.
        assertNull(chooseBestDisplayMode(0f, mode60, listOf(mode24)))
        assertNull(chooseBestDisplayMode(24f, mode60, emptyList()))
    }

    @Test
    fun fallbackSubtitlePrefersLoadedSameLanguageThenLate() {
        val en1 = SubtitleCandidate("addon:1", "https://a.example/1.srt", "en")
        val en2 = SubtitleCandidate("addon:2", "https://a.example/2.srt", "en")
        val es1 = SubtitleCandidate("addon:3", "https://a.example/3.srt", "es")
        val lateEn = SubtitleCandidate("addon:4", "https://a.example/4.srt", "en")

        val loadedPick = pickFallbackSubtitle("https://a.example/1.srt", "en", listOf(en1, es1, en2), listOf(lateEn), setOf("https://a.example/1.srt"))
        assertEquals(false to en2, loadedPick)

        val latePick = pickFallbackSubtitle("https://a.example/1.srt", "en", listOf(en1, es1), listOf(lateEn), setOf("https://a.example/1.srt"))
        assertEquals(true to lateEn, latePick)

        assertNull(
            pickFallbackSubtitle(
                "https://a.example/1.srt",
                "en",
                listOf(en1, es1),
                listOf(lateEn),
                setOf("https://a.example/1.srt", "https://a.example/4.srt"),
            ),
        )
        assertNull(pickFallbackSubtitle("https://a.example/1.srt", "und", listOf(en2), emptyList(), emptySet()))
    }
}
