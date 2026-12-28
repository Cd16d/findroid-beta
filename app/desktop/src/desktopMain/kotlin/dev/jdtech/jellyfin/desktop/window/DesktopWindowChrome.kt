package dev.jdtech.jellyfin.desktop.window

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import dev.jdtech.jellyfin.platform.Logger
import java.awt.Cursor
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.Insets
import java.awt.MouseInfo
import java.awt.Point
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.Taskbar
import java.awt.Toolkit
import java.awt.Window
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import javax.swing.JFrame
import javax.swing.SwingUtilities
import kotlin.math.abs
import kotlin.math.roundToInt

private const val WINDOW_LOG_TAG = "DesktopWindow"
private const val DEFAULT_FLOATING_WIDTH = 1360
private const val DEFAULT_FLOATING_HEIGHT = 840
private const val MIN_WINDOW_WIDTH = 640
private const val MIN_WINDOW_HEIGHT = 480

// Windows 11 DWM attributes & values
private const val DWMWA_USE_IMMERSIVE_DARK_MODE = 20
private const val DWMWA_WINDOW_CORNER_PREFERENCE = 33
private const val DWMWCP_DONOTROUND = 1
private const val DWMWCP_ROUND = 2
private const val DWMWCP_ROUNDSMALL = 3

private val ICON_SIZES = listOf(16, 20, 24, 32, 40, 48, 64, 128, 256)

private interface Dwmapi : Library {
    fun DwmSetWindowAttribute(
        hwnd: Pointer,
        dwAttribute: Int,
        pvAttribute: Pointer,
        cbAttribute: Int,
    ): Int
}

private val isWindowsOs: Boolean by lazy {
    System.getProperty("os.name").orEmpty().contains("win", ignoreCase = true)
}

private val dwmapiInstance: Dwmapi? by lazy {
    if (!isWindowsOs) {
        null
    } else {
        runCatching { Native.load("dwmapi", Dwmapi::class.java) }
            .onFailure { Logger.w(WINDOW_LOG_TAG, "Failed to load native dwmapi library", it) }
            .getOrNull()
    }
}

enum class DesktopWindowMode {
    FLOATING,
    MAXIMIZED,
    FULLSCREEN,
}

/** Computes the usable work area of a monitor by subtracting OS taskbar/panel insets. */
fun computeMonitorWorkArea(screenBounds: Rectangle, screenInsets: Insets): Rectangle {
    val width = (screenBounds.width - screenInsets.left - screenInsets.right).coerceAtLeast(1)
    val height = (screenBounds.height - screenInsets.top - screenInsets.bottom).coerceAtLeast(1)
    return Rectangle(
        screenBounds.x + screenInsets.left,
        screenBounds.y + screenInsets.top,
        width,
        height,
    )
}

/** Computes centered initial floating window bounds with breathing room inside [workArea]. */
fun computeInitialFloatingWindowBounds(workArea: Rectangle): Rectangle {
    val targetW =
        DEFAULT_FLOATING_WIDTH.coerceAtMost((workArea.width - 64).coerceAtLeast(MIN_WINDOW_WIDTH))
    val targetH =
        DEFAULT_FLOATING_HEIGHT.coerceAtMost(
            (workArea.height - 48).coerceAtLeast(MIN_WINDOW_HEIGHT),
        )
    val x = workArea.x + ((workArea.width - targetW) / 2).coerceAtLeast(0)
    val y = workArea.y + ((workArea.height - targetH) / 2).coerceAtLeast(0)
    return clampBoundsToWorkArea(Rectangle(x, y, targetW, targetH), workArea)
}

/**
 * Resolves the default initial floating window size and position clamped to the primary monitor's
 * usable work area, falling back safely in headless environments.
 */
fun computeDefaultInitialWindowGeometry(): Pair<DpSize, WindowPosition> = runCatching {
    val gc =
        GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration
    val insets = Toolkit.getDefaultToolkit().getScreenInsets(gc)
    val workArea = computeMonitorWorkArea(gc.bounds, insets)
    val rect = computeInitialFloatingWindowBounds(workArea)
    DpSize(rect.width.dp, rect.height.dp) to WindowPosition.Absolute(rect.x.dp, rect.y.dp)
}
    .getOrElse { DpSize(1280.dp, 760.dp) to WindowPosition.Aligned(Alignment.Center) }

