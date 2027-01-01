package io.github.sudiptasn.streamshelf.ui.torrents

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AddTorrentTest {
    @Test
    fun decodesBase32BtihParsesSelectOnlyListAndRejectsV2OnlyBtmhCleanly() {
        // RFC 4648 base32 encoding of 20 bytes: 0x01, 0x23, ..., repeated
        // Known vector: 32 'A's = 20 zero bytes -> 40 '0's
        assertEquals("0".repeat(40), base32ToHex("A".repeat(32)))
        assertNull(base32ToHex("SHORT"))
        assertNull(base32ToHex("0".repeat(32))) // '0' and '1' are invalid in Base32

        val base32Magnet = "magnet:?xt=urn:btih:${"A".repeat(32)}&dn=Sample%20Show&so=0,2-4"
        val preview = parseMagnetPreview(base32Magnet)
        assertNotNull(preview)
        assertEquals("0".repeat(40), preview.infoHash)
        assertEquals(listOf(0, 2, 3, 4), preview.fileIndices)
        assertEquals(0, preview.fileIdx)
        assertFalse(preview.isV2Only)

        val v2Magnet = "magnet:?xt=urn:btmh:1220${"a".repeat(64)}&dn=V2%20Torrent"
        val v2Preview = parseMagnetPreview(v2Magnet)
        assertNotNull(v2Preview)
        assertTrue(v2Preview.isV2Only)
        assertEquals("", v2Preview.infoHash)
    }

    @Test
    fun detectsPrivateFlagInBencodedTorrent() {
        val priv = "d8:announce15:https://t.local4:infod4:name4:test7:privatei1eee".encodeToByteArray()
        val pub = "d8:announce15:https://t.local4:infod4:name4:test7:privatei0eee".encodeToByteArray()
        val noFlag = "d4:infod6:lengthi1234e4:name4:testee".encodeToByteArray()
        assertTrue(isPrivateTorrent(priv))
        assertFalse(isPrivateTorrent(pub))
        assertFalse(isPrivateTorrent(noFlag))
        assertFalse(isPrivateTorrent("not-bencode".encodeToByteArray()))
    }
}
