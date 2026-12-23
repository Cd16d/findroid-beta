# Findroid Kotlin Multiplatform (KMP) Architecture

This document describes the incremental migration of Findroid to **Kotlin Multiplatform (KMP)** and **Compose Multiplatform (CMP `1.13.0`)**, covering active targets (`:app:phone`, `:app:tv`, `:app:desktop`) and architectural readiness for future **Web** (`:app:web-desktop`, `:app:web-tv`) and **Apple** (`iosArm64`, `macosArm64`) targets.

---

## 1. Module Dependency Graph

```mermaid
flowchart TD
    phone[":app:phone (Android Phone/Tablet)"]
    tv[":app:tv (Android TV)"]
    desktop[":app:desktop (Windows/Linux CMP)"]

    coreUi[":core:ui (KMP + CMP 1.13.0)"]
    setup[":setup (KMP)"]
    film[":modes:film (KMP)"]
    core[":core (KMP)"]
    playerLocal[":player:local (Android)"]
    playerCast[":player:cast (Android)"]
    playerDesktop[":player:desktop (JVM + JNA libmpv)"]
    playerCore[":player:core (KMP)"]
    data[":data (KMP + Room 3 + Ktor)"]
    settings[":settings (KMP + DataStore)"]

    phone --> coreUi
    phone --> setup
    phone --> film
    phone --> playerLocal
    phone --> playerCast
    phone --> core

    tv --> coreUi
    tv --> setup
    tv --> film
    tv --> playerLocal
    tv --> core

    desktop --> coreUi
    desktop --> setup
    desktop --> film
    desktop --> playerDesktop
    desktop --> playerCore
    desktop --> core

    coreUi --> core
    coreUi --> data
    setup --> core
    film --> core
    playerLocal --> playerCore
    playerCast --> playerCore
    playerDesktop --> playerCore
    playerCore --> core
    core --> data
    core --> settings
    data --> settings
```

### Active KMP Modules

| Module | Targets | Key Responsibilities |
| --- | --- | --- |
| `:settings` | `androidLibrary`, `jvm("desktop")` | `AppPreferences` backed by multiplatform `androidx.datastore:datastore-preferences-core`, `AppBuildInfo`, `Constants`, `Preference<T>`. |
| `:data` | `androidLibrary`, `jvm("desktop")` | Room 3 KMP `ServerDatabase` + `ServerDatabaseDao` (`BundledSQLiteDriver` on Desktop), pure domain models/enums, Ktor Client WebSockets/avatars, `HomeCacheStore`, `UserAvatarStore`, `AccountSecurityManager`. |
| `:core` | `androidLibrary`, `jvm("desktop")` | `Downloader` contract (`DownloaderImpl` on Android, coroutine+Ktor `JvmDownloader` on Desktop), `NetworkConnectivity`, `ServerConnectionMonitor`/`ServerConnectionManager`, `UiText`/`UiTextKey`, `MainViewModel`, desktop & Android Koin modules. |
| `:core:ui` | `androidLibrary`, `jvm("desktop")` | Compose Multiplatform `1.13.0` shared theme (`SharedFindroidTheme`, Material 3 tokens, `CentralShapes`, `Spacings`), pure Kotlin BlurHash/HSV color utilities, `FindroidCircularProgressIndicator`, `SteppedSliderTrack`, `SpoilerParticleOverlay`, CMP `UserAvatar`, English-only `composeResources`. |
| `:setup` | `androidLibrary`, `jvm("desktop")` | `SetupRepository` and shared setup ViewModels (`AddServerViewModel`, `ServerAddressesViewModel`, `LoginViewModel`, `ServersViewModel`, `UsersViewModel`, `ProfilePickerViewModel`, settings server/user ViewModels). |
| `:modes:film` | `androidLibrary`, `jvm("desktop")` | `CommonFilmModule`, `VideoMetadataParser`, shared browsing/detail ViewModels (`HomeViewModel`, `AccountViewModel`, `LibraryViewModel`, `CollectionViewModel`, `MovieViewModel`, `ShowViewModel`, `SeasonViewModel`, `EpisodeViewModel`, `PersonViewModel`, `SearchViewModel`, `FavoritesViewModel`, `MediaViewModel`). |
| `:player:core` | `androidLibrary`, `jvm("desktop")` | Pure KMP `PlayerController`, `RemoteSessionController`, `DialogueBoostFilter`, and `SharedJellyfinSessionController` (Jellyfin Sessions REST API in `jvmCommonMain`). |
| `:player:desktop` | JVM (`jvmToolchain(17)`) | Pure Kotlin/JNA `libmpv` bindings (`MpvNativeLibrary`, `MpvNativeLoader`, `DesktopMpvPlayerController`) using `--wid` AWT `Canvas` embedding. |
| `:app:desktop` | JVM (`jvm("desktop")`) | Borderless Compose Desktop app for Windows and Linux with integrated header controls, collapsible sidebar, bottom-left tablet-style `AccountMenu`, two-pane modal Settings, remote-only `CastMiniPlayer`/`CastExpandedSidePanel` (Arrow/WASD D-pad), in-window `libmpv` player, floating PiP window, and self-contained `libmpv` bundling (`:app:desktop:prepareLibmpv`). |

