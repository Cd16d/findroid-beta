package dev.jdtech.jellyfin.player.desktop

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.ptr.DoubleByReference
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.LongByReference
import com.sun.jna.ptr.PointerByReference

/**
 * Minimal JNA binding to the `libmpv` C client and Render APIs (`libmpv-2.dll` on Windows,
 * `libmpv.so.2` on Linux). Keeps desktop video playback free of any local C++/CMake build toolchain
 * while allowing pure Compose rendering without AWT heavyweight surfaces.
 */
interface MpvNativeLibrary : Library {
    fun mpv_create(): Pointer?

    fun mpv_initialize(ctx: Pointer): Int

    fun mpv_terminate_destroy(ctx: Pointer)

    fun mpv_wakeup(ctx: Pointer)

    fun mpv_set_option_string(ctx: Pointer, name: String, data: String): Int

    fun mpv_set_property_string(ctx: Pointer, name: String, data: String): Int

    fun mpv_set_property(ctx: Pointer, name: String, format: Int, data: Pointer): Int

    fun mpv_get_property_string(ctx: Pointer, name: String): Pointer?

    fun mpv_get_property(ctx: Pointer, name: String, format: Int, data: LongByReference): Int

    fun mpv_get_property(ctx: Pointer, name: String, format: Int, data: DoubleByReference): Int

    fun mpv_get_property(ctx: Pointer, name: String, format: Int, data: IntByReference): Int

    fun mpv_observe_property(ctx: Pointer, replyUserdata: Long, name: String, format: Int): Int

    fun mpv_command(ctx: Pointer, args: Array<String?>): Int

    fun mpv_command_async(ctx: Pointer, replyUserdata: Long, args: Array<String?>): Int

    fun mpv_wait_event(ctx: Pointer, timeout: Double): MpvEvent?

    fun mpv_request_log_messages(ctx: Pointer, minLevel: String): Int

    fun mpv_error_string(error: Int): String?

    fun mpv_render_context_create(res: PointerByReference, mpv: Pointer, params: Pointer): Int

    fun mpv_render_context_set_update_callback(
        ctx: Pointer,
        callback: MpvRenderUpdateCallback?,
        callbackCtx: Pointer?,
    )

    fun mpv_render_context_update(ctx: Pointer): Long

    fun mpv_render_context_render(ctx: Pointer, params: Pointer): Int

    fun mpv_render_context_report_swap(ctx: Pointer)

    fun mpv_render_context_free(ctx: Pointer)

    interface MpvRenderUpdateCallback : Callback {
        fun invoke(ctx: Pointer?)
    }

    @Structure.FieldOrder("type", "data")
    open class MpvRenderParam : Structure() {
        @JvmField var type: Int = 0
        @JvmField var data: Pointer? = null
    }

    @Structure.FieldOrder("event_id", "error", "reply_userdata", "data")
    open class MpvEvent : Structure() {
        @JvmField var event_id: Int = 0
        @JvmField var error: Int = 0
        @JvmField var reply_userdata: Long = 0L
        @JvmField var data: Pointer? = null
    }

    @Structure.FieldOrder("name", "format", "data")
    open class MpvEventProperty(pointer: Pointer) : Structure(pointer) {
        @JvmField var name: String? = null
        @JvmField var format: Int = 0
        @JvmField var data: Pointer? = null

        init {
            read()
        }
    }

    @Structure.FieldOrder("reason", "error")
    open class MpvEventEndFile(pointer: Pointer) : Structure(pointer) {
        @JvmField var reason: Int = 0
        @JvmField var error: Int = 0

        init {
            read()
        }
    }

    @Structure.FieldOrder("prefix", "level", "text")
    open class MpvEventLogMessage(pointer: Pointer) : Structure(pointer) {
        @JvmField var prefix: String? = null
        @JvmField var level: String? = null
        @JvmField var text: String? = null

        init {
            read()
        }
    }

    companion object {
        const val MPV_FORMAT_NONE = 0
        const val MPV_FORMAT_STRING = 1
        const val MPV_FORMAT_FLAG = 3
        const val MPV_FORMAT_INT64 = 4
        const val MPV_FORMAT_DOUBLE = 5

        const val MPV_EVENT_NONE = 0
        const val MPV_EVENT_SHUTDOWN = 1
        const val MPV_EVENT_LOG_MESSAGE = 2
        const val MPV_EVENT_START_FILE = 6
        const val MPV_EVENT_END_FILE = 7
        const val MPV_EVENT_FILE_LOADED = 8
        const val MPV_EVENT_SEEK = 20
        const val MPV_EVENT_PLAYBACK_RESTART = 21
        const val MPV_EVENT_PROPERTY_CHANGE = 22

        const val MPV_END_FILE_REASON_EOF = 0
        const val MPV_END_FILE_REASON_ERROR = 4

        const val MPV_RENDER_PARAM_INVALID = 0
        const val MPV_RENDER_PARAM_API_TYPE = 1
        const val MPV_RENDER_PARAM_SW_SIZE = 17
        const val MPV_RENDER_PARAM_SW_FORMAT = 18
        const val MPV_RENDER_PARAM_SW_STRIDE = 19
        const val MPV_RENDER_PARAM_SW_POINTER = 20

        const val MPV_RENDER_UPDATE_FRAME = 1L
    }
}
