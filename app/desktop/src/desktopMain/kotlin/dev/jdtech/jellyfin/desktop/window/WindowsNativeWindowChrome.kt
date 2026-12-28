package dev.jdtech.jellyfin.desktop.window

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import dev.jdtech.jellyfin.platform.Logger
import java.awt.Rectangle
import java.awt.Window
import java.util.concurrent.ConcurrentHashMap

private const val NATIVE_CHROME_TAG = "WindowsNativeChrome"

// Window long indices
private const val GWL_STYLE = -16
private const val GWLP_WNDPROC = -4

// Window styles
private const val WS_CAPTION = 0x00C00000
private const val WS_THICKFRAME = 0x00040000
private const val WS_MINIMIZEBOX = 0x00020000
private const val WS_MAXIMIZEBOX = 0x00010000
private const val WS_SYSMENU = 0x00080000
private const val WS_VISIBLE = 0x10000000
private const val WS_POPUP = 0x80000000.toInt()

// Window messages
private const val WM_GETMINMAXINFO = 0x0024
private const val WM_NCCALCSIZE = 0x0083
private const val WM_NCHITTEST = 0x0084
private const val WM_NCACTIVATE = 0x0086
private const val WM_NCLBUTTONDOWN = 0x00A1
private const val WM_SYSCOMMAND = 0x0112
private const val WM_APP_BEGIN_DRAG = 0x8001

// Hit test codes
private const val HTCAPTION = 2
private const val HTLEFT = 10
private const val HTRIGHT = 11
private const val HTTOP = 12
private const val HTTOPLEFT = 13
private const val HTTOPRIGHT = 14
private const val HTBOTTOM = 15
private const val HTBOTTOMLEFT = 16
private const val HTBOTTOMRIGHT = 17

// System commands (public so DesktopWindowController uses the exact constants)
internal const val SC_MOVE = 0xF010
internal const val SC_MINIMIZE = 0xF020
internal const val SC_MAXIMIZE = 0xF030
internal const val SC_RESTORE = 0xF120

// SetWindowPos flags
private const val SWP_NOSIZE = 0x0001
private const val SWP_NOMOVE = 0x0002
private const val SWP_NOZORDER = 0x0004
private const val SWP_NOACTIVATE = 0x0010
private const val SWP_FRAMECHANGED = 0x0020

// Monitor lookup flag
private const val MONITOR_DEFAULTTONEAREST = 2

// Minimum logical window dimensions (matches DesktopWindowChrome.kt; enables half-screen snap)
private const val MIN_LOGICAL_WIDTH = 640
private const val MIN_LOGICAL_HEIGHT = 480

private interface User32Ext : StdCallLibrary {
    fun interface WndProcCallback : StdCallLibrary.StdCallCallback {
        fun callback(hwnd: Pointer, uMsg: Int, wParam: Long, lParam: Long): Long
    }

    fun GetWindowLongPtrW(hWnd: Pointer, nIndex: Int): Long

    fun SetWindowLongPtrW(hWnd: Pointer, nIndex: Int, dwNewLong: Long): Long

    fun SetWindowLongPtrW(hWnd: Pointer, nIndex: Int, wndProc: WndProcCallback): Long

    fun CallWindowProcW(
        lpPrevWndFunc: Long,
        hWnd: Pointer,
        msg: Int,
        wParam: Long,
        lParam: Long,
    ): Long

    fun DefWindowProcW(hWnd: Pointer, msg: Int, wParam: Long, lParam: Long): Long

    fun SetWindowPos(
        hWnd: Pointer,
        hWndInsertAfter: Pointer?,
        x: Int,
        y: Int,
        cx: Int,
        cy: Int,
        uFlags: Int,
    ): Boolean

    fun IsZoomed(hWnd: Pointer): Boolean

    fun GetWindowRect(hWnd: Pointer, lpRect: IntArray): Boolean

    fun GetCursorPos(lpPoint: IntArray): Boolean

    fun ReleaseCapture(): Boolean

    fun PostMessageW(hWnd: Pointer, msg: Int, wParam: Long, lParam: Long): Boolean

