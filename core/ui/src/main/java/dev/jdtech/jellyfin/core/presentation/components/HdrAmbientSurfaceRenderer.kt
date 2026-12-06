package dev.jdtech.jellyfin.core.presentation.components

import android.annotation.SuppressLint
import android.graphics.Color
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Half
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import androidx.annotation.RequiresApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import timber.log.Timber

internal const val HDR_AMBIENT_MAX_SURFACE_DIM = 320
internal const val HDR_AMBIENT_MIN_SURFACE_DIM = 32

private const val PQ_M1 = 2610.0 / 16384.0
private const val PQ_M2 = 2523.0 / 32.0
private const val PQ_C1 = 3424.0 / 4096.0
private const val PQ_C2 = 2413.0 / 128.0
private const val PQ_C3 = 2392.0 / 128.0

private const val EGL_GL_COLORSPACE_KHR = 0x309D
private const val EGL_GL_COLORSPACE_BT2020_PQ_EXT = 0x3340
private const val EGL_COLOR_COMPONENT_TYPE_EXT = 0x3339
private const val EGL_COLOR_COMPONENT_TYPE_FLOAT_EXT = 0x333B
private const val EGL_SURFACE_TEARDOWN_TIMEOUT_MS = 500L
private const val MAX_CONSECUTIVE_GL_ERRORS = 3

/**
 * Computes a compact, even-dimension fixed size for the ambient [SurfaceView] backing buffer,
 * letting Hardware Composer (HWC) perform final bilinear scaling cleanly.
 */
internal fun computeFixedSurfaceSize(
    viewWidth: Int,
    viewHeight: Int,
    maxDim: Int = HDR_AMBIENT_MAX_SURFACE_DIM,
    minDim: Int = HDR_AMBIENT_MIN_SURFACE_DIM,
): Pair<Int, Int> {
    if (viewWidth <= 0 || viewHeight <= 0) {
        return 160 to 90
    }
    val safeMin = ((minDim + 1) / 2 * 2).coerceAtLeast(2)
    val safeMax = (maxDim / 2 * 2).coerceAtLeast(safeMin)
    val longest = max(viewWidth, viewHeight)
    val scale = if (longest > safeMax) safeMax.toFloat() / longest.toFloat() else 1f
    val rawW = (viewWidth * scale).roundToInt().coerceIn(safeMin, safeMax)
    val rawH = (viewHeight * scale).roundToInt().coerceIn(safeMin, safeMax)
    val evenW = (rawW / 2 * 2).coerceAtLeast(safeMin)
    val evenH = (rawH / 2 * 2).coerceAtLeast(safeMin)
    return evenW to evenH
}

/**
 * Applies a multi-pass 3-tap separable box blur over a single floating-point color channel without
 * clamping extended values.
 */
internal fun applySeparableBlurFloat(
    src: FloatArray,
    dst: FloatArray,
    temp: FloatArray,
    width: Int,
    height: Int,
    passes: Int = 2,
) {
    val count = width * height
    if (width <= 0 || height <= 0 || src.size < count || dst.size < count || temp.size < count) {
        return
    }
    if (passes <= 0) {
        if (src !== dst) {
            src.copyInto(dst, endIndex = count)
        }
        return
    }

    var input = src
    repeat(passes) { pass ->
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                val x0 = if (x > 0) x - 1 else 0
                val x2 = if (x < width - 1) x + 1 else width - 1
                temp[rowOffset + x] =
                    (input[rowOffset + x0] + input[rowOffset + x] + input[rowOffset + x2]) / 3f
            }
        }

        for (x in 0 until width) {
            for (y in 0 until height) {
                val y0 = if (y > 0) y - 1 else 0
                val y2 = if (y < height - 1) y + 1 else height - 1
                dst[y * width + x] =
                    (temp[y0 * width + x] + temp[y * width + x] + temp[y2 * width + x]) / 3f
            }
        }

        if (pass == 0 && passes > 1) {
            input = dst
        }
    }
}

/** Converts a normalized ST.2084 PQ code value `[0, 1]` to normalized linear light `[0, 1]`. */
internal fun pqToLinearChannel(pq: Float): Float {
    val clamped = pq.coerceIn(0f, 1f).toDouble()
    if (clamped <= 0.0) return 0f
    val p = clamped.pow(1.0 / PQ_M2)
    val num = max(p - PQ_C1, 0.0)
    val den = PQ_C2 - PQ_C3 * p
    if (den <= 0.0) return 1f
    return (num / den).pow(1.0 / PQ_M1).toFloat()
}

