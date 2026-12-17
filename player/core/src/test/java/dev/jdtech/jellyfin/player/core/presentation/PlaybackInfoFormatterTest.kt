package dev.jdtech.jellyfin.player.core.presentation

import android.content.Context
import dev.jdtech.jellyfin.player.core.R
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackInfoFormatterTest {

    @Test
    fun `parseTranscodeReasons decodes query parameter and maps known keys to string resources`() {
        val context =
            mockk<Context> {
                every {
                    getString(R.string.transcode_reason_secondary_audio_not_supported)
                } returns "Le tracce audio secondarie non sono supportate"
                every {
                    getString(R.string.transcode_reason_video_codec_not_supported)
                } returns "Il codec video non è supportato"
            }

        val url =
            "/Videos/123/master.m3u8?TranscodeReasons=VideoCodecNotSupported%2CSecondaryAudioNotSupported&VideoCodec=h264"
        val reasons = PlaybackInfoFormatter.parseTranscodeReasons(context, url)

        assertEquals(
            listOf(
                "Il codec video non è supportato",
                "Le tracce audio secondarie non sono supportate",
            ),
            reasons,
        )
    }

    @Test
    fun `parseTranscodeReasonKeys formats unknown camelCase keys with spaces`() {
        val context = mockk<Context>()
        val reasons =
            PlaybackInfoFormatter.parseTranscodeReasonKeys(
                context,
                listOf("SomeCustomFutureReason"),
            )

        assertEquals(listOf("Some custom future reason"), reasons)
    }
}