    fun MonitorFromWindow(hWnd: Pointer, dwFlags: Int): Pointer?

    fun GetMonitorInfoW(hMonitor: Pointer, lpmi: Pointer): Boolean

    fun GetDpiForWindow(hWnd: Pointer): Int
}

@Structure.FieldOrder("cxLeftWidth", "cxRightWidth", "cyTopHeight", "cyBottomHeight")
class WinMargins(
    @JvmField var cxLeftWidth: Int = 0,
    @JvmField var cxRightWidth: Int = 0,
    @JvmField var cyTopHeight: Int = 0,
    @JvmField var cyBottomHeight: Int = 0,
) : Structure()

private interface DwmapiExt : StdCallLibrary {
    fun DwmExtendFrameIntoClientArea(hWnd: Pointer, pMarInset: WinMargins): Int
}

private val isSupportedWindows64: Boolean by lazy {
    System.getProperty("os.name").orEmpty().contains("win", ignoreCase = true) &&
        Native.POINTER_SIZE == 8
}

private val user32: User32Ext? by lazy {
    if (!isSupportedWindows64) null
    else {
        runCatching {
            Native.load("user32", User32Ext::class.java, W32APIOptions.UNICODE_OPTIONS)
        }
            .onFailure { Logger.w(NATIVE_CHROME_TAG, "Failed to load user32", it) }
            .getOrNull()
    }
}

private val dwmapiExt: DwmapiExt? by lazy {
    if (!isSupportedWindows64) null
    else {
        runCatching {
            Native.load("dwmapi", DwmapiExt::class.java, W32APIOptions.UNICODE_OPTIONS)
        }
            .onFailure { Logger.w(NATIVE_CHROME_TAG, "Failed to load dwmapi", it) }
            .getOrNull()
    }
}

/**
 * Installs a lightweight Win32 `WndProc` hook on undecorated Compose Desktop windows on Windows x64
 * so Aero Snap ghost previews, native drag-from-maximized, native resize borders, and smooth DWM
 * minimize/maximize/restore animations all work identically to standard Windows apps while painting
 * zero native title bar chrome.
 */
object WindowsNativeWindowChrome {
    private data class InstalledHook(
        val hwnd: Pointer,
        val originalWndProc: Long,
        val callback: User32Ext.WndProcCallback,
        val originalStyle: Long,
        val isFullscreenProvider: () -> Boolean,
    )

    private val hooks = ConcurrentHashMap<Long, InstalledHook>()

    private fun resolveHwnd(window: Window): Pointer? {
        if (!isSupportedWindows64 || !window.isDisplayable) return null
        return runCatching { Native.getWindowPointer(window) }.getOrNull()
    }

    private fun dpiFor(u32: User32Ext, hwnd: Pointer): Int = runCatching {
        u32.GetDpiForWindow(hwnd)
    }
        .getOrDefault(96)
        .coerceAtLeast(96)

    private fun borderlessSnapStyle(baseStyle: Long): Long =
        (baseStyle or
            WS_CAPTION.toLong() or
            WS_THICKFRAME.toLong() or
            WS_MAXIMIZEBOX.toLong() or
            WS_MINIMIZEBOX.toLong() or
            WS_SYSMENU.toLong()) and WS_POPUP.toLong().inv()

    fun isInstalled(window: Window): Boolean {
        val hwnd = resolveHwnd(window) ?: return false
        return hooks.containsKey(Pointer.nativeValue(hwnd))
    }