---

## 2. Source-Set Hierarchy & Purity Guardrails

All KMP library modules omit `applyDefaultHierarchyTemplate()` when defining a manual intermediate source set to avoid KSP2 analysis conflicts:

```
commonMain   (100% pure Kotlin — zero java.*, javax.*, android.*, okhttp3.*, timber.*, org.jellyfin.sdk.*)
  └── jvmCommonMain   (shared Android + Desktop JVM: jellyfin-core, OkHttp, JUnit/MockK in jvmCommonTest)
        ├── androidMain   (Android Context, WorkManager, ExoPlayer, Media3, Cast, dynamic colors, Android R)
        └── desktopMain   (BundledSQLiteDriver, Slf4j, JvmDownloader, DesktopPlatformPaths, Swing/JNA)
```

- **Static Purity Guarantee:** All 199 `.kt` files across `src/commonMain/kotlin` in `:settings`, `:data`, `:core`, `:core:ui`, `:setup`, `:modes:film`, and `:player:core` contain **0 forbidden imports** matching `^\s*import\s+(java\.|javax\.|android\.|okhttp3\.|timber\.|org\.jellyfin\.sdk\.)`.
- **Platform Bridges:** Pure delegate bridges (`JvmPlatformBridges.install()` in `:data`) keep `commonMain` free of platform-specific `expect`/`actual` explosion inside intermediate source sets.
- **Boundary Safety:** All `java.util.UUID` ↔ `kotlin.uuid.Uuid` conversions use bit-exact `Uuid.fromLongs(msb, lsb)` / `toLongs { msb, lsb -> UUID(msb, lsb) }`.
- **SDK Isolation:** `org.jellyfin.sdk:jellyfin-core:1.9.4` (JVM/Android OkHttp only) resides strictly in `jvmCommonMain` behind pure repository/API interfaces in `commonMain`.

---

## 3. Dependency Injection, Persistence & Networking

- **DI (Koin Multiplatform `4.2.2`):** Hilt/Dagger and `javax.inject` are completely removed. Each target composes its Koin graph from shared KMP modules (`commonFilmModule`, `jvmSetupModule`) plus platform modules (`android` modules vs `desktopAppModule`, `desktopCoreModule`, `desktopPlayerCoreModule`, `desktopPlayerModule`).
- **Preferences (DataStore KMP `1.3.0`):** `AppPreferences` runs on `androidx.datastore:datastore-preferences-core` across Android (with `SharedPreferencesMigration`) and Desktop (local config file under `PlatformPaths.configDir`).
- **Database (Room 3 KMP `3.0.3`):** Entities, DAOs (all `suspend` or `Flow<T>`), converters, and migrations live in `commonMain`. Android uses the platform SQLite driver; Desktop uses `BundledSQLiteDriver` (`androidx.sqlite:sqlite-bundled:2.7.1`).
- **Networking (Ktor Client `3.6.3`):** Ktor handles WebSocket events, avatar downloads, and streaming downloads in `JvmDownloader` (`Range` resume support, zero `WorkManager`). On Android/Desktop it runs on `ktor-client-okhttp`.

---

## 4. Media & Remote Playback Architecture

### Local Playback (`PlayerController`)
- `commonMain` defines `PlayerController`, `PlayerState`, `MediaPlaybackRequest`, `AspectRatioMode` (`FIT`, `CROP`, `STRETCH`), `PlaybackStatus`, `PlayerTrackInfo`, `PlayerChapterInfo`, `PlayerSegmentInfo`, `PlayerStatsInfo`, and pure FFmpeg `DialogueBoostFilter`.
- **Android (`:player:local`):** `AndroidPlayerController` wraps the existing `PlayerViewModel` (ExoPlayer + `libmpv` AAR) with zero UX regressions.
- **Desktop (`:player:desktop`):** `DesktopMpvPlayerController` binds `libmpv` via JNA (`net.java.dev.jna:jna:5.18.1`), configures `vo=gpu-next`, `hwdec=auto-safe`, `target-colorspace-hint=yes` (HDR), and embeds into an AWT `Canvas` via `--wid` inside Compose Desktop `SwingPanel`. Detaching/re-attaching the canvas between the in-window player and the floating borderless Picture-in-Picture window preserves uninterrupted playback.