/** Clamps floating window bounds so they fit cleanly inside the target monitor work area. */
fun clampBoundsToWorkArea(
    bounds: Rectangle,
    workArea: Rectangle,
    minWidth: Int = MIN_WINDOW_WIDTH,
    minHeight: Int = MIN_WINDOW_HEIGHT,
): Rectangle {
    val effectiveMinW = minWidth.coerceAtMost(workArea.width.coerceAtLeast(1))
    val effectiveMinH = minHeight.coerceAtMost(workArea.height.coerceAtLeast(1))
    val width = bounds.width.coerceIn(effectiveMinW, workArea.width.coerceAtLeast(effectiveMinW))
    val height = bounds.height.coerceIn(effectiveMinH, workArea.height.coerceAtLeast(effectiveMinH))
    val maxX = (workArea.x + workArea.width - width).coerceAtLeast(workArea.x)
    val maxY = (workArea.y + workArea.height - height).coerceAtLeast(workArea.y)
    val x = bounds.x.coerceIn(workArea.x, maxX)
    val y = bounds.y.coerceIn(workArea.y, maxY)
    return Rectangle(x, y, width, height)
}

/**
 * Computes restored floating bounds when a user drags down from a maximized title bar, preserving
 * the cursor's horizontal ratio inside the restored window.
 */
fun computeDragRestoreBounds(
    cursorScreenX: Int,
    cursorScreenY: Int,
    maximizedBounds: Rectangle,
    floatingBounds: Rectangle,
): Rectangle {
    val maxW = maximizedBounds.width.coerceAtLeast(1)
    val ratio =
        ((cursorScreenX - maximizedBounds.x).toFloat() / maxW.toFloat()).coerceIn(0.15f, 0.85f)
    val newW = floatingBounds.width.coerceAtMost(maxW).coerceAtLeast(1)
    val newH =
        floatingBounds.height.coerceAtMost(maximizedBounds.height.coerceAtLeast(1)).coerceAtLeast(1)
    val newX = (cursorScreenX - (newW * ratio).roundToInt())
    val newY = (cursorScreenY - 20).coerceAtLeast(maximizedBounds.y)
    return Rectangle(newX, newY, newW, newH)
}

