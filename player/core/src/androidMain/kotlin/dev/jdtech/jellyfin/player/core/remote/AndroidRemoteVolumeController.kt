package dev.jdtech.jellyfin.player.core.remote

import android.content.Context
import android.media.AudioManager
import dev.jdtech.jellyfin.platform.Logger
import kotlin.math.roundToInt

/** Android [AudioManager]-backed implementation of [RemoteVolumeController]. */
class AndroidRemoteVolumeController(private val context: Context) : RemoteVolumeController {
    override fun volumeUp(): Boolean = adjustStreamVolume(AudioManager.ADJUST_RAISE)

    override fun volumeDown(): Boolean = adjustStreamVolume(AudioManager.ADJUST_LOWER)

    override fun mute(): Boolean = adjustStreamVolume(AudioManager.ADJUST_MUTE)

    override fun unmute(): Boolean = adjustStreamVolume(AudioManager.ADJUST_UNMUTE)

    override fun toggleMute(): Boolean = adjustStreamVolume(AudioManager.ADJUST_TOGGLE_MUTE)

    override fun setVolumePercent(percent: Int): Boolean {
        val audioManager = context.getSystemService(AudioManager::class.java) ?: return false
        return try {
            val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            if (maxVolume <= 0) return false
            val targetIndex = ((percent / 100f) * maxVolume).roundToInt().coerceIn(0, maxVolume)
            audioManager.setStreamVolume(
                AudioManager.STREAM_MUSIC,
                targetIndex,
                AudioManager.FLAG_SHOW_UI,
            )
            true
        } catch (e: Exception) {
            Logger.w(TAG, "Failed to set stream volume", e)
            false
        }
    }

    private fun adjustStreamVolume(direction: Int): Boolean {
        val audioManager = context.getSystemService(AudioManager::class.java) ?: return false
        return try {
            audioManager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                direction,
                AudioManager.FLAG_SHOW_UI,
            )
            true
        } catch (e: Exception) {
            Logger.w(TAG, "Failed to adjust stream volume", e)
            false
        }
    }

    private companion object {
        const val TAG = "AndroidRemoteVolume"
    }
}
