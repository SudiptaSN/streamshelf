package io.github.sudiptasn.streamshelf.player

import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioOffloadSupport
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink

/**
 * When [always] returns true, non-PCM passthrough formats (AC-3, E-AC-3, DTS, TrueHD, etc.) are
 * refused so MediaCodec/FFmpeg decodes audio into PCM inside the app instead of passing raw
 * bitstreams to a TV or AVR that may reject or glitch on them.
 */
@OptIn(UnstableApi::class)
internal class DecodedSound(
    sink: AudioSink,
    private val always: () -> Boolean,
) : ForwardingAudioSink(sink) {
    private fun refuses(format: Format): Boolean =
        format.sampleMimeType != MimeTypes.AUDIO_RAW && always()

    override fun supportsFormat(format: Format): Boolean =
        !refuses(format) && super.supportsFormat(format)

    override fun getFormatSupport(format: Format): Int =
        if (refuses(format)) AudioSink.SINK_FORMAT_UNSUPPORTED else super.getFormatSupport(format)

    override fun getFormatOffloadSupport(format: Format): AudioOffloadSupport =
        if (refuses(format)) AudioOffloadSupport.DEFAULT_UNSUPPORTED else super.getFormatOffloadSupport(format)
}