/** Pure state machine tracking desktop window mode and saved floating geometry. */
class DesktopWindowStateMachine(
    initialFloatingBounds: Rectangle? = null,
) {
    var mode: DesktopWindowMode = DesktopWindowMode.FLOATING
        private set

    var preFullscreenMode: DesktopWindowMode = DesktopWindowMode.FLOATING
        private set

    var savedFloatingBounds: Rectangle? = initialFloatingBounds?.let(::Rectangle)
        private set

    fun recordFloatingBounds(bounds: Rectangle) {
        if (mode == DesktopWindowMode.FLOATING && bounds.width > 0 && bounds.height > 0) {
            savedFloatingBounds = Rectangle(bounds)
        }
    }

    /**
     * Enters work-area maximize (preserving floating bounds if currently floating). Idempotent when
     * already maximized.
     */
    fun maximize(
        currentBounds: Rectangle,
        workArea: Rectangle,
    ): Pair<DesktopWindowMode, Rectangle> {
        if (
            mode == DesktopWindowMode.FLOATING &&
                currentBounds.width > 0 &&
                currentBounds.height > 0
        ) {
            savedFloatingBounds = Rectangle(currentBounds)
        }
        mode = DesktopWindowMode.MAXIMIZED
        return mode to Rectangle(workArea)
    }

    /**
     * Toggles work-area maximize. If currently fullscreen, exits back to floating. Returns the
     * target bounds to apply for the new mode.
     */
    fun toggleMaximize(
        currentBounds: Rectangle,
        workArea: Rectangle,
    ): Pair<DesktopWindowMode, Rectangle> {
        return when (mode) {
            DesktopWindowMode.FULLSCREEN -> {
                mode = DesktopWindowMode.FLOATING
                preFullscreenMode = DesktopWindowMode.FLOATING
                val restored = resolveRestoredFloatingBounds(workArea)
                mode to restored
            }
            DesktopWindowMode.FLOATING -> {
                if (currentBounds.width > 0 && currentBounds.height > 0) {
                    savedFloatingBounds = Rectangle(currentBounds)
                }
                mode = DesktopWindowMode.MAXIMIZED
                mode to Rectangle(workArea)
            }
            DesktopWindowMode.MAXIMIZED -> {
                mode = DesktopWindowMode.FLOATING
                val restored = resolveRestoredFloatingBounds(workArea)
                mode to restored
            }
        }
    }

    fun enterFullscreen(
        currentBounds: Rectangle,
        monitorBounds: Rectangle,
    ): Pair<DesktopWindowMode, Rectangle> {
        if (mode == DesktopWindowMode.FULLSCREEN) {
            return mode to Rectangle(monitorBounds)
        }
        preFullscreenMode = mode
        if (
            mode == DesktopWindowMode.FLOATING &&
                currentBounds.width > 0 &&
                currentBounds.height > 0
        ) {
            savedFloatingBounds = Rectangle(currentBounds)
        }
        mode = DesktopWindowMode.FULLSCREEN
        return mode to Rectangle(monitorBounds)
    }

    fun exitFullscreen(workArea: Rectangle): Pair<DesktopWindowMode, Rectangle> {
        if (mode != DesktopWindowMode.FULLSCREEN) {
            val bounds =
                if (mode == DesktopWindowMode.MAXIMIZED) {
                    Rectangle(workArea)
                } else {
                    resolveRestoredFloatingBounds(workArea)
                }
            return mode to bounds
        }
        val targetMode =
            if (preFullscreenMode == DesktopWindowMode.MAXIMIZED) {
                DesktopWindowMode.MAXIMIZED
            } else {
                DesktopWindowMode.FLOATING
            }
        mode = targetMode
        val targetBounds =
            if (targetMode == DesktopWindowMode.MAXIMIZED) {
                Rectangle(workArea)
            } else {
                resolveRestoredFloatingBounds(workArea)
            }
        return mode to targetBounds
    }

    fun restoreToFloating(currentBounds: Rectangle, workArea: Rectangle): Rectangle {
        mode = DesktopWindowMode.FLOATING
        preFullscreenMode = DesktopWindowMode.FLOATING
        val hasUsableFloatingBounds =
            currentBounds.width > 0 &&
                currentBounds.height > 0 &&
                (currentBounds.width < workArea.width || currentBounds.height < workArea.height)
        val restored =
            if (hasUsableFloatingBounds) {
                clampBoundsToWorkArea(currentBounds, workArea).also {
                    savedFloatingBounds = Rectangle(it)
                }
            } else {
                resolveRestoredFloatingBounds(workArea)
            }
        return restored
    }

    fun restoreForDragFromMaximized(
        cursorScreenX: Int,
        cursorScreenY: Int,
        maximizedBounds: Rectangle,
    ): Rectangle? {
        if (mode != DesktopWindowMode.MAXIMIZED) return null
        val floating = resolveRestoredFloatingBounds(maximizedBounds)
        val restored =
            computeDragRestoreBounds(
                cursorScreenX = cursorScreenX,
                cursorScreenY = cursorScreenY,
                maximizedBounds = maximizedBounds,
                floatingBounds = floating,
            )
        mode = DesktopWindowMode.FLOATING
        savedFloatingBounds = Rectangle(restored)
        return restored
    }

    private fun resolveRestoredFloatingBounds(workArea: Rectangle): Rectangle {
        val candidate =
            savedFloatingBounds?.takeIf { it.width > 0 && it.height > 0 }
                ?: run {
                    val w = DEFAULT_FLOATING_WIDTH.coerceAtMost(workArea.width.coerceAtLeast(1))
                    val h = DEFAULT_FLOATING_HEIGHT.coerceAtMost(workArea.height.coerceAtLeast(1))
                    val x = workArea.x + ((workArea.width - w) / 2).coerceAtLeast(0)
                    val y = workArea.y + ((workArea.height - h) / 2).coerceAtLeast(0)
                    Rectangle(x, y, w, h)
                }
        return clampBoundsToWorkArea(candidate, workArea)
    }
}

