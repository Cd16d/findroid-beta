package dev.jdtech.jellyfin.player.local.presentation

import androidx.media3.common.C
import androidx.media3.common.Format
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HdrTrackDetectionTest {

    @Test
    fun `isHdrColorTransfer detects PQ and HLG and rejects SDR`() {
        assertTrue(isHdrColorTransfer(C.COLOR_TRANSFER_ST2084))
        assertTrue(isHdrColorTransfer(C.COLOR_TRANSFER_HLG))

        assertFalse(isHdrColorTransfer(C.COLOR_TRANSFER_SDR))
        assertFalse(isHdrColorTransfer(C.COLOR_TRANSFER_LINEAR))
        assertFalse(isHdrColorTransfer(Format.NO_VALUE))
    }
}