/** Converts normalized linear light `[0, 1]` to an ST.2084 PQ code value `[0, 1]`. */
internal fun linearToPqChannel(linear: Float): Float {
    val clamped = linear.coerceIn(0f, 1f).toDouble()
    if (clamped <= 0.0) return 0f
    val y = clamped.pow(PQ_M1)
    val num = PQ_C1 + PQ_C2 * y
    val den = 1.0 + PQ_C3 * y
    return (num / den).pow(PQ_M2).toFloat()
}

internal data class HdrAmbientRenderParams(
    val alpha: Float = 0f,
    val blackBorderAlpha: Float = 0f,
    val marginNormX: Float = 0f,
    val marginNormY: Float = 0f,
    val blurRadiusNormX: Float = 0f,
    val blurRadiusNormY: Float = 0f,
    val hasFrame: Boolean = false,
)

/**
 * Renders the extruded 16x9 ambient grid onto a dedicated BT.2020 PQ [SurfaceView] using EGL14
 * + OpenGL ES 3.0 so SurfaceFlinger keeps both video and glow in the same HDR color domain.
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
internal class HdrAmbientSurfaceController(
    private val gridWidth: Int,
    private val gridHeight: Int,
    private val onHdrUnsupported: () -> Unit,
) : SurfaceHolder.Callback {

    private val pixelCount = gridWidth * gridHeight
    private val mainHandler = Handler(Looper.getMainLooper())
    private val glThread = HandlerThread("FindroidAmbientHdrGl").apply { start() }
    private val glHandler = Handler(glThread.looper)

    private val stateLock = Any()
    private val stagedHalfPixels = ShortArray(pixelCount * 4)
    private var stagedParams = HdrAmbientRenderParams()
    private var pixelsDirty = false
    private var renderScheduled = false

    private val unsupportedNotified = AtomicBoolean(false)
    private val released = AtomicBoolean(false)
    private val surfaceActive = AtomicBoolean(false)

    private var attachedSurfaceView: SurfaceView? = null
    private var attachedLayoutListener: View.OnLayoutChangeListener? = null
    private var lastFixedWidth = 0
    private var lastFixedHeight = 0

    // GL-thread-only state
    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglConfig: EGLConfig? = null
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var surfaceWidth = 0
    private var surfaceHeight = 0
    private var consecutiveGlErrors = 0
    private var glProgram = 0
    private var glTextureId = 0
    private var glVboId = 0
    private var uTextureLoc = -1
    private var uMarginNormLoc = -1
    private var uBlurRadiusNormLoc = -1
    private var uAlphaLoc = -1
    private var uBlackBorderAlphaLoc = -1
    private var textureInitialized = false
    private var texUploadBuffer: ShortBuffer =
        ByteBuffer.allocateDirect(pixelCount * 4 * 2).order(ByteOrder.nativeOrder()).asShortBuffer()

    private val renderRunnable = Runnable { renderFrameOnGlThread() }

    fun attachTo(surfaceView: SurfaceView) {
        if (released.get()) return
        detachCurrentView()
        attachedSurfaceView = surfaceView
        surfaceView.setBackgroundColor(Color.TRANSPARENT)
        applyFixedSizeIfValid(surfaceView, surfaceView.width, surfaceView.height)

        val listener = View.OnLayoutChangeListener { view, left, top, right, bottom, _, _, _, _ ->
            if (!released.get()) {
                applyFixedSizeIfValid(view as SurfaceView, right - left, bottom - top)
            }
        }
        attachedLayoutListener = listener
        surfaceView.addOnLayoutChangeListener(listener)
        surfaceView.holder.addCallback(this)

        val existingSurface = surfaceView.holder.surface
        if (
            existingSurface != null &&
                existingSurface.isValid &&
                surfaceView.width > 0 &&
                surfaceView.height > 0
        ) {
            surfaceActive.set(true)
            val [fixedW, fixedH] = computeFixedSurfaceSize(surfaceView.width, surfaceView.height)
            postSurfaceInit(existingSurface, fixedW, fixedH)
        }
    }

    private fun applyFixedSizeIfValid(surfaceView: SurfaceView, width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        val [fixedW, fixedH] = computeFixedSurfaceSize(width, height)
        if (fixedW != lastFixedWidth || fixedH != lastFixedHeight) {
            lastFixedWidth = fixedW
            lastFixedHeight = fixedH
            surfaceView.holder.setFixedSize(fixedW, fixedH)
        }
    }

    @SuppressLint("HalfFloat")
    fun updateFrame(
        r: FloatArray,
        g: FloatArray,
        b: FloatArray,
        params: HdrAmbientRenderParams,
    ) {
        if (released.get()) return
        synchronized(stateLock) {
            for (i in 0 until pixelCount) {
                val base = i * 4
                stagedHalfPixels[base] = Half.toHalf(r[i].coerceIn(0f, 1f))
                stagedHalfPixels[base + 1] = Half.toHalf(g[i].coerceIn(0f, 1f))
                stagedHalfPixels[base + 2] = Half.toHalf(b[i].coerceIn(0f, 1f))
                stagedHalfPixels[base + 3] = HALF_ONE
            }
            stagedParams = params
            pixelsDirty = true
            scheduleRenderLocked()
        }
    }

    fun updateParams(params: HdrAmbientRenderParams) {
        if (released.get()) return
        synchronized(stateLock) {
            stagedParams = params
            scheduleRenderLocked()
        }
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        surfaceActive.set(false)
        detachCurrentView()
        synchronized(stateLock) { renderScheduled = false }
        if (glThread.isAlive) {
            glHandler.removeCallbacks(renderRunnable)
            val latch = CountDownLatch(1)
            val posted = glHandler.postAtFrontOfQueue {
                try {
                    releaseEglResourcesOnGlThread()
                } finally {
                    latch.countDown()
                }
            }
            if (posted) {
                runCatching { latch.await(EGL_SURFACE_TEARDOWN_TIMEOUT_MS, TimeUnit.MILLISECONDS) }
            }
        }
        glThread.quitSafely()
    }

    private fun detachCurrentView() {
        val view = attachedSurfaceView
        val listener = attachedLayoutListener
        if (view != null) {
            if (listener != null) {
                view.removeOnLayoutChangeListener(listener)
            }
            view.holder.removeCallback(this)
        }
        attachedSurfaceView = null
        attachedLayoutListener = null
        lastFixedWidth = 0
        lastFixedHeight = 0
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        if (released.get()) return
        surfaceActive.set(true)
        val rect = holder.surfaceFrame
        val [w, h] = computeFixedSurfaceSize(rect.width(), rect.height())
        postSurfaceInit(holder.surface, w, h)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        if (released.get() || width <= 0 || height <= 0) return
        glHandler.post {
            if (!released.get() && surfaceActive.get()) {
                surfaceWidth = width
                surfaceHeight = height
                renderFrameOnGlThread()
            }
        }
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceActive.set(false)
        if (!glThread.isAlive) return
        glHandler.removeCallbacks(renderRunnable)
        val latch = CountDownLatch(1)
        val posted = glHandler.postAtFrontOfQueue {
            try {
                destroyWindowSurfaceOnGlThread()
            } finally {
                latch.countDown()
            }
        }
        if (posted) {
            // SurfaceFlinger requires no buffer queue operations after surfaceDestroyed returns.
            runCatching { latch.await(EGL_SURFACE_TEARDOWN_TIMEOUT_MS, TimeUnit.MILLISECONDS) }
        }
    }

    private fun postSurfaceInit(surface: Surface, width: Int, height: Int) {
        glHandler.post {
            if (released.get() || !surface.isValid) return@post
            surfaceWidth = width
            surfaceHeight = height
            if (ensureEglSurfaceOnGlThread(surface)) {
                renderFrameOnGlThread()
            }
        }
    }

    private fun scheduleRenderLocked() {
        if (!renderScheduled && !released.get()) {
            renderScheduled = true
            glHandler.post(renderRunnable)
        }
    }

    private fun notifyHdrUnsupported() {
        if (unsupportedNotified.compareAndSet(false, true)) {
            mainHandler.post { onHdrUnsupported() }
        }
    }

    private fun ensureEglContextOnGlThread(): Boolean {
        if (
            eglDisplay != EGL14.EGL_NO_DISPLAY &&
                eglContext != EGL14.EGL_NO_CONTEXT &&
                eglConfig != null
        ) {
            return true
        }

        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) {
            Timber.w("HDR ambient: eglGetDisplay failed")
            notifyHdrUnsupported()
            return false
        }

        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
            Timber.w("HDR ambient: eglInitialize failed (err=0x%x)", EGL14.eglGetError())
            notifyHdrUnsupported()
            return false
        }

        val extensions = EGL14.eglQueryString(display, EGL14.EGL_EXTENSIONS).orEmpty()
        if (
            !extensions.contains("EGL_KHR_gl_colorspace") ||
                !extensions.contains("EGL_EXT_gl_colorspace_bt2020_pq")
        ) {
            Timber.w("HDR ambient: missing BT.2020 PQ EGL colorspace extensions")
            EGL14.eglTerminate(display)
            notifyHdrUnsupported()
            return false
        }

        val candidates = ArrayList<EGLConfig>(2)
        pickExact10BitConfig(display)?.let { candidates.add(it) }
        if (extensions.contains("EGL_EXT_pixel_format_float")) {
            pickFloat16Config(display)?.let { candidates.add(it) }
        }

        if (candidates.isEmpty()) {
            Timber.w("HDR ambient: no 10-bit or FP16 EGLConfig available")
            EGL14.eglTerminate(display)
            notifyHdrUnsupported()
            return false
        }

        val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
        var chosenConfig: EGLConfig? = null
        var chosenContext: EGLContext = EGL14.EGL_NO_CONTEXT

        for (candidate in candidates) {
            val ctx =
                EGL14.eglCreateContext(display, candidate, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
            if (
                ctx != null &&
                    ctx != EGL14.EGL_NO_CONTEXT &&
                    EGL14.eglGetError() == EGL14.EGL_SUCCESS
            ) {
                chosenConfig = candidate
                chosenContext = ctx
                break
            }
        }

        if (chosenConfig == null || chosenContext == EGL14.EGL_NO_CONTEXT) {
            Timber.w("HDR ambient: failed to create GLES 3.0 EGLContext")
            EGL14.eglTerminate(display)
            notifyHdrUnsupported()
            return false
        }

        eglDisplay = display
        eglConfig = chosenConfig
        eglContext = chosenContext
        return true
    }

    private fun pickExact10BitConfig(display: EGLDisplay): EGLConfig? {
        val attribs =
            intArrayOf(
                EGL14.EGL_SURFACE_TYPE,
                EGL14.EGL_WINDOW_BIT,
                EGL14.EGL_RENDERABLE_TYPE,
                EGLExt.EGL_OPENGL_ES3_BIT_KHR,
                EGL14.EGL_RED_SIZE,
                10,
                EGL14.EGL_GREEN_SIZE,
                10,
                EGL14.EGL_BLUE_SIZE,
                10,
                EGL14.EGL_ALPHA_SIZE,
                2,
                EGL14.EGL_NONE,
            )
        val configs = arrayOfNulls<EGLConfig>(16)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(display, attribs, 0, configs, 0, configs.size, numConfigs, 0)) {
            return null
        }

        var fallbackMatch: EGLConfig? = null
        for (i in 0 until numConfigs[0]) {
            val cfg = configs[i] ?: continue
            val r = getConfigAttrib(display, cfg, EGL14.EGL_RED_SIZE)
            val g = getConfigAttrib(display, cfg, EGL14.EGL_GREEN_SIZE)
            val b = getConfigAttrib(display, cfg, EGL14.EGL_BLUE_SIZE)
            val a = getConfigAttrib(display, cfg, EGL14.EGL_ALPHA_SIZE)
            val componentType = getConfigAttrib(display, cfg, EGL_COLOR_COMPONENT_TYPE_EXT)
            if (
                r == 10 &&
                    g == 10 &&
                    b == 10 &&
                    a == 2 &&
                    componentType != EGL_COLOR_COMPONENT_TYPE_FLOAT_EXT
            ) {
                return cfg
            }
            if (fallbackMatch == null && r >= 10 && g >= 10 && b >= 10) {
                fallbackMatch = cfg
            }
        }
        return fallbackMatch
    }

    private fun pickFloat16Config(display: EGLDisplay): EGLConfig? {
        val attribs =
            intArrayOf(
                EGL14.EGL_SURFACE_TYPE,
                EGL14.EGL_WINDOW_BIT,
                EGL14.EGL_RENDERABLE_TYPE,
                EGLExt.EGL_OPENGL_ES3_BIT_KHR,
                EGL14.EGL_RED_SIZE,
                16,
                EGL14.EGL_GREEN_SIZE,
                16,
                EGL14.EGL_BLUE_SIZE,
                16,
                EGL14.EGL_ALPHA_SIZE,
                16,
                EGL_COLOR_COMPONENT_TYPE_EXT,
                EGL_COLOR_COMPONENT_TYPE_FLOAT_EXT,
                EGL14.EGL_NONE,
            )
        val configs = arrayOfNulls<EGLConfig>(8)
        val numConfigs = IntArray(1)
        if (
            !EGL14.eglChooseConfig(display, attribs, 0, configs, 0, configs.size, numConfigs, 0) ||
                numConfigs[0] <= 0
        ) {
            return null
        }
        return configs[0]
    }

    private fun getConfigAttrib(display: EGLDisplay, config: EGLConfig, attrib: Int): Int {
        val out = IntArray(1)
        return if (EGL14.eglGetConfigAttrib(display, config, attrib, out, 0)) out[0] else 0
    }

    private fun ensureEglSurfaceOnGlThread(surface: Surface): Boolean {
        if (!ensureEglContextOnGlThread()) return false
        destroyWindowSurfaceOnGlThread()

        val display = eglDisplay
        val config = eglConfig ?: return false
        val surfaceAttribs =
            intArrayOf(EGL_GL_COLORSPACE_KHR, EGL_GL_COLORSPACE_BT2020_PQ_EXT, EGL14.EGL_NONE)

        var created = createWindowSurface(display, config, surface, surfaceAttribs)
        if (created == EGL14.EGL_NO_SURFACE) {
            val extensions = EGL14.eglQueryString(display, EGL14.EGL_EXTENSIONS).orEmpty()
            val fp16Config =
                if (extensions.contains("EGL_EXT_pixel_format_float")) pickFloat16Config(display)
                else null
            if (fp16Config != null) {
                val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
                val fp16Ctx =
                    EGL14.eglCreateContext(
                        display,
                        fp16Config,
                        EGL14.EGL_NO_CONTEXT,
                        contextAttribs,
                        0,
                    )
                if (fp16Ctx != null && fp16Ctx != EGL14.EGL_NO_CONTEXT) {
                    val fp16Surface =
                        createWindowSurface(display, fp16Config, surface, surfaceAttribs)
                    if (fp16Surface != EGL14.EGL_NO_SURFACE) {
                        releaseGlObjectsOnGlThread()
                        EGL14.eglDestroyContext(display, eglContext)
                        eglConfig = fp16Config
                        eglContext = fp16Ctx
                        created = fp16Surface
                    } else {
                        EGL14.eglDestroyContext(display, fp16Ctx)
                    }
                }
            }
        }

        if (created == EGL14.EGL_NO_SURFACE) {
            Timber.w("HDR ambient: eglCreateWindowSurface failed with BT2020_PQ")
            notifyHdrUnsupported()
            return false
        }

        eglSurface = created
        if (!EGL14.eglMakeCurrent(display, eglSurface, eglSurface, eglContext)) {
            Timber.w("HDR ambient: eglMakeCurrent failed (err=0x%x)", EGL14.eglGetError())
            destroyWindowSurfaceOnGlThread()
            notifyHdrUnsupported()
            return false
        }

        if (!ensureGlObjectsOnGlThread()) {
            destroyWindowSurfaceOnGlThread()
            notifyHdrUnsupported()
            return false
        }
        consecutiveGlErrors = 0
        return true
    }

    private fun createWindowSurface(
        display: EGLDisplay,
        config: EGLConfig,
        surface: Surface,
        attribs: IntArray,
    ): EGLSurface {
        return try {
            val eglSurf = EGL14.eglCreateWindowSurface(display, config, surface, attribs, 0)
            if (
                eglSurf == null ||
                    eglSurf == EGL14.EGL_NO_SURFACE ||
                    EGL14.eglGetError() != EGL14.EGL_SUCCESS
            ) {
                if (eglSurf != null && eglSurf != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(display, eglSurf)
                }
                EGL14.EGL_NO_SURFACE
            } else {
                eglSurf
            }
        } catch (t: Throwable) {
            Timber.w(t, "HDR ambient: exception creating BT2020_PQ EGLSurface")
            EGL14.EGL_NO_SURFACE
        }
    }

    private fun ensureGlObjectsOnGlThread(): Boolean {
        if (glProgram != 0 && glTextureId != 0 && glVboId != 0) {
            return true
        }

        val vertexShader = compileShader(GLES30.GL_VERTEX_SHADER, VERTEX_SHADER_SRC)
        val fragmentShader = compileShader(GLES30.GL_FRAGMENT_SHADER, FRAGMENT_SHADER_SRC)
        if (vertexShader == 0 || fragmentShader == 0) {
            if (vertexShader != 0) GLES30.glDeleteShader(vertexShader)
            if (fragmentShader != 0) GLES30.glDeleteShader(fragmentShader)
            return false
        }

        val program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vertexShader)
        GLES30.glAttachShader(program, fragmentShader)
        GLES30.glLinkProgram(program)
        GLES30.glDeleteShader(vertexShader)
        GLES30.glDeleteShader(fragmentShader)

        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] != GLES30.GL_TRUE) {
            Timber.w("HDR ambient: program link failed: %s", GLES30.glGetProgramInfoLog(program))
            GLES30.glDeleteProgram(program)
            return false
        }

        glProgram = program
        uTextureLoc = GLES30.glGetUniformLocation(program, "uTexture")
        uMarginNormLoc = GLES30.glGetUniformLocation(program, "uMarginNorm")
        uBlurRadiusNormLoc = GLES30.glGetUniformLocation(program, "uBlurRadiusNorm")
        uAlphaLoc = GLES30.glGetUniformLocation(program, "uAlpha")
        uBlackBorderAlphaLoc = GLES30.glGetUniformLocation(program, "uBlackBorderAlpha")

        val textures = IntArray(1)
        GLES30.glGenTextures(1, textures, 0)
        glTextureId = textures[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, glTextureId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_WRAP_S,
            GLES30.GL_CLAMP_TO_EDGE,
        )
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_WRAP_T,
            GLES30.GL_CLAMP_TO_EDGE,
        )
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            GLES30.GL_RGBA16F,
            gridWidth,
            gridHeight,
            0,
            GLES30.GL_RGBA,
            GLES30.GL_HALF_FLOAT,
            null,
        )
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)

        val quadVertices =
            floatArrayOf(
                // Top-left NDC -> top-left PixelCopy UV (0, 0)
                -1f,
                1f,
                0f,
                0f,
                // Bottom-left NDC -> bottom-left PixelCopy UV (0, 1)
                -1f,
                -1f,
                0f,
                1f,
                // Top-right NDC -> top-right PixelCopy UV (1, 0)
                1f,
                1f,
                1f,
                0f,
                // Bottom-right NDC -> bottom-right PixelCopy UV (1, 1)
                1f,
                -1f,
                1f,
                1f,
            )
        val vboBuffer =
            ByteBuffer.allocateDirect(quadVertices.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply {
                    put(quadVertices)
                    position(0)
                }

        val vbos = IntArray(1)
        GLES30.glGenBuffers(1, vbos, 0)
        glVboId = vbos[0]
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, glVboId)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER,
            quadVertices.size * 4,
            vboBuffer,
            GLES30.GL_STATIC_DRAW,
        )
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        textureInitialized = false
        return true
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        if (shader == 0) return 0
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] != GLES30.GL_TRUE) {
            Timber.w("HDR ambient: shader compile failed: %s", GLES30.glGetShaderInfoLog(shader))
            GLES30.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    private fun renderFrameOnGlThread() {
        val params: HdrAmbientRenderParams
        val shouldUploadTexture: Boolean
        synchronized(stateLock) {
            renderScheduled = false
            params = stagedParams
            shouldUploadTexture = pixelsDirty && params.hasFrame
            if (shouldUploadTexture) {
                texUploadBuffer.clear()
                texUploadBuffer.put(stagedHalfPixels)
                texUploadBuffer.rewind()
                pixelsDirty = false
            }
        }

        if (
            !surfaceActive.get() ||
                released.get() ||
                eglDisplay == EGL14.EGL_NO_DISPLAY ||
                eglSurface == EGL14.EGL_NO_SURFACE ||
                eglContext == EGL14.EGL_NO_CONTEXT ||
                surfaceWidth <= 0 ||
                surfaceHeight <= 0
        ) {
            return
        }

        if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
            handleGlRenderFailure("eglMakeCurrent")
            return
        }

        GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)

        if (!params.hasFrame || params.alpha <= 0.0005f) {
            GLES30.glClearColor(0f, 0f, 0f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            if (!EGL14.eglSwapBuffers(eglDisplay, eglSurface)) {
                handleGlRenderFailure("eglSwapBuffers")
            } else {
                consecutiveGlErrors = 0
            }
            return
        }

        GLES30.glUseProgram(glProgram)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, glTextureId)

        if (shouldUploadTexture || !textureInitialized) {
            GLES30.glTexSubImage2D(
                GLES30.GL_TEXTURE_2D,
                0,
                0,
                0,
                gridWidth,
                gridHeight,
                GLES30.GL_RGBA,
                GLES30.GL_HALF_FLOAT,
                texUploadBuffer,
            )
            textureInitialized = true
        }

        GLES30.glUniform1i(uTextureLoc, 0)
        GLES30.glUniform2f(uMarginNormLoc, params.marginNormX, params.marginNormY)
        GLES30.glUniform2f(uBlurRadiusNormLoc, params.blurRadiusNormX, params.blurRadiusNormY)
        GLES30.glUniform1f(uAlphaLoc, params.alpha.coerceIn(0f, 1f))
        GLES30.glUniform1f(uBlackBorderAlphaLoc, params.blackBorderAlpha.coerceIn(0f, 1f))

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, glVboId)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, 8)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        GLES30.glUseProgram(0)

        if (!EGL14.eglSwapBuffers(eglDisplay, eglSurface)) {
            handleGlRenderFailure("eglSwapBuffers")
        } else {
            consecutiveGlErrors = 0
        }
    }

    private fun handleGlRenderFailure(op: String) {
        if (!surfaceActive.get() || released.get()) {
            return
        }
        val err = EGL14.eglGetError()
        consecutiveGlErrors++
        Timber.w("HDR ambient: %s failed (err=0x%x, count=%d)", op, err, consecutiveGlErrors)
        if (err == EGL14.EGL_CONTEXT_LOST || consecutiveGlErrors >= MAX_CONSECUTIVE_GL_ERRORS) {
            releaseEglResourcesOnGlThread()
            notifyHdrUnsupported()
        }
    }

    private fun destroyWindowSurfaceOnGlThread() {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(
                eglDisplay,
                EGL14.EGL_NO_SURFACE,
                EGL14.EGL_NO_SURFACE,
                EGL14.EGL_NO_CONTEXT,
            )
            if (eglSurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(eglDisplay, eglSurface)
                eglSurface = EGL14.EGL_NO_SURFACE
            }
        }
    }

    private fun releaseGlObjectsOnGlThread() {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY && eglContext != EGL14.EGL_NO_CONTEXT) {
            val targetSurface =
                if (eglSurface != EGL14.EGL_NO_SURFACE) eglSurface else EGL14.EGL_NO_SURFACE
            if (EGL14.eglMakeCurrent(eglDisplay, targetSurface, targetSurface, eglContext)) {
                if (glTextureId != 0) {
                    GLES30.glDeleteTextures(1, intArrayOf(glTextureId), 0)
                    glTextureId = 0
                }
                if (glVboId != 0) {
                    GLES30.glDeleteBuffers(1, intArrayOf(glVboId), 0)
                    glVboId = 0
                }
                if (glProgram != 0) {
                    GLES30.glDeleteProgram(glProgram)
                    glProgram = 0
                }
            }
        }
        textureInitialized = false
    }

    private fun releaseEglResourcesOnGlThread() {
        releaseGlObjectsOnGlThread()
        destroyWindowSurfaceOnGlThread()
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            if (eglContext != EGL14.EGL_NO_CONTEXT) {
                EGL14.eglDestroyContext(eglDisplay, eglContext)
                eglContext = EGL14.EGL_NO_CONTEXT
            }
            EGL14.eglTerminate(eglDisplay)
            eglDisplay = EGL14.EGL_NO_DISPLAY
        }
        eglConfig = null
    }

    companion object {
        private val HALF_ONE = Half.toHalf(1f)

        private const val VERTEX_SHADER_SRC =
            """#version 300 es
layout(location = 0) in vec2 aPosition;
layout(location = 1) in vec2 aUv;
out vec2 vUv;
void main() {
    vUv = aUv;
    gl_Position = vec4(aPosition, 0.0, 1.0);
}
"""

        private const val FRAGMENT_SHADER_SRC =
            """#version 300 es
precision highp float;

in vec2 vUv;
out vec4 fragColor;

uniform sampler2D uTexture;
uniform vec2 uMarginNorm;
uniform vec2 uBlurRadiusNorm;
uniform float uAlpha;
uniform float uBlackBorderAlpha;

vec3 pqToLinear(vec3 pq) {
    vec3 clamped = clamp(pq, 0.0, 1.0);
    const float m1 = 0.1593017578125;
    const float m2 = 78.84375;
    const float c1 = 0.8359375;
    const float c2 = 18.8515625;
    const float c3 = 18.6875;
    vec3 p = pow(clamped, vec3(1.0 / m2));
    vec3 num = max(p - c1, 0.0);
    vec3 den = max(vec3(c2) - c3 * p, vec3(1e-6));
    return pow(num / den, vec3(1.0 / m1));
}

vec3 linearToPq(vec3 linear) {
    vec3 clamped = clamp(linear, 0.0, 1.0);
    const float m1 = 0.1593017578125;
    const float m2 = 78.84375;
    const float c1 = 0.8359375;
    const float c2 = 18.8515625;
    const float c3 = 18.6875;
    vec3 y = pow(clamped, vec3(m1));
    vec3 num = c1 + c2 * y;
    vec3 den = 1.0 + c3 * y;
    return pow(num / den, vec3(m2));
}

vec3 sampleLinearAt(vec2 uv) {
    vec2 clampedUv = clamp(uv, 0.0, 1.0);
    vec2 videoSpan = max(vec2(0.0001), 1.0 - 2.0 * uMarginNorm);
    vec2 videoUv = clamp((clampedUv - uMarginNorm) / videoSpan, 0.0, 1.0);
    vec3 linearRgb = pqToLinear(texture(uTexture, videoUv).rgb);

    if (uBlackBorderAlpha > 0.001) {
        float fade = 1.0;
        if (uMarginNorm.x > 0.0001) {
            fade *= clamp(clampedUv.x / uMarginNorm.x, 0.0, 1.0);
            fade *= clamp((1.0 - clampedUv.x) / uMarginNorm.x, 0.0, 1.0);
        }
        if (uMarginNorm.y > 0.0001) {
            fade *= clamp(clampedUv.y / uMarginNorm.y, 0.0, 1.0);
            fade *= clamp((1.0 - clampedUv.y) / uMarginNorm.y, 0.0, 1.0);
        }
        float effectiveFade = mix(1.0, fade, clamp(uBlackBorderAlpha, 0.0, 1.0));
        linearRgb *= pow(effectiveFade, 2.2);
    }

    return linearRgb;
}

void main() {
    if (uAlpha <= 0.0005) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }

    vec2 r = uBlurRadiusNorm;
    vec3 linearSum = sampleLinearAt(vUv) * 0.25;
    linearSum += sampleLinearAt(vUv + vec2(-r.x, 0.0)) * 0.125;
    linearSum += sampleLinearAt(vUv + vec2(r.x, 0.0)) * 0.125;
    linearSum += sampleLinearAt(vUv + vec2(0.0, -r.y)) * 0.125;
    linearSum += sampleLinearAt(vUv + vec2(0.0, r.y)) * 0.125;
    linearSum += sampleLinearAt(vUv + vec2(-r.x, -r.y)) * 0.0625;
    linearSum += sampleLinearAt(vUv + vec2(r.x, -r.y)) * 0.0625;
    linearSum += sampleLinearAt(vUv + vec2(-r.x, r.y)) * 0.0625;
    linearSum += sampleLinearAt(vUv + vec2(r.x, r.y)) * 0.0625;

    float linearAlpha = pow(clamp(uAlpha, 0.0, 1.0), 2.2);
    vec3 pqOut = linearToPq(linearSum * linearAlpha);
    fragColor = vec4(pqOut, 1.0);
}
"""
    }
}