/**
 * Coordinates AWT window bounds, Compose [WindowState], work-area maximize, borderless Windows
 * fullscreen, and title-bar drag-to-restore so Compose never fights AWT geometry updates.
 */
class DesktopWindowController(
    private val window: Window,
    private val windowState: WindowState,
    private val onModeChanged: (DesktopWindowMode) -> Unit,
) {
    private val stateMachine = DesktopWindowStateMachine(initialFloatingBounds = window.bounds)
    private var isApplyingBoundsProgrammatically = false

    var mode: DesktopWindowMode by mutableStateOf(DesktopWindowMode.FLOATING)
        private set

    val isMaximized: Boolean
        get() = mode == DesktopWindowMode.MAXIMIZED

    val isFullscreen: Boolean
        get() = mode == DesktopWindowMode.FULLSCREEN

    val isMaximizedOrFullscreen: Boolean
        get() = mode == DesktopWindowMode.MAXIMIZED || mode == DesktopWindowMode.FULLSCREEN

    private fun currentMonitorBounds(): Rectangle =
        window.graphicsConfiguration?.bounds
            ?: GraphicsEnvironment.getLocalGraphicsEnvironment()
                .defaultScreenDevice
                .defaultConfiguration
                .bounds

    private fun currentWorkArea(): Rectangle {
        val gc =
            window.graphicsConfiguration
                ?: GraphicsEnvironment.getLocalGraphicsEnvironment()
                    .defaultScreenDevice
                    .defaultConfiguration
        val insets = Toolkit.getDefaultToolkit().getScreenInsets(gc)
        return computeMonitorWorkArea(gc.bounds, insets)
    }

    private fun updateMode(newMode: DesktopWindowMode) {
        mode = newMode
        onModeChanged(newMode)
    }

    fun syncResizerForCurrentMode() {
        applyResizerAndCursor(isFloating = stateMachine.mode == DesktopWindowMode.FLOATING)
    }

    private fun applyResizerAndCursor(isFloating: Boolean) {
        // When WindowsNativeWindowChrome is installed, Win32 WM_NCHITTEST handles native border
        // resizing, so keep Compose's undecorated resize strip disabled.
        val useNativeResize = WindowsNativeWindowChrome.isInstalled(window)
        (window as? ComposeWindow)?.undecoratedResizerThickness =
            if (isFloating && !useNativeResize) 5.dp else 0.dp
        if (!isFloating) {
            val defaultCursor = Cursor.getDefaultCursor()
            window.cursor = defaultCursor
            SwingUtilities.invokeLater {
                if (stateMachine.mode != DesktopWindowMode.FLOATING) {
                    window.cursor = defaultCursor
                }
            }
        }
    }

    fun minimize() {
        if (!WindowsNativeWindowChrome.sendSystemCommand(window, SC_MINIMIZE)) {
            windowState.isMinimized = true
        }
    }

    fun syncMaximizedBounds() {
        syncMaximizedBounds(currentWorkArea())
    }

    private fun syncMaximizedBounds(workArea: Rectangle) {
        if (WindowsNativeWindowChrome.isInstalled(window)) {
            (window as? JFrame)?.maximizedBounds = null
            return
        }
        (window as? JFrame)?.maximizedBounds = workArea
    }

    private fun applyMaximizedPlacement(workArea: Rectangle) {
        isApplyingBoundsProgrammatically = true
        try {
            syncMaximizedBounds(workArea)
            applyResizerAndCursor(isFloating = false)
            windowState.placement = WindowPlacement.Maximized
            (window as? Frame)?.let { frame ->
                val state = frame.extendedState
                if ((state and Frame.MAXIMIZED_BOTH) == 0) {
                    frame.extendedState = state or Frame.MAXIMIZED_BOTH
                }
            }
        } finally {
            SwingUtilities.invokeLater { isApplyingBoundsProgrammatically = false }
        }
    }

    private fun scheduleMaximizedBoundsGuard(workArea: Rectangle, context: String) {
        // When WindowsNativeWindowChrome is installed, Win32's native WS_THICKFRAME maximized
        // outer rect (-7,-7) is expected and WM_NCCALCSIZE already clips the client area to
        // rcWork. Calling applyBounds() here disturbs IsZoomed and the restore icon state.
        if (WindowsNativeWindowChrome.isInstalled(window)) return
        SwingUtilities.invokeLater {
            if (stateMachine.mode != DesktopWindowMode.MAXIMIZED) return@invokeLater
            if (
                (window as? Frame)?.let { (it.extendedState and Frame.MAXIMIZED_BOTH) == 0 } == true
            ) {
                return@invokeLater
            }
            val actual = window.bounds
            Logger.d(
                WINDOW_LOG_TAG,
                "Post-$context bounds check: actual=$actual, workArea=$workArea",
            )
            if (actual.height > workArea.height + 2 || actual.width > workArea.width + 2) {
                Logger.d(
                    WINDOW_LOG_TAG,
                    "Snapping oversized maximized bounds ($actual) to work area ($workArea)",
                )
                applyBounds(workArea)
            }
        }
    }

    private fun applyBounds(bounds: Rectangle, clearMaximized: Boolean = false) {
        isApplyingBoundsProgrammatically = true
        try {
            if (clearMaximized) {
                if (windowState.placement != WindowPlacement.Floating) {
                    windowState.placement = WindowPlacement.Floating
                }
                (window as? Frame)?.let { frame ->
                    val state = frame.extendedState
                    if ((state and Frame.MAXIMIZED_BOTH) != 0) {
                        frame.extendedState = state and Frame.MAXIMIZED_BOTH.inv()
                    }
                }
            }
            windowState.position = WindowPosition.Absolute(bounds.x.dp, bounds.y.dp)
            windowState.size = DpSize(bounds.width.dp, bounds.height.dp)
            window.bounds = bounds
        } finally {
            SwingUtilities.invokeLater { isApplyingBoundsProgrammatically = false }
        }
    }

    fun onUserBoundsChanged(newBounds: Rectangle) {
        if (!isApplyingBoundsProgrammatically && stateMachine.mode == DesktopWindowMode.FLOATING) {
            stateMachine.recordFloatingBounds(newBounds)
        }
    }

    fun maximize() {
        if (stateMachine.mode == DesktopWindowMode.MAXIMIZED) return
        val workArea = currentWorkArea()
        val (newMode, _) =
            stateMachine.maximize(
                currentBounds = window.bounds,
                workArea = workArea,
            )
        if (WindowsNativeWindowChrome.sendSystemCommand(window, SC_MAXIMIZE)) {
            applyResizerAndCursor(isFloating = false)
            updateMode(newMode)
        } else {
            applyMaximizedPlacement(workArea)
            updateMode(newMode)
            scheduleMaximizedBoundsGuard(workArea, context = "maximize")
        }
        Logger.d(WINDOW_LOG_TAG, "Maximized window to work area ($workArea)")
    }

    fun onExternalMaximized() {
        if (isApplyingBoundsProgrammatically) return
        val workArea = currentWorkArea()
        syncMaximizedBounds(workArea)
        stateMachine.maximize(currentBounds = window.bounds, workArea = workArea)
        updateMode(DesktopWindowMode.MAXIMIZED)
        applyResizerAndCursor(isFloating = false)
        if (!WindowsNativeWindowChrome.isInstalled(window)) {
            scheduleMaximizedBoundsGuard(workArea, context = "OS maximize")
        }
        Logger.d(WINDOW_LOG_TAG, "Synced OS maximize to work area ($workArea)")
    }

    fun onExternalRestored() {
        if (isApplyingBoundsProgrammatically || stateMachine.mode != DesktopWindowMode.MAXIMIZED) {
            return
        }
        val restored = stateMachine.restoreToFloating(window.bounds, currentWorkArea())
        updateMode(DesktopWindowMode.FLOATING)
        applyResizerAndCursor(isFloating = true)
        Logger.d(WINDOW_LOG_TAG, "Restored from OS maximize -> $restored")
    }

    fun toggleMaximize() {
        val workArea = currentWorkArea()
        val prevMode = stateMachine.mode
        val (newMode, targetBounds) =
            stateMachine.toggleMaximize(
                currentBounds = window.bounds,
                workArea = workArea,
            )
        if (prevMode == DesktopWindowMode.FULLSCREEN) {
            if (isWindowsOs && WindowsNativeWindowChrome.isInstalled(window)) {
                WindowsNativeWindowChrome.setFullscreen(window, false, currentMonitorBounds())
            }
            applyResizerAndCursor(isFloating = true)
            applyBounds(targetBounds, clearMaximized = true)
            updateMode(newMode)
        } else if (newMode == DesktopWindowMode.FLOATING) {
            if (WindowsNativeWindowChrome.sendSystemCommand(window, SC_RESTORE)) {
                applyResizerAndCursor(isFloating = true)
                updateMode(newMode)
            } else {
                applyResizerAndCursor(isFloating = true)
                applyBounds(targetBounds, clearMaximized = true)
                updateMode(newMode)
            }
        } else {
            if (WindowsNativeWindowChrome.sendSystemCommand(window, SC_MAXIMIZE)) {
                applyResizerAndCursor(isFloating = false)
                updateMode(newMode)
            } else {
                applyMaximizedPlacement(workArea)
                updateMode(newMode)
                scheduleMaximizedBoundsGuard(workArea, context = "toggleMaximize")
            }
        }
        Logger.d(
            WINDOW_LOG_TAG,
            "Window mode changed via toggleMaximize -> $newMode ($targetBounds)",
        )
    }

    fun enterFullscreen() {
        if (stateMachine.mode == DesktopWindowMode.FULLSCREEN) return
        val monitorBounds = currentMonitorBounds()
        val (newMode, targetBounds) =
            stateMachine.enterFullscreen(
                currentBounds = window.bounds,
                monitorBounds = monitorBounds,
            )
        if (isWindowsOs) {
            applyResizerAndCursor(isFloating = false)
            if (WindowsNativeWindowChrome.isInstalled(window)) {
                isApplyingBoundsProgrammatically = true
                try {
                    (window as? Frame)?.let { frame ->
                        val state = frame.extendedState
                        if ((state and Frame.MAXIMIZED_BOTH) != 0) {
                            frame.extendedState = state and Frame.MAXIMIZED_BOTH.inv()
                        }
                    }
                    WindowsNativeWindowChrome.setFullscreen(window, true, targetBounds)
                } finally {
                    SwingUtilities.invokeLater { isApplyingBoundsProgrammatically = false }
                }
            } else {
                applyBounds(targetBounds, clearMaximized = true)
            }
        } else {
            applyResizerAndCursor(isFloating = false)
            windowState.placement = WindowPlacement.Fullscreen
        }
        updateMode(newMode)
        Logger.d(WINDOW_LOG_TAG, "Entered fullscreen ($targetBounds)")
    }

    fun exitFullscreen() {
        if (stateMachine.mode != DesktopWindowMode.FULLSCREEN) return
        val workArea = currentWorkArea()
        val (newMode, targetBounds) = stateMachine.exitFullscreen(workArea)
        if (isWindowsOs && WindowsNativeWindowChrome.isInstalled(window)) {
            WindowsNativeWindowChrome.setFullscreen(window, false, currentMonitorBounds())
            if (newMode == DesktopWindowMode.FLOATING) {
                applyResizerAndCursor(isFloating = true)
                applyBounds(targetBounds, clearMaximized = true)
                updateMode(newMode)
            } else {
                applyResizerAndCursor(isFloating = false)
                updateMode(newMode)
                if (!WindowsNativeWindowChrome.sendSystemCommand(window, SC_MAXIMIZE)) {
                    applyMaximizedPlacement(workArea)
                    scheduleMaximizedBoundsGuard(workArea, context = "exitFullscreen")
                }
            }
        } else if (newMode == DesktopWindowMode.FLOATING) {
            applyResizerAndCursor(isFloating = true)
            applyBounds(targetBounds, clearMaximized = true)
            updateMode(newMode)
        } else {
            applyMaximizedPlacement(workArea)
            updateMode(newMode)
            scheduleMaximizedBoundsGuard(workArea, context = "exitFullscreen")
        }
        Logger.d(WINDOW_LOG_TAG, "Exited fullscreen -> $newMode ($targetBounds)")
    }

    fun toggleFullscreen() {
        if (stateMachine.mode == DesktopWindowMode.FULLSCREEN) {
            exitFullscreen()
        } else {
            enterFullscreen()
        }
    }

    fun restoreForDragFromMaximized(cursorScreenX: Int, cursorScreenY: Int): Point? {
        val restored =
            stateMachine.restoreForDragFromMaximized(
                cursorScreenX = cursorScreenX,
                cursorScreenY = cursorScreenY,
                maximizedBounds = window.bounds,
            ) ?: return null
        applyResizerAndCursor(isFloating = true)
        applyBounds(restored, clearMaximized = true)
        updateMode(DesktopWindowMode.FLOATING)
        Logger.d(WINDOW_LOG_TAG, "Restored from maximized on title-bar drag -> $restored")
        return Point(restored.x, restored.y)
    }
}

