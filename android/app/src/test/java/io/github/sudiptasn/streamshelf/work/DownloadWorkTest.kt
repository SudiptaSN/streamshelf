package io.github.sudiptasn.streamshelf.work

import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadWorkTest {
    @Test
    fun backoffMatchesSoonBackConstant() {
        assertEquals(10_000L, DownloadWork.SOON_BACK_MS)
        assertEquals(4201, DownloadWork.JOB_ID)
    }
}
