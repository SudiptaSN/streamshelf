package io.github.sudiptasn.streamshelf.ui.downloads

import io.github.sudiptasn.streamshelf.bridge.DownloadItem
import io.github.sudiptasn.streamshelf.bridge.DownloadState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DownloadPressTest {
    private fun item(id: String, state: DownloadState) = DownloadItem(
        id = id,
        metaId = "tt1",
        kind = "movie",
        videoId = "tt1",
        title = "Title",
        subtitle = "",
        poster = null,
        state = state,
        downloadedBytes = 0L,
        totalBytes = 100L,
        progress = 0f,
        speedBps = 0L,
        etaSecs = 0L,
        error = null,
        streamKey = "k1",
        fileName = null,
        sourceInfo = null,
        collection = null,
    )

    @Test
    fun rapidPressesToggleOptimisticallyUntilSnapshotCatchesUp() {
        val presses = Presses()
        val downloading = item("d1", DownloadState.DOWNLOADING)
        assertEquals(Press.Pause, presses.next(downloading))
        // Second tap before bridge list updates should resume, not pause again.
        assertEquals(Press.Resume, presses.next(downloading))
        assertEquals(Press.Pause, presses.next(downloading))

        // Snapshot still downloading: keep pending state.
        presses.seen(listOf(downloading))
        assertEquals(Press.Resume, presses.next(downloading))

        // Snapshot catches up to PAUSED: clear pending state when paused, or test forget().
        presses.forget("d1")
        assertEquals(Press.Resume, presses.next(item("d1", DownloadState.PAUSED)))

        val failed = item("d2", DownloadState.FAILED)
        assertEquals(Press.Retry, presses.next(failed))
        // Second press on still-failed item before retry takes effect is a no-op.
        assertNull(presses.next(failed))

        assertNull(pressOf(DownloadState.COMPLETED))
    }
}
