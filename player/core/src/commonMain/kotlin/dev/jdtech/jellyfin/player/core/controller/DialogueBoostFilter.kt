package dev.jdtech.jellyfin.player.core.controller

/**
 * Pure KMP FFmpeg/mpv audio filter chain builder for Dialogue Boost across Android MPV and Desktop
 * `libmpv` builds (which include `pan`, `equalizer`, `lowshelf`, `highshelf`, `acompressor`,
 * `alimiter`, `aresample`, `aformat`, and `anull`).
 */
object DialogueBoostFilter {
    /** Clamped boost level in `[0, 3]` (`0` = off, `1` = mild, `2` = medium, `3` = strong). */
    fun buildFilterChain(level: Int): String =
        when (level.coerceIn(0, 3)) {
            0 -> ""
            1 ->
                "highshelf=f=2200:t=q:w=0.7:g=2.0," +
                    "equalizer=f=1800:t=q:w=1.2:g=3.0," +
                    "acompressor=threshold=-22dB:ratio=2.5:attack=15:release=180:makeup=2dB," +
                    "alimiter=limit=0.95"
            2 ->
                "lowshelf=f=160:t=q:w=0.7:g=-2.0," +
                    "equalizer=f=2000:t=q:w=1.0:g=5.0," +
                    "acompressor=threshold=-24dB:ratio=3.5:attack=12:release=160:makeup=3.5dB," +
                    "alimiter=limit=0.95"
            else ->
                "lowshelf=f=180:t=q:w=0.7:g=-4.0," +
                    "equalizer=f=2200:t=q:w=0.9:g=7.0," +
                    "highshelf=f=5000:t=q:w=0.7:g=2.5," +
                    "acompressor=threshold=-26dB:ratio=4.5:attack=10:release=150:makeup=5dB," +
                    "alimiter=limit=0.95"
        }
}