    fun install(window: Window, isFullscreenProvider: () -> Boolean): Boolean {
        val u32 = user32 ?: return false
        val hwnd = resolveHwnd(window) ?: return false
        val key = Pointer.nativeValue(hwnd)
        if (hooks.containsKey(key)) return true

        return runCatching {
                val origStyle = u32.GetWindowLongPtrW(hwnd, GWL_STYLE)
                val newStyle = borderlessSnapStyle(origStyle)
                u32.SetWindowLongPtrW(hwnd, GWL_STYLE, newStyle)

                val origProc = u32.GetWindowLongPtrW(hwnd, GWLP_WNDPROC)
                if (origProc == 0L) return@runCatching false

                val callback = User32Ext.WndProcCallback { msgHwnd, uMsg, wParam, lParam ->
                    try {
                        handleMessage(
                            u32 = u32,
                            hwnd = msgHwnd,
                            origProc = origProc,
                            uMsg = uMsg,
                            wParam = wParam,
                            lParam = lParam,
                            isFullscreen = isFullscreenProvider(),
                        )
                    } catch (t: Throwable) {
                        u32.CallWindowProcW(origProc, msgHwnd, uMsg, wParam, lParam)
                    }
                }

                val prev = u32.SetWindowLongPtrW(hwnd, GWLP_WNDPROC, callback)
                if (prev == 0L) return@runCatching false

                hooks[key] =
                    InstalledHook(
                        hwnd = hwnd,
                        originalWndProc = origProc,
                        callback = callback,
                        originalStyle = origStyle,
                        isFullscreenProvider = isFullscreenProvider,
                    )

                // Subtle bottom 1px DWM glass margin preserves drop shadows & smooth DWM
                // animations.
                dwmapiExt?.DwmExtendFrameIntoClientArea(hwnd, WinMargins(0, 0, 0, 1))
                u32.SetWindowPos(
                    hwnd,
                    null,
                    0,
                    0,
                    0,
                    0,
                    SWP_FRAMECHANGED or SWP_NOMOVE or SWP_NOSIZE or SWP_NOZORDER or SWP_NOACTIVATE,
                )
                Logger.i(
                    NATIVE_CHROME_TAG,
                    "Installed native Windows snap/animation hook (hwnd=$key)",
                )
                true
            }
            .onFailure {
                Logger.w(NATIVE_CHROME_TAG, "Failed to install native Windows chrome hook", it)
            }
            .getOrDefault(false)
    }

    fun uninstall(window: Window) {
        val u32 = user32 ?: return
        val hwnd = runCatching { Native.getWindowPointer(window) }.getOrNull() ?: return
        val key = Pointer.nativeValue(hwnd)
        val hook = hooks.remove(key) ?: return
        runCatching {
            u32.SetWindowLongPtrW(hook.hwnd, GWLP_WNDPROC, hook.originalWndProc)
            u32.SetWindowLongPtrW(hook.hwnd, GWL_STYLE, hook.originalStyle)
            Logger.d(NATIVE_CHROME_TAG, "Uninstalled native Windows chrome hook (hwnd=$key)")
        }
    }

    fun beginNativeDrag(window: Window): Boolean {
        val u32 = user32 ?: return false
        val hwnd = resolveHwnd(window) ?: return false
        if (!hooks.containsKey(Pointer.nativeValue(hwnd))) return false
        return runCatching {
                val pt = IntArray(2)
                if (!u32.GetCursorPos(pt)) return@runCatching false
                val lParam = ((pt[1] and 0xFFFF) shl 16) or (pt[0] and 0xFFFF)
                // ReleaseCapture() only affects the calling thread, so dispatch drag initiation
                // onto the AWT-Windows thread that owns SunAwtFrame and SunAwtCanvas.
                u32.PostMessageW(hwnd, WM_APP_BEGIN_DRAG, 0L, lParam.toLong())
            }
            .getOrDefault(false)
    }

    fun sendSystemCommand(window: Window, command: Int): Boolean {
        val u32 = user32 ?: return false
        val hwnd = resolveHwnd(window) ?: return false
        if (!hooks.containsKey(Pointer.nativeValue(hwnd))) return false
        return runCatching { u32.PostMessageW(hwnd, WM_SYSCOMMAND, command.toLong(), 0L) }
            .getOrDefault(false)
    }