### Remote Playback (`RemoteSessionController`)
- `SharedJellyfinSessionController` in `:player:core` (`jvmCommonMain`) polls and controls Jellyfin Sessions REST API (`/Sessions`, `/Sessions/{id}/Playing`, `/Sessions/{id}/Command`).
- Android retains Google Cast integration in `:player:cast` for `proprietary` builds.
- Desktop renders `DesktopCastMiniPlayer` and the expandable `400.dp` `DesktopCastExpandedSidePanel` **only when a remote session is active**, including a pure-Compose 5-piece annular-sector D-pad controllable via mouse, Arrow keys (`↑`/`↓`/`←`/`→`), or `WASD` (`Enter`/`Space` Select, `Backspace` Back, `H` Home).

---

## 5. Self-Contained Desktop `libmpv` Bundling

`:app:desktop:prepareLibmpv` stages native binaries into `app/desktop/build/libmpv-resources/` (wired to `compose.desktop.application.nativeDistributions.appResourcesRootDir`):

- **Windows:** Downloads and caches the pinned `shinchiro/mpv-winbuild-cmake` release (`20261210`, `mpv-dev-x86_64-20261210-git-afd386480c.7z`), verifies SHA-256 (`9f7cb0c52e4e1297aa5ab2e33fe59273b81646a8d93b9361042d8d4c875d3af5`), extracts `libmpv-2.dll` using Windows `bsdtar` (falling back to `7z`), and stages it under `windows/libmpv-2.dll`.
- **Linux:** Copies `libmpv.so.2` from `-Pfindroid.libmpv.linuxPath` or standard system paths (`/usr/lib/x86_64-linux-gnu/libmpv.so.2`, `/usr/lib/libmpv.so.2`) into `linux/libmpv.so.2` for self-contained `.AppImage` bundling (alongside `.deb` packaging with `libmpv2` installed).
- `MpvNativeLoader` prioritizes `compose.application.resources.dir` before falling back to OS library search paths.

---

## 6. Future Targets Architecture (Planned, Not Yet Implemented)

### 6.1 `:app:web-desktop` (Modern Desktop Browsers)
- **Target:** Compose Multiplatform **`wasmJs`** (with **`js`** fallback for older browsers).
- **UI & Logic:** Reuses `:core:ui`, `:settings`, `:data`, `:core`, `:setup`, `:modes:film`, and `:player:core` unchanged.
- **Networking & Storage:** Ktor `Js`/`Wasm` client engine, IndexedDB/OPFS or `localStorage`-backed preferences & cache adapters replacing SQLite/DataStore via Koin.
- **Player:** `Html5PlayerController : PlayerController` backed by `<video>` + `hls.js` (with native HLS detection and Jellyfin transcoding fallback).

### 6.2 `:app:web-tv` (Smart TVs — Approach B for Legacy Chromium)
Smart TVs such as **Samsung Tizen 4+** and **LG webOS 4+** ship older Chromium engines (**Chromium 53–79**) that lack WasmGC, WebGL2, and sufficient GPU/RAM headroom for Skiko canvas rendering.

To guarantee smooth 60 fps D-pad navigation and broad compatibility on legacy TVs without sacrificing visual fidelity:

1. **Shared KMP Logic in Kotlin/JS (ES2015):** Compile `:settings`, `:data`, `:core`, `:setup`, `:modes:film`, and `:player:core` to lightweight **Kotlin/JS (ES2015)** using Ktor's JS engine and lightweight key-value/IndexedDB persistence. Zero Skiko, zero WebGL, zero WasmGC overhead.
2. **Lightweight Native HTML/CSS DOM UI (`Compose HTML`):** Render the TV UI with native DOM elements driven by `Compose HTML` (JetBrains Compose runtime + HTML/CSS), faithfully mirroring Findroid TV's Material 3 color tokens, shapes, typography, and focus rings from `:core:ui`. Avoid `androidx.tv.material3` inside shared modules.
3. **Hardware-Accelerated Video Hole-Punching:** Implement `PlayerController` against native Smart TV playback engines:
   - **`TizenAvPlayController`** using Samsung `webapis.avplay` behind a transparent DOM viewport.
   - **`WebOsMediaController`** using LG webOS `<video>` / Luna media pipeline with hardware-decoded HDR/HEVC support.
4. **Remote Control & Spatial Navigation:** Map Smart TV key codes (`Arrow*`, `Enter`, `Return`/`Back`, media keys) to the same spatial focus model and Jellyfin remote-control command contract (`FindroidRemoteCommand`) already exposed by `:player:core`.

### 6.3 Apple Targets (`iosArm64` / `macosArm64`)
- **Networking:** Ktor `Darwin` client engine (`ktor-client-darwin`).
- **Persistence:** Room 3 KMP with `BundledSQLiteDriver` + multiplatform DataStore `datastore-preferences-core`.
- **UI:** Reuse Compose Multiplatform `:core:ui` directly or wrap shared ViewModels in SwiftUI.
- **Player:** Implement `PlayerController` via `MPVKit` (for full format/ASS/HDR parity) or native `AVPlayer`.
