package dev.jdtech.jellyfin.player.local.mpv

import android.content.Context
import android.hardware.display.DisplayManager
import android.opengl.EGL14
import android.os.Build
import android.view.Display
import androidx.core.content.getSystemService
import dev.jdtech.jellyfin.settings.domain.Constants.PlayerMpvVo

private const val EGL_EXT_GL_COLORSPACE_BT2020_HLG = "EGL_EXT_gl_colorspace_bt2020_hlg"

/** Hardware HDR output capabilities reported by the active Android [Display]. */
data class DisplayHdrSupport(
    val supportsHdr10: Boolean,
    val supportsHlg: Boolean,
    val supportsEglHlg: Boolean = supportsHlg,
) {
    val isHdrSupported: Boolean
        get() = supportsHdr10 || supportsHlg

    val canOutputNativeHlg: Boolean
        get() = supportsHlg && supportsEglHlg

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
            val base = fromSupportedHdrTypes(hdrTypes)
            if (base.supportsHlg && queryEglHlgSupport() == false) {
                return base.copy(supportsEglHlg = false)
            }
            return base
        }

        internal fun isEglHlgExtensionSupported(extensions: String?): Boolean? {
            if (extensions.isNullOrBlank()) return null
            return extensions.split(' ', '\t', '\n', '\r').any {
                it == EGL_EXT_GL_COLORSPACE_BT2020_HLG
            }
        }

        private fun queryEglHlgSupport(): Boolean? = runCatching {
            val eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (eglDisplay == null || eglDisplay == EGL14.EGL_NO_DISPLAY) {
                return@runCatching null
            }
            // Query only without eglInitialize/eglTerminate because HWUI shares
            // EGL_DEFAULT_DISPLAY.
            val extensions = EGL14.eglQueryString(eglDisplay, EGL14.EGL_EXTENSIONS)
            isEglHlgExtensionSupported(extensions)
        }
            .getOrNull()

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

/**
 * Dynamic mpv output color hints resolved for the current video stream and display capabilities.
 */
internal data class MpvDynamicHdrHints(
    val targetTrc: String,
    val targetPrim: String,
    val targetColorspaceHint: String,
)

/**
 * Resolves the target mpv colorspace properties for the active stream, converting HLG to HDR10 PQ
 * when EGL cannot create a native HLG swapchain surface on an HDR10-capable display.
 */
internal fun resolveMpvDynamicHdrHints(
    configuredVideoOutput: String,
    displayHdrSupport: DisplayHdrSupport,
    sourceGamma: String?,
    eglHlgRejected: Boolean = false,
): MpvDynamicHdrHints {
    if (
        !configuredVideoOutput.equals(PlayerMpvVo.GPU_NEXT.value, ignoreCase = true) ||
            !displayHdrSupport.isHdrSupported
    ) {
        return MpvDynamicHdrHints(
            targetTrc = "auto",
            targetPrim = "auto",
            targetColorspaceHint = "no",
        )
    }
    val gamma = sourceGamma?.trim()?.lowercase()
    return when {
        gamma == "hlg" && (!displayHdrSupport.canOutputNativeHlg || eglHlgRejected) ->
            if (displayHdrSupport.supportsHdr10) {
                MpvDynamicHdrHints(
                    targetTrc = "pq",
                    targetPrim = "bt.2020",
                    targetColorspaceHint = "yes",
                )
            } else {
                MpvDynamicHdrHints(
                    targetTrc = "auto",
                    targetPrim = "auto",
                    targetColorspaceHint = "no",
                )
            }
        gamma == "pq" && !displayHdrSupport.supportsHdr10 ->
            MpvDynamicHdrHints(
                targetTrc = "auto",
                targetPrim = "auto",
                targetColorspaceHint = "no",
            )
        else ->
            MpvDynamicHdrHints(
                targetTrc = "auto",
                targetPrim = "auto",
                targetColorspaceHint = "yes",
            )
    }
}

/**
 * Returns `true` when an active HLG stream on `gpu-next` fell back to a non-HDR swapchain target
 * (`video-target-params/gamma`) and should be retried as HDR10 PQ.
 */
internal fun shouldFallbackHlgToPq(
    configuredVideoOutput: String,
    activeVo: String,
    displayHdrSupport: DisplayHdrSupport,
    sourceGamma: String?,
    targetGamma: String?,
    appliedTargetHint: String?,
    appliedTargetTrc: String?,
    alreadyRejected: Boolean,
): Boolean {
    if (alreadyRejected) return false
    if (!configuredVideoOutput.equals(PlayerMpvVo.GPU_NEXT.value, ignoreCase = true)) return false
    if (!activeVo.trim().equals(PlayerMpvVo.GPU_NEXT.value, ignoreCase = true)) return false
    if (!displayHdrSupport.supportsHdr10) return false
    if (sourceGamma?.trim()?.lowercase() != "hlg") return false
    if (appliedTargetHint != "yes" || appliedTargetTrc != "auto") return false
    val tgt = targetGamma?.trim()?.lowercase().orEmpty()
    if (tgt.isEmpty() || tgt == "null") return false
    return tgt != "hlg" && tgt != "pq"
}
