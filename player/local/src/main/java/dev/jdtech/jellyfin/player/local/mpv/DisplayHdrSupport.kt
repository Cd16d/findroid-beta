package dev.jdtech.jellyfin.player.local.mpv

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import androidx.core.content.getSystemService
import dev.jdtech.jellyfin.settings.domain.Constants.PlayerMpvVo

/** Hardware HDR output capabilities reported by the active Android [Display]. */
data class DisplayHdrSupport(
    val supportsHdr10: Boolean,
    val supportsHlg: Boolean,
) {
    val isHdrSupported: Boolean
        get() = supportsHdr10 || supportsHlg

    companion object {
        val NONE = DisplayHdrSupport(supportsHdr10 = false, supportsHlg = false)

        fun fromContext(context: Context): DisplayHdrSupport {
            val contextDisplay =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    runCatching { context.display }.getOrNull()
                } else {
                    null
                }
            val display =
                contextDisplay
                    ?: context
                        .getSystemService<DisplayManager>()
                        ?.getDisplay(Display.DEFAULT_DISPLAY)
            return fromDisplay(display)
        }

        @Suppress("DEPRECATION")
        fun fromDisplay(display: Display?): DisplayHdrSupport {
            if (display == null) return NONE
            val modeTypes =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    display.mode.supportedHdrTypes
                } else {
                    null
                }
            val hdrTypes =
                if (modeTypes != null && modeTypes.isNotEmpty()) {
                    modeTypes
                } else {
                    display.hdrCapabilities?.supportedHdrTypes
                }
            return fromSupportedHdrTypes(hdrTypes)
        }

        @Suppress("DEPRECATION")
        fun fromSupportedHdrTypes(types: IntArray?): DisplayHdrSupport {
            if (types == null || types.isEmpty()) return NONE
            var hdr10 = false
            var hlg = false
            for (type in types) {
                when (type) {
                    Display.HdrCapabilities.HDR_TYPE_HDR10,
                    Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS -> hdr10 = true
                    Display.HdrCapabilities.HDR_TYPE_HLG -> hlg = true
                }
            }
            return DisplayHdrSupport(supportsHdr10 = hdr10, supportsHlg = hlg)
        }
    }
}

/** Effective HDR/SDR output state of the active mpv video output pipeline. */
enum class MpvHdrOutputMode {
    SDR,
    HDR10,
    HLG,
    TONE_MAPPED_SDR,
}

/** Snapshot of mpv's active video output backend and dynamic-range signaling state. */
data class MpvVideoOutputState(
    val activeVo: String,
    val outputMode: MpvHdrOutputMode,
    val sourceGamma: String? = null,
    val sourcePrimaries: String? = null,
    val targetGamma: String? = null,
) {
    val isNativeHdrActive: Boolean
        get() = outputMode == MpvHdrOutputMode.HDR10 || outputMode == MpvHdrOutputMode.HLG
}

/**
 * Resolves the effective [MpvHdrOutputMode] from the active VO, display capabilities, source stream
 * metadata, and the swapchain target transfer function (`video-target-params/gamma`).
 */
internal fun resolveMpvHdrOutputMode(
    activeVo: String,
    displayHdrSupport: DisplayHdrSupport,
    sourceGamma: String?,
    sourceColormatrix: String?,
    targetGamma: String?,
): MpvHdrOutputMode {
    val normalizedVo = activeVo.trim().lowercase()
    val srcGamma = sourceGamma?.trim()?.lowercase().orEmpty()
    val srcMatrix = sourceColormatrix?.trim()?.lowercase().orEmpty()
    val tgtGamma = targetGamma?.trim()?.lowercase().orEmpty()

    val isHdrSource = srcGamma == "pq" || srcGamma == "hlg" || srcMatrix == "dolbyvision"

    if (normalizedVo == PlayerMpvVo.GPU_NEXT.value && displayHdrSupport.isHdrSupported) {
        return when (tgtGamma) {
            "pq" -> MpvHdrOutputMode.HDR10
            "hlg" -> MpvHdrOutputMode.HLG
            else -> if (isHdrSource) MpvHdrOutputMode.TONE_MAPPED_SDR else MpvHdrOutputMode.SDR
        }
    }

    return if (isHdrSource) MpvHdrOutputMode.TONE_MAPPED_SDR else MpvHdrOutputMode.SDR
}