    fun setFullscreen(window: Window, fullscreen: Boolean, monitorBounds: Rectangle): Boolean {
        val u32 = user32 ?: return false
        val hwnd = resolveHwnd(window) ?: return false
        val hook = hooks[Pointer.nativeValue(hwnd)] ?: return false
        return runCatching {
                if (fullscreen) {
                    val style = u32.GetWindowLongPtrW(hwnd, GWL_STYLE)
                    val fsStyle =
                        (style and
                            (WS_CAPTION.toLong() or
                                    WS_THICKFRAME.toLong() or
                                    WS_MINIMIZEBOX.toLong() or
                                    WS_MAXIMIZEBOX.toLong())
                                .inv()) or WS_POPUP.toLong()
                    u32.SetWindowLongPtrW(hwnd, GWL_STYLE, fsStyle)
                    val dpiScale = dpiFor(u32, hwnd) / 96.0
                    val px = (monitorBounds.x * dpiScale).toInt()
                    val py = (monitorBounds.y * dpiScale).toInt()
                    val pw = (monitorBounds.width * dpiScale).toInt()
                    val ph = (monitorBounds.height * dpiScale).toInt()
                    u32.SetWindowPos(
                        hwnd,
                        null,
                        px,
                        py,
                        pw,
                        ph,
                        SWP_FRAMECHANGED or SWP_NOZORDER or SWP_NOACTIVATE,
                    )
                } else {
                    val currentStyle = u32.GetWindowLongPtrW(hwnd, GWL_STYLE)
                    val restoredStyle =
                        borderlessSnapStyle(hook.originalStyle) or
                            (currentStyle and WS_VISIBLE.toLong())
                    u32.SetWindowLongPtrW(hwnd, GWL_STYLE, restoredStyle)
                    dwmapiExt?.DwmExtendFrameIntoClientArea(hwnd, WinMargins(0, 0, 0, 1))
                    u32.SetWindowPos(
                        hwnd,
                        null,
                        0,
                        0,
                        0,
                        0,
                        SWP_FRAMECHANGED or
                            SWP_NOMOVE or
                            SWP_NOSIZE or
                            SWP_NOZORDER or
                            SWP_NOACTIVATE,
                    )
                }
                true
            }
            .onFailure { Logger.w(NATIVE_CHROME_TAG, "Failed to toggle native fullscreen", it) }
            .getOrDefault(false)
    }

    private fun handleMessage(
        u32: User32Ext,
        hwnd: Pointer,
        origProc: Long,
        uMsg: Int,
        wParam: Long,
        lParam: Long,
        isFullscreen: Boolean,
    ): Long {
        return when (uMsg) {
            WM_NCCALCSIZE -> {
                if (wParam != 0L && lParam != 0L) {
                    if (!isFullscreen && u32.IsZoomed(hwnd)) {
                        applyMaximizedWorkArea(u32, hwnd, Pointer(lParam))
                    }
                    0L
                } else {
                    0L
                }
            }
            WM_NCACTIVATE -> {
                // Passing -1 prevents Windows from repainting classic non-client border on blur.
                u32.CallWindowProcW(origProc, hwnd, uMsg, wParam, -1L)
            }
            WM_GETMINMAXINFO -> {
                val res = u32.CallWindowProcW(origProc, hwnd, uMsg, wParam, lParam)
                if (lParam != 0L) {
                    val dpi = dpiFor(u32, hwnd)
                    val minW = (MIN_LOGICAL_WIDTH * dpi) / 96
                    val minH = (MIN_LOGICAL_HEIGHT * dpi) / 96
                    val infoPtr = Pointer(lParam)
                    // MINMAXINFO.ptMinTrackSize is at byte offset 24 (x: 24, y: 28).
                    if (infoPtr.getInt(24) < minW) infoPtr.setInt(24, minW)
                    if (infoPtr.getInt(28) < minH) infoPtr.setInt(28, minH)
                }
                res
            }
            WM_APP_BEGIN_DRAG -> {
                u32.ReleaseCapture()
                u32.DefWindowProcW(hwnd, WM_NCLBUTTONDOWN, HTCAPTION.toLong(), lParam)
                0L
            }
            WM_NCLBUTTONDOWN -> {
                if (wParam == HTCAPTION.toLong()) {
                    u32.DefWindowProcW(hwnd, uMsg, wParam, lParam)
                } else {
                    u32.CallWindowProcW(origProc, hwnd, uMsg, wParam, lParam)
                }
            }
            WM_SYSCOMMAND -> {
                if ((wParam.toInt() and 0xFFF0) == SC_MOVE) {
                    u32.DefWindowProcW(hwnd, uMsg, wParam, lParam)
                } else {
                    u32.CallWindowProcW(origProc, hwnd, uMsg, wParam, lParam)
                }
            }
            WM_NCHITTEST -> {
                if (!isFullscreen && !u32.IsZoomed(hwnd)) {
                    val hit = hitTestResizeBorder(u32, hwnd, lParam)
                    if (hit != null) return hit.toLong()
                }
                u32.CallWindowProcW(origProc, hwnd, uMsg, wParam, lParam)
            }
            else -> u32.CallWindowProcW(origProc, hwnd, uMsg, wParam, lParam)
        }
    }

