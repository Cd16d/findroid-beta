package dev.jdtech.jellyfin.player.local.syncplay

import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi

/**
 * Thin [ForwardingPlayer] wrapper bound to `MediaSession` so external transport controls (Bluetooth
 * headsets, PiP actions, lockscreen, notification, TV media keys) route through
 * [dev.jdtech.jellyfin.player.local.presentation.PlayerViewModel] user-intent entry points instead
 * of directly mutating the underlying player.
 */
@UnstableApi
class SyncPlayForwardingPlayer(
    player: Player,
    private val isSyncPlayActive: () -> Boolean,
    private val onPlay: () -> Unit,
    private val onPause: () -> Unit,
    private val onSeekTo: (Long) -> Unit,
    private val onSeekBack: () -> Unit,
    private val onSeekForward: () -> Unit,
    private val onNextItem: () -> Unit,
    private val onPreviousItem: () -> Unit,
) : ForwardingPlayer(player) {
    override fun play() {
        if (isSyncPlayActive()) {
            onPlay()
        } else {
            super.play()
        }
    }

    override fun pause() {
        if (isSyncPlayActive()) {
            onPause()
        } else {
            super.pause()
        }
    }

    override fun setPlayWhenReady(playWhenReady: Boolean) {
        if (isSyncPlayActive()) {
            if (playWhenReady) onPlay() else onPause()
        } else {
            super.setPlayWhenReady(playWhenReady)
        }
    }

    override fun seekTo(positionMs: Long) {
        if (isSyncPlayActive()) {
            val normalizedMs = if (positionMs == C.TIME_UNSET) 0L else positionMs.coerceAtLeast(0L)
            onSeekTo(normalizedMs)
        } else {
            super.seekTo(positionMs)
        }
    }

    override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
        if (isSyncPlayActive()) {
            val normalizedMs = if (positionMs == C.TIME_UNSET) 0L else positionMs.coerceAtLeast(0L)
            onSeekTo(normalizedMs)
        } else {
            super.seekTo(mediaItemIndex, positionMs)
        }
    }

    override fun seekToDefaultPosition() {
        if (isSyncPlayActive()) {
            onSeekTo(0L)
        } else {
            super.seekToDefaultPosition()
        }
    }

    override fun seekToDefaultPosition(mediaItemIndex: Int) {
        if (isSyncPlayActive()) {
            onSeekTo(0L)
        } else {
            super.seekToDefaultPosition(mediaItemIndex)
        }
    }

    override fun seekBack() {
        if (isSyncPlayActive()) {
            onSeekBack()
        } else {
            super.seekBack()
        }
    }

    override fun seekForward() {
        if (isSyncPlayActive()) {
            onSeekForward()
        } else {
            super.seekForward()
        }
    }

    override fun seekToNext() {
        if (isSyncPlayActive()) {
            onNextItem()
        } else {
            super.seekToNext()
        }
    }

    override fun seekToNextMediaItem() {
        if (isSyncPlayActive()) {
            onNextItem()
        } else {
            super.seekToNextMediaItem()
        }
    }

    override fun seekToPrevious() {
        if (isSyncPlayActive()) {
            onPreviousItem()
        } else {
            super.seekToPrevious()
        }
    }

    override fun seekToPreviousMediaItem() {
        if (isSyncPlayActive()) {
            onPreviousItem()
        } else {
            super.seekToPreviousMediaItem()
        }
    }

    override fun setPlaybackParameters(playbackParameters: PlaybackParameters) {
        if (!isSyncPlayActive()) {
            super.setPlaybackParameters(playbackParameters)
        }
    }

    override fun setPlaybackSpeed(speed: Float) {
        if (!isSyncPlayActive()) {
            super.setPlaybackSpeed(speed)
        }
    }
}
