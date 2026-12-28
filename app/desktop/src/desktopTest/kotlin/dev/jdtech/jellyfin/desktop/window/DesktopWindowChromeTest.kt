package dev.jdtech.jellyfin.desktop.window

import java.awt.Insets
import java.awt.Rectangle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopWindowChromeTest {

    @Test
    fun computeMonitorWorkArea_subtractsTaskbarInsets() {
        val screen = Rectangle(0, 0, 1920, 1080)
        val insets = Insets(0, 0, 48, 0)
        assertEquals(Rectangle(0, 0, 1920, 1032), computeMonitorWorkArea(screen, insets))

        val leftPanelInsets = Insets(32, 64, 0, 0)
        val secondaryScreen = Rectangle(1920, 0, 1280, 720)
        assertEquals(
            Rectangle(1984, 32, 1216, 688),
            computeMonitorWorkArea(secondaryScreen, leftPanelInsets),
        )
    }

    @Test
    fun computeMonitorWorkArea_clampsMinimumDimensions() {
        val tiny = Rectangle(0, 0, 20, 20)
        val result = computeMonitorWorkArea(tiny, Insets(20, 20, 20, 20))
        assertEquals(1, result.width)
        assertEquals(1, result.height)
    }

    @Test
    fun clampBoundsToWorkArea_keepsValidAndPullsOffscreenBack() {
        val workArea = Rectangle(0, 0, 1920, 1032)

        val valid = Rectangle(100, 80, 1360, 840)
        assertEquals(valid, clampBoundsToWorkArea(valid, workArea))

        val offscreen = Rectangle(1500, 900, 1200, 700)
        assertEquals(Rectangle(720, 332, 1200, 700), clampBoundsToWorkArea(offscreen, workArea))

        val oversized = Rectangle(-100, -50, 2500, 1600)
        assertEquals(workArea, clampBoundsToWorkArea(oversized, workArea))

        val tooSmall = Rectangle(50, 50, 300, 200)
        assertEquals(Rectangle(50, 50, 640, 480), clampBoundsToWorkArea(tooSmall, workArea))
    }

    @Test
    fun computeDragRestoreBounds_preservesCursorHorizontalRatio() {
        val maximized = Rectangle(0, 0, 1920, 1032)
        val floating = Rectangle(100, 100, 1200, 800)

        // Center grab -> cursor remains at 50% width of restored window
        val center = computeDragRestoreBounds(960, 30, maximized, floating)
        assertEquals(360, center.x)
        assertEquals(10, center.y)
        assertEquals(1200, center.width)
        assertEquals(800, center.height)

        // Far-left grab clamped to 15% ratio
        val left = computeDragRestoreBounds(0, 5, maximized, floating)
        assertEquals(-180, left.x)
        assertEquals(0, left.y)

        // Far-right grab clamped to 85% ratio
        val right = computeDragRestoreBounds(1920, 40, maximized, floating)
        assertEquals(1920 - 1020, right.x)
        assertEquals(20, right.y)
    }

    @Test
    fun stateMachine_floatingMaximizeRestoreRoundTrip() {
        val workArea = Rectangle(0, 0, 1920, 1032)
        val initial = Rectangle(120, 90, 1360, 840)
        val sm = DesktopWindowStateMachine(initial)

        val (maxMode, maxBounds) = sm.toggleMaximize(initial, workArea)
        assertEquals(DesktopWindowMode.MAXIMIZED, maxMode)
        assertEquals(workArea, maxBounds)

        val (restoredMode, restoredBounds) = sm.toggleMaximize(maxBounds, workArea)
        assertEquals(DesktopWindowMode.FLOATING, restoredMode)
        assertEquals(initial, restoredBounds)
    }

    @Test
    fun stateMachine_fullscreenFromFloatingAndMaximized() {
        val monitor = Rectangle(0, 0, 1920, 1080)
        val workArea = Rectangle(0, 0, 1920, 1032)
        val floating = Rectangle(140, 100, 1280, 720)
        val sm = DesktopWindowStateMachine(floating)

        // Floating -> Fullscreen -> Floating
        val (fs1, fsBounds1) = sm.enterFullscreen(floating, monitor)
        assertEquals(DesktopWindowMode.FULLSCREEN, fs1)
        assertEquals(monitor, fsBounds1)
        val (back1, backBounds1) = sm.exitFullscreen(workArea)
        assertEquals(DesktopWindowMode.FLOATING, back1)
        assertEquals(floating, backBounds1)

        // Floating -> Maximized -> Fullscreen -> Maximized
        sm.toggleMaximize(floating, workArea)
        val (fs2, fsBounds2) = sm.enterFullscreen(workArea, monitor)
        assertEquals(DesktopWindowMode.FULLSCREEN, fs2)
        assertEquals(monitor, fsBounds2)
        val (back2, backBounds2) = sm.exitFullscreen(workArea)
        assertEquals(DesktopWindowMode.MAXIMIZED, back2)
        assertEquals(workArea, backBounds2)

        // Fullscreen -> toggleMaximize exits cleanly to floating
        sm.enterFullscreen(workArea, monitor)
        val (afterMaxToggle, afterMaxBounds) = sm.toggleMaximize(monitor, workArea)
        assertEquals(DesktopWindowMode.FLOATING, afterMaxToggle)
        assertEquals(floating, afterMaxBounds)
    }

    @Test
    fun stateMachine_restoreForDragFromMaximizedOnlyWhenMaximized() {
        val workArea = Rectangle(0, 0, 1920, 1032)
        val floating = Rectangle(200, 100, 1200, 760)
        val sm = DesktopWindowStateMachine(floating)

        assertNull(sm.restoreForDragFromMaximized(500, 20, floating))

        sm.toggleMaximize(floating, workArea)
        val restored = sm.restoreForDragFromMaximized(960, 25, workArea)
        assertTrue(restored != null)
        assertEquals(DesktopWindowMode.FLOATING, sm.mode)
        assertEquals(1200, restored!!.width)
        assertEquals(760, restored.height)
    }

    @Test
    fun stateMachine_maximizeSavesFloatingBoundsAndIsIdempotent() {
        val workArea = Rectangle(0, 0, 1920, 1032)
        val initial = Rectangle(160, 90, 1280, 760)
        val sm = DesktopWindowStateMachine(initial)

        val (firstMode, firstBounds) = sm.maximize(initial, workArea)
        assertEquals(DesktopWindowMode.MAXIMIZED, firstMode)
        assertEquals(workArea, firstBounds)
        assertEquals(initial, sm.savedFloatingBounds)

        // Calling maximize again while already maximized must NOT overwrite savedFloatingBounds
        val (secondMode, secondBounds) = sm.maximize(workArea, workArea)
        assertEquals(DesktopWindowMode.MAXIMIZED, secondMode)
        assertEquals(workArea, secondBounds)
        assertEquals(initial, sm.savedFloatingBounds)

        // Toggle restore returns cleanly to the original floating bounds
        val (restoredMode, restoredBounds) = sm.toggleMaximize(workArea, workArea)
        assertEquals(DesktopWindowMode.FLOATING, restoredMode)
        assertEquals(initial, restoredBounds)
    }

    @Test
    fun stateMachine_restoreToFloatingUpdatesOrFallsBackSafely() {
        val workArea = Rectangle(0, 0, 1920, 1032)
        val initial = Rectangle(120, 90, 1360, 840)
        val sm = DesktopWindowStateMachine(initial)

        // Maximized -> OS restore with valid floating bounds records clamped geometry
        sm.maximize(initial, workArea)
        val osRestored = Rectangle(220, 110, 1280, 720)
        val restored1 = sm.restoreToFloating(osRestored, workArea)
        assertEquals(DesktopWindowMode.FLOATING, sm.mode)
        assertEquals(osRestored, restored1)
        assertEquals(osRestored, sm.savedFloatingBounds)

        // Maximized -> restore while bounds still match/exceed work area preserves saved bounds
        sm.maximize(osRestored, workArea)
        val restoredFromWorkArea = sm.restoreToFloating(workArea, workArea)
        assertEquals(DesktopWindowMode.FLOATING, sm.mode)
        assertEquals(osRestored, restoredFromWorkArea)
        assertEquals(osRestored, sm.savedFloatingBounds)

        sm.maximize(osRestored, workArea)
        val restoredFromOversized = sm.restoreToFloating(Rectangle(-8, -8, 1936, 1048), workArea)
        assertEquals(DesktopWindowMode.FLOATING, sm.mode)
        assertEquals(osRestored, restoredFromOversized)
        assertEquals(osRestored, sm.savedFloatingBounds)
    }

    @Test
    fun computeInitialFloatingWindowBounds_clampsAndCentersAcrossDisplays() {
        // 1920x1080 @ 125% scaling (work area 1536x816 dp)
        val scaledWorkArea = Rectangle(0, 0, 1536, 816)
        val scaledBounds = computeInitialFloatingWindowBounds(scaledWorkArea)
        assertTrue(scaledBounds.width <= 1360)
        assertTrue(scaledBounds.height <= 768)
        assertTrue(scaledBounds.height <= scaledWorkArea.height)
        assertTrue(scaledBounds.y > 0)
        assertTrue(scaledBounds.y + scaledBounds.height < scaledWorkArea.height)
        assertEquals((scaledWorkArea.width - scaledBounds.width) / 2, scaledBounds.x)
        assertEquals((scaledWorkArea.height - scaledBounds.height) / 2, scaledBounds.y)

        // Large 4K work area preserves 1360x840 centered inside work area
        val largeWorkArea = Rectangle(0, 0, 3840, 2100)
        val largeBounds = computeInitialFloatingWindowBounds(largeWorkArea)
        assertEquals(1360, largeBounds.width)
        assertEquals(840, largeBounds.height)
        assertEquals((3840 - 1360) / 2, largeBounds.x)
        assertEquals((2100 - 840) / 2, largeBounds.y)

        // Small work area clamps cleanly without overflowing
        val smallWorkArea = Rectangle(0, 0, 1024, 640)
        val smallBounds = computeInitialFloatingWindowBounds(smallWorkArea)
        assertEquals(960, smallBounds.width)
        assertEquals(592, smallBounds.height)
        assertTrue(smallBounds.x >= smallWorkArea.x)
        assertTrue(smallBounds.y >= smallWorkArea.y)
        assertTrue(smallBounds.x + smallBounds.width <= smallWorkArea.x + smallWorkArea.width)
        assertTrue(smallBounds.y + smallBounds.height <= smallWorkArea.y + smallWorkArea.height)
    }

    @Test
    fun resolveResizeBorderHitTest_excludesTopEndCloseZoneAndPreservesBorders() {
        val left = 100
        val top = 50
        val right = 1100
        val bottom = 850

        // At 96 DPI (100% scaling), close zone is 54x52 px flush to top-end corner
        assertNull(resolveResizeBorderHitTest(right - 1, top, left, top, right, bottom, 96))
        assertNull(resolveResizeBorderHitTest(right, top, left, top, right, bottom, 96))
        assertNull(resolveResizeBorderHitTest(right - 54, top + 51, left, top, right, bottom, 96))

        // At 144 DPI (150% scaling), close zone scales to 81x78 px
        assertNull(resolveResizeBorderHitTest(right - 1, top, left, top, right, bottom, 144))
        assertNull(resolveResizeBorderHitTest(right - 81, top + 77, left, top, right, bottom, 144))

        // Top border left of close zone still resizes (HTTOP = 12)
        assertEquals(12, resolveResizeBorderHitTest(right - 100, top, left, top, right, bottom, 96))
        // Right border below close zone still resizes (HTRIGHT = 11)
        assertEquals(
            11,
            resolveResizeBorderHitTest(right - 1, top + 60, left, top, right, bottom, 96),
        )
        assertEquals(
            11,
            resolveResizeBorderHitTest(right - 1, top + 85, left, top, right, bottom, 144),
        )
        // Other corners remain intact (HTTOPLEFT = 13, HTBOTTOMRIGHT = 17, HTBOTTOMLEFT = 16)
        assertEquals(13, resolveResizeBorderHitTest(left, top, left, top, right, bottom, 96))
        assertEquals(17, resolveResizeBorderHitTest(right, bottom, left, top, right, bottom, 96))
        assertEquals(16, resolveResizeBorderHitTest(left, bottom, left, top, right, bottom, 96))
        // Left and bottom edges (HTLEFT = 10, HTBOTTOM = 15)
        assertEquals(
            10,
            resolveResizeBorderHitTest(left + 1, top + 200, left, top, right, bottom, 96),
        )
        assertEquals(
            15,
            resolveResizeBorderHitTest(left + 200, bottom - 1, left, top, right, bottom, 96),
        )
        // Interior returns null
        assertNull(resolveResizeBorderHitTest(left + 200, top + 200, left, top, right, bottom, 96))
    }
}