/**
 * Applies Windows 11 DWM immersive dark mode and rounded/square window corner preferences. Safely
 * no-ops on non-Windows platforms and older Windows builds.
 */
fun applyWindowsWindowAttributes(
    window: Window,
    rounded: Boolean,
    isDarkTheme: Boolean,
    smallCorners: Boolean = false,
) {
    if (!isWindowsOs) return
    val dwm = dwmapiInstance ?: return
    if (!window.isDisplayable) return

    runCatching {
        val hwnd = Native.getWindowPointer(window) ?: return@runCatching

        val darkModeValue = Memory(4).apply { setInt(0, if (isDarkTheme) 1 else 0) }
        val darkHr =
            dwm.DwmSetWindowAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE, darkModeValue, 4)

        val cornerPref =
            when {
                !rounded -> DWMWCP_DONOTROUND
                smallCorners -> DWMWCP_ROUNDSMALL
                else -> DWMWCP_ROUND
            }
        val cornerValue = Memory(4).apply { setInt(0, cornerPref) }
        val cornerHr =
            dwm.DwmSetWindowAttribute(hwnd, DWMWA_WINDOW_CORNER_PREFERENCE, cornerValue, 4)

        Logger.d(
            WINDOW_LOG_TAG,
            "Applied DWM attributes (rounded=$rounded, smallCorners=$smallCorners, dark=$isDarkTheme, " +
                "cornerHr=0x${cornerHr.toString(16)}, darkHr=0x${darkHr.toString(16)})",
        )
    }
        .onFailure { Logger.w(WINDOW_LOG_TAG, "Failed to apply Windows DWM attributes", it) }
}

