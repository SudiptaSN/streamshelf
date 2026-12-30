package io.github.sudiptasn.streamshelf.ui.downloads

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DownloadLogTest {
    @Test
    fun capsEntriesAndSanitizesLinks() {
        val log = DownloadLogBuffer(maxEntries = 3)
        log.add("2026-12-31 03:00:00", "queue", "Show S01E01 from https://secret.example/token=12345")
        log.add("2026-12-31 03:00:05", "fail", "magnet:?xt=urn:btih:deadbeef stalled")
        log.add("2026-12-31 03:00:10", "done", "Show S01E01 saved")
        log.add("2026-12-31 03:00:15", "system", "Auto-resumed 1 download")

        assertEquals(3, log.size())
        val text = log.export()
        assertFalse(text.contains("token=12345"))
        assertFalse(text.contains("deadbeef"))
        assertTrue(text.contains("[FAIL] [link] stalled"))
        assertTrue(text.contains("[DONE] Show S01E01 saved"))
        assertTrue(text.contains("[SYSTEM] Auto-resumed 1 download"))
        assertFalse(text.contains("[QUEUE]"))
    }
}
