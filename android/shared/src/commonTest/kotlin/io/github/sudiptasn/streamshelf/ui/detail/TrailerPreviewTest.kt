package io.github.sudiptasn.streamshelf.ui.detail

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TrailerPreviewTest {
    @Test
    fun parsesCommonYouTubeUrls() {
        assertEquals("aqz-KE-bpKQ", extractYouTubeId("https://www.youtube.com/watch?v=aqz-KE-bpKQ"))
        assertEquals("aqz-KE-bpKQ", extractYouTubeId("https://m.youtube.com/watch?feature=share&v=aqz-KE-bpKQ&t=12"))
        assertEquals("aqz-KE-bpKQ", extractYouTubeId("https://youtu.be/aqz-KE-bpKQ?si=abc"))
        assertEquals("aqz-KE-bpKQ", extractYouTubeId("https://www.youtube.com/embed/aqz-KE-bpKQ?autoplay=1"))
        assertEquals("aqz-KE-bpKQ", extractYouTubeId("https://www.youtube-nocookie.com/embed/aqz-KE-bpKQ"))
        assertEquals("aqz-KE-bpKQ", extractYouTubeId("https://www.youtube.com/shorts/aqz-KE-bpKQ"))
    }

    @Test
    fun rejectsNonYouTubeAndMalformedUrls() {
        assertNull(extractYouTubeId("https://vimeo.com/123456789"))
        assertNull(extractYouTubeId("https://www.youtube.com/watch?v=bad!"))
        assertNull(extractYouTubeId(""))
    }
}