/** Sets multi-resolution AWT window icons and OS taskbar icon from PNG bytes. */
fun applyDesktopWindowIcon(window: Window, pngBytes: ByteArray) {
    runCatching {
        val source = ImageIO.read(ByteArrayInputStream(pngBytes)) ?: return@runCatching
        val images = ICON_SIZES.map { size ->
            val scaled = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
            val g = scaled.createGraphics()
            try {
                g.setRenderingHint(
                    RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BICUBIC,
                )
                g.setRenderingHint(
                    RenderingHints.KEY_RENDERING,
                    RenderingHints.VALUE_RENDER_QUALITY,
                )
                g.setRenderingHint(
                    RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON,
                )
                g.drawImage(source, 0, 0, size, size, null)
            } finally {
                g.dispose()
            }
            scaled
        }

        SwingUtilities.invokeLater {
            runCatching { window.iconImages = images }
                .onFailure { Logger.w(WINDOW_LOG_TAG, "Failed to set window.iconImages", it) }
        }

        if (Taskbar.isTaskbarSupported()) {
            val taskbar = Taskbar.getTaskbar()
            if (taskbar.isSupported(Taskbar.Feature.ICON_IMAGE)) {
                runCatching { taskbar.iconImage = images.last() }
                    .onFailure {
                        Logger.d(WINDOW_LOG_TAG, "Taskbar icon not supported: ${it.message}")
                    }
            }
        }
        Logger.d(WINDOW_LOG_TAG, "Applied multi-resolution window icon (${images.size} sizes)")
    }
        .onFailure { Logger.w(WINDOW_LOG_TAG, "Failed to decode desktop window icon", it) }
}

