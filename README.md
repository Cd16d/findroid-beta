![Findroid banner](images/findroid-banner.png)

# Findroid - Beta
![GitHub release (with filter)](https://img.shields.io/github/v/release/jarnedemeulemeester/findroid?style=for-the-badge)
![GitHub repo stars](https://img.shields.io/github/stars/jarnedemeulemeester/findroid?style=for-the-badge)
![GitHub issues](https://img.shields.io/github/issues/jarnedemeulemeester/findroid?style=for-the-badge)
![GitHub pull requests](https://img.shields.io/github/issues-pr/jarnedemeulemeester/findroid?style=for-the-badge)
![GitHub all releases](https://img.shields.io/github/downloads/jarnedemeulemeester/findroid/total?style=for-the-badge)
![GitHub](https://img.shields.io/github/license/jarnedemeulemeester/findroid?style=for-the-badge)

> [!IMPORTANT]
> **Beta Release & Notice:**
> This repository contains a Beta release designed to test potential new features, updated user interfaces, and architectural redesigns for Findroid.
>
> 🤖 **AI Assistance Disclaimer:**
> Artificial Intelligence tools were utilized during the development, refactoring, and documentation of these new features. While all code has undergone static analysis, formatting checks (`ktfmt`), and automated build verifications, unexpected issues may arise. If you encounter any bugs, please report them directly to the [GitHub repository issue tracker](https://github.com/Cd16d/findroid/issues).

Findroid is third-party Android application for Jellyfin that provides a native user interface to browse and play movies and series.

I am developing this application in my spare time.

**This project is in its early stages so expect bugs.**

[<img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" alt="Get it on Google Play" height="80">](https://play.google.com/store/apps/details?id=dev.jdtech.jellyfin)
[<img src="https://user-images.githubusercontent.com/32322857/219019331-027a6775-7362-44bb-a026-281f71e9b37b.png" alt="Available at Amazon Appstore" height="80">](https://www.amazon.com/gp/product/B0BTWC8DNZ)
[<img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="80">](https://f-droid.org/packages/dev.jdtech.jellyfin)
[<img src="https://gitlab.com/IzzyOnDroid/repo/-/raw/master/assets/IzzyOnDroid.png" alt="Get it on IzzyOnDroid" height="80">](https://apt.izzysoft.de/fdroid/index/apk/dev.jdtech.jellyfin)

## Screenshots
| Home                                | Library                             | Movie                           | Season                            | Episode                             |
|-------------------------------------|-------------------------------------|---------------------------------|-----------------------------------|-------------------------------------|
| ![Home](fastlane/metadata/android/en-US/images/phoneScreenshots/1_en-US.png) | ![Library](fastlane/metadata/android/en-US/images/phoneScreenshots/2_en-US.png) | ![Movie](fastlane/metadata/android/en-US/images/phoneScreenshots/3_en-US.png) | ![Season](fastlane/metadata/android/en-US/images/phoneScreenshots/4_en-US.png) | ![Episode](fastlane/metadata/android/en-US/images/phoneScreenshots/5_en-US.png) |

## Features
- Completely native interface
- Supported media items: movies, series, seasons, episodes 
  - Direct play only, (no transcoding)
- Offline playback / downloads
- ExoPlayer
  - Video codecs: H.263, H.264, H.265, VP8, VP9, AV1 
    - Support depends on Android device
  - Audio codecs: Vorbis, Opus, FLAC, ALAC, PCM, MP3, AAC, AC-3, E-AC-3, DTS, DTS-HD, TrueHD 
    - Support provided by ExoPlayer FFmpeg extension
  - Subtitle codecs: SRT, VTT, SSA/ASS, PGSSUB
    - SSA/ASS has limited styling support see [this issue](https://github.com/google/ExoPlayer/issues/8435)
- mpv
  - Container formats: mkv, mov, mp4, avi
  - Video codecs: H.264, H.265, H.266, VP8, VP9, AV1
  - Audio codecs: Opus, FLAC, MP3, AAC, AC-3, E-AC-3, TrueHD, DTS, DTS-HD
  - Subtitle codecs: SRT, VTT, SSA/ASS, DVDSUB
  - Optionally force software decoding when hardware decoding has issues.
- Picture-in-picture mode
- Media chapters
  - Timeline markers
  - Chapter navigation gestures
- Trickplay (requires Jellyfin 10.9 or higher)
- Media segments (requires Jellyfin 10.10 or higher)
  - Skip button
  - Auto skip

### ✨ New - Beta only

> [!TIP]
> **Highlight — Native 10-bit HDR Support in mpv:** Findroid Beta now supports native 10-bit HDR10 and HLG playback in `mpv` (using `vo=gpu-next`, `libplacebo`, and OpenGL ES EGL with SMPTE ST 2086 metadata and automatic HLG-to-PQ fallback), alongside native BT.2020 PQ HDR Ambient Mode.

- **Native 10-bit HDR Playback (mpv & Ambient Mode)**
  - Native 10-bit HDR10 & HLG output in mpv (`vo=gpu-next` + `libplacebo` OpenGL ES EGL pipeline with zero-copy hardware decoding and automatic HLG-to-PQ fallback)
  - mpv enabled as the default video player backend
  - Native BT.2020 PQ HDR Ambient Mode background rendering (with automatic SDR fallback and TV full-screen bypass)
  - Live `Video Output` dynamic-range telemetry (`SDR`, `HDR10`, `HLG`, `Tone-mapped SDR`) in Playback Info on Phone & TV

- **Phone Player Redesign**
  - Modern Jetpack Compose player UI with custom progress bar
  - Native HDR (BT.2020 PQ) & SDR Ambient mode background effect with smooth transitions
  - Sleep timer picker
  - Playback speed selector & audio dialogue boost
  - Aspect ratio selector & subtitle synchronization controls
  - Chapters list & cross-season episode queue traversal with background episode runway
  - Interactive in-player media info and collections navigation
- **Android TV**
  - Redesigned TV home carousel and main screen navigation
  - Dedicated TV video player controls layout with D-Pad scrubbing, chapter pills, and settings panel
  - TV screensaver
  - Quick connect screen as default login
- **Navigation, Home & Adaptive UI**
  - Redesigned adaptive Home hero carousel (infinite scroll, live interpolated BlurHash ambient glow, harmonized card accents, ClearLogos, IMDb/Rotten Tomatoes badges, quick Favorite toggle, and auto-scroll progress indicator)
  - Unified full-width floating app header with server identity, account menu, and linear scroll scrim (Phone & Tablet)
  - Persistent adaptive navigation rail and hide-on-scroll bottom bar
  - Adaptive two-pane Settings layout for tablets and foldables
  - SWR home caching, double-buffered carousel prefetching, and smooth row animations
- **Transcode support**
- **Advanced Search & Filtering**
  - Added Search screen
  - Filter chips and bottom sheet
- **Anti-Spoiler Mode**
  - Particle mask over episode titles, thumbnails, and descriptions to prevent spoilers
  - Interactive press-and-hold reveal gestures
  - Phone and TV anti-spoiler mode
- **Offline Playback & Download Presets**
  - Redesigned Downloads page
  - Resumable direct-stream downloads powered by OkHttp 3
  - Foreground download service with persistent progress notifications
  - Multi-storage volume management (internal storage & SD card)
  - **Alpha:**
    - Smart Downloads
    - Transcode downloads
- **Google Cast (Chromecast)**
  - Cast Button and mini player
  - Expanded Cast player with:
    - scrubbing timeline
    - chapter dialog
    - track/subtitle selector
    - volume controls
  - Chromecast video quality selection with transcode bitrate capping and separate Wi-Fi/mobile defaults
- **Jellyfin Remote Sessions (Play On)**
  - Unified *Play On* device picker combining Google Cast devices and Jellyfin client sessions (also available on the Libre build)
  - Remote mini player and expanded remote controller (play/pause, seek, volume, audio and subtitle tracks)
  - Findroid (Phone & TV) can be remote-controlled from other Jellyfin clients via a persistent WebSocket connection
- **Jellyfin SyncPlay**
  - Real-time group playback synchronization across Phone, TV, ExoPlayer, and mpv
  - Low-latency clock synchronization and sub-10 ms SpeedToSync drift correction
  - WebSocket connection status indicator and automatic reconnect recovery
- **Media Segment & Skip Configuration**
  - Custom segment skip actions
  - Configurable color for segments
- **Multi-Part Video support**
- **Blur hash Image placeholders**
  - blur hash image placeholders
  - exact dimension image requests from the Jellyfin server
- **Profiles, Account & Connection Management**
  - Startup *"Who's watching?"* profile picker and multi-server switcher (Phone, Tablet & TV)
  - User account menu with Quick Connect authentication and fast profile switching
  - Account Management screen (profile photo upload & crop, password change, sign-out)
  - Per-account device lock (PIN & biometric unlock with responsive two-column landscape layout on mobile, PIN or D-pad passkey on TV)
  - Multi-address server fallback with automatic offline mode and network endpoint settings

## Planned features
- Android TV - Search feature

## Translating
[JDTech Weblate](https://weblate.jdtech.dev) is a self-hosted instance of Weblate where you can translate this project and future projects of mine.

## Questions?
We have a [Discord server](https://discord.gg/tg5VvTFwTV) to discuss future development or ask general questions.

## License
This project is licensed under [GPLv3](LICENSE).

The logo is a combination of the Jellyfin logo and the Android robot.

The Android robot is reproduced or modified from work created and shared by Google and used according to terms described in the Creative Commons 3.0 Attribution License.

Android is a trademark of Google LLC.

Google Play and the Google Play logo are trademarks of Google LLC.