    private fun applyMaximizedWorkArea(u32: User32Ext, hwnd: Pointer, paramsPtr: Pointer) {
        val monitor = u32.MonitorFromWindow(hwnd, MONITOR_DEFAULTTONEAREST) ?: return
        // MONITORINFO struct: cbSize(0), rcMonitor(4..19), rcWork(20..35), dwFlags(36)
        val mi = Memory(40).apply { setInt(0, 40) }
        if (!u32.GetMonitorInfoW(monitor, mi)) return

        val monL = mi.getInt(4)
        val monT = mi.getInt(8)
        val monR = mi.getInt(12)
        val monB = mi.getInt(16)

        val workL = mi.getInt(20)
        val workT = mi.getInt(24)
        val workR = mi.getInt(28)
        var workB = mi.getInt(32)

        // Preserve 1px auto-hide taskbar activation strip when taskbar is hidden.
        if (workL == monL && workT == monT && workR == monR && workB == monB) {
            workB -= 1
        }

        // NCCALCSIZE_PARAMS.rgrc[0] starts at offset 0 (left, top, right, bottom).
        paramsPtr.setInt(0, workL)
        paramsPtr.setInt(4, workT)
        paramsPtr.setInt(8, workR)
        paramsPtr.setInt(12, workB)
    }

    private fun hitTestResizeBorder(u32: User32Ext, hwnd: Pointer, lParam: Long): Int? {
        val x = (lParam and 0xFFFFL).toShort().toInt()
        val y = ((lParam ushr 16) and 0xFFFFL).toShort().toInt()
        val rect = IntArray(4)
        if (!u32.GetWindowRect(hwnd, rect)) return null
        return resolveResizeBorderHitTest(
            x = x,
            y = y,
            left = rect[0],
            top = rect[1],
            right = rect[2],
            bottom = rect[3],
            dpi = dpiFor(u32, hwnd),
        )
    }
}

/**
 * Resolves Win32 `WM_NCHITTEST` resize border hit codes for a floating window, excluding the
 * top-end close button zone so hovering or clicking `×` works flush to the corner.
 */
internal fun resolveResizeBorderHitTest(
    x: Int,
    y: Int,
    left: Int,
    top: Int,
    right: Int,
    bottom: Int,
    dpi: Int,
): Int? {
    val safeDpi = dpi.coerceAtLeast(96)
    val closeZoneWidth = (54 * safeDpi) / 96
    val closeZoneHeight = (52 * safeDpi) / 96
    if (x in (right - closeZoneWidth)..right && y in top until (top + closeZoneHeight)) {
        return null
    }

    val border = ((6 * safeDpi) / 96).coerceAtLeast(5)
    val onLeft = x in left until (left + border)
    val onRight = x in (right - border)..right
    val onTop = y in top until (top + border)
    val onBottom = y in (bottom - border)..bottom

    return when {
        onTop && onLeft -> HTTOPLEFT
        onTop && onRight -> HTTOPRIGHT
        onBottom && onLeft -> HTBOTTOMLEFT
        onBottom && onRight -> HTBOTTOMRIGHT
        onLeft -> HTLEFT
        onRight -> HTRIGHT
        onTop -> HTTOP
        onBottom -> HTBOTTOM
        else -> null
    }
}