/**
 * Reliable frameless window drag & double-click maximize container using unconsumed pointer events
 * and screen-space mouse coordinates (avoiding jitter and child-button conflicts).
 */
@Composable
fun DesktopWindowDragArea(
    window: Window?,
    isDraggable: Boolean = true,
    onDoubleClick: () -> Unit = {},
    onBeginDragFromMaximized: ((Int, Int) -> Point?)? = null,
    onSnapMaximize: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val currentOnDoubleClick by rememberUpdatedState(onDoubleClick)
    val currentOnBeginDragFromMaximized by rememberUpdatedState(onBeginDragFromMaximized)
    val currentOnSnapMaximize by rememberUpdatedState(onSnapMaximize)

    Box(
        modifier =
            modifier.pointerInput(window, isDraggable) {
                if (window == null || !isDraggable) return@pointerInput
                var lastTapTimeMs = 0L
                var lastTapScreenPos: Point? = null

                awaitEachGesture {
                    val down =
                        awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Main)
                    val downMouse = MouseInfo.getPointerInfo()?.location ?: return@awaitEachGesture
                    var startWinLoc = Point(window.location)
                    var startMouse = Point(downMouse)
                    var isDragging = false

                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.isConsumed) break
                        if (!change.pressed) {
                            val upMouse = MouseInfo.getPointerInfo()?.location ?: downMouse
                            if (!isDragging) {
                                val now = System.currentTimeMillis()
                                val prevPos = lastTapScreenPos
                                val isDoubleTap =
                                    prevPos != null &&
                                        now - lastTapTimeMs <= 350L &&
                                        abs(upMouse.x - prevPos.x) <= 10 &&
                                        abs(upMouse.y - prevPos.y) <= 10
                                if (isDoubleTap) {
                                    lastTapTimeMs = 0L
                                    lastTapScreenPos = null
                                    currentOnDoubleClick()
                                } else {
                                    lastTapTimeMs = now
                                    lastTapScreenPos = Point(upMouse)
                                }
                            } else {
                                val snapCallback = currentOnSnapMaximize
                                if (snapCallback != null) {
                                    val targetGc =
                                        GraphicsEnvironment.getLocalGraphicsEnvironment()
                                            .screenDevices
                                            .firstOrNull {
                                                it.defaultConfiguration.bounds.contains(upMouse)
                                            }
                                            ?.defaultConfiguration ?: window.graphicsConfiguration
                                    if (targetGc != null) {
                                        val insets =
                                            Toolkit.getDefaultToolkit().getScreenInsets(targetGc)
                                        val workArea =
                                            computeMonitorWorkArea(targetGc.bounds, insets)
                                        if (upMouse.y <= workArea.y + 2) {
                                            snapCallback()
                                        }
                                    }
                                }
                            }
                            break
                        }

                        val mouse = MouseInfo.getPointerInfo()?.location ?: continue
                        val dx = mouse.x - startMouse.x
                        val dy = mouse.y - startMouse.y

                        if (!isDragging) {
                            if (abs(dx) > 3 || abs(dy) > 3) {
                                isDragging = true
                                lastTapTimeMs = 0L
                                lastTapScreenPos = null
                                if (
                                    isWindowsOs && WindowsNativeWindowChrome.beginNativeDrag(window)
                                ) {
                                    break
                                }
                                val restoredLoc =
                                    currentOnBeginDragFromMaximized?.invoke(mouse.x, mouse.y)
                                if (restoredLoc != null) {
                                    startWinLoc = Point(restoredLoc)
                                    startMouse = Point(mouse)
                                } else {
                                    window.setLocation(startWinLoc.x + dx, startWinLoc.y + dy)
                                }
                            }
                        } else {
                            window.setLocation(startWinLoc.x + dx, startWinLoc.y + dy)
                        }
                    }
                }
            },
    ) {
        content()
    }
}
