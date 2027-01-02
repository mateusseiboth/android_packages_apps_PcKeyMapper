package org.lineageos.pckeymapper

import android.hardware.input.InputManager
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import org.lineageos.pckeymapper.core.TouchAction
import org.lineageos.pckeymapper.core.TouchFrame
import org.lineageos.pckeymapper.core.TouchPoint
import kotlin.math.max

/**
 * Turns the touch frames of the engine into real multi-pointer MotionEvents (touchscreen source) and
 * injects them through InputManager, so the game sees ordinary fingers with the ids the engine chose.
 */
class TouchInjector(private val inputManager: InputManager) {
    private var downTimeNanos = 0L

    /** The time of the last event sent: the next one never carries an earlier time. */
    private var lastEventNanos = 0L

    /** While [injectAt] runs: the time of the input event its frames carry. 0 sends them with the time of now. */
    private var sourceNanos = 0L

    /** How late the last input event came in: frames of no event (the tick) are set back by it, see [stampNanos]. */
    private var sourceLagNanos = 0L

    /** The fingers still down after the last frame, and the window they went down in. Read by the crash guard. */
    @Volatile
    private var open: OpenStream? = null

    private class OpenStream(val pointers: List<TouchPoint>, val window: GameWindow)

    /** [window] is the game window now; the frame's points are fractions of it. */
    fun inject(frame: TouchFrame, window: GameWindow) {
        val now = stampNanos()
        if (frame.action == TouchAction.DOWN && frame.pointers.size == 1) downTimeNanos = now
        val event = buildEvent(frame, window, now)
        inputManager.injectInputEvent(event, InputManager.INJECT_INPUT_EVENT_MODE_ASYNC)
        event.recycle()
        open = findOpen(frame, window)
    }

    /**
     * The frames [block] makes carry [timeNanos], the time the input event happened, instead of the time they are sent.
     * Moves that waited in the queue go out late and together; stamped with the time they were sent, several
     * milliseconds of movement looked to the game like a step made at once, and the wait before it like a finger at
     * rest, so games that turn by the speed of the finger, and Android's own touch resampling, turned too fast and then
     * too slow (#697). Keys and buttons carry their own event's time too: stamped with the time of now, a key went out
     * ahead of the mouse moves of the same moment, and every move after it, held back to stay in order, went out with
     * the same time as the one before, a step made in no time that the game read as a burst of speed (#807).
     */
    fun <T> injectAt(timeNanos: Long, block: () -> T): T {
        val previous = sourceNanos
        sourceNanos = timeNanos
        sourceLagNanos = (SystemClock.uptimeNanos() - timeNanos).coerceIn(0L, MAX_LAG_NANOS)
        return try {
            block()
        } finally {
            sourceNanos = previous
        }
    }

    /**
     * Nanoseconds, as the input system keeps them: milliseconds made fast moves 0 or 2 ms apart at random. A frame of
     * no input event (autofire, a gesture, a stick) is set back by the lateness of the last event, so it stays on the
     * events' time line and does not push the moves after it to one time (#807). The stream never goes back in time.
     */
    private fun stampNanos(): Long {
        val time = sourceNanos.takeIf { it > 0L } ?: (SystemClock.uptimeNanos() - sourceLagNanos)
        lastEventNanos = max(lastEventNanos, time)
        return lastEventNanos
    }

    private fun findOpen(frame: TouchFrame, window: GameWindow): OpenStream? {
        val down = frame.pointers.filterNot { frame.action == TouchAction.UP && it.id == frame.pointerId }
        return down.takeIf { it.isNotEmpty() }?.let { OpenStream(it, window) }
    }

    /**
     * The process is dying with fingers down (a held fire button and the aim's finger): the stream is cancelled. Without
     * it the game keeps the fingers pressed, and the dispatcher, which checks one stream of injected events per display
     * for every app that injects (`InputVerifier`), refuses each new touch down after the restart as "pointers already
     * down".
     */
    fun cancelOpen() {
        val stream = open ?: return
        open = null
        val frame = TouchFrame(TouchAction.MOVE, stream.pointers.first().id, stream.pointers)
        val event = buildEvent(frame, stream.window, stampNanos())
        event.action = MotionEvent.ACTION_CANCEL
        inputManager.injectInputEvent(event, InputManager.INJECT_INPUT_EVENT_MODE_ASYNC)
        event.recycle()
    }

    /**
     * A mouse event the service took, handed on to the game as it was. The dispatcher files it under the virtual
     * device of every injected event, the fingers above included.
     */
    fun forward(event: MotionEvent) {
        inputManager.injectInputEvent(event, InputManager.INJECT_INPUT_EVENT_MODE_ASYNC)
    }

    private fun buildEvent(frame: TouchFrame, window: GameWindow, nowNanos: Long): MotionEvent {
        val count = frame.pointers.size
        val properties = Array(count) { MotionEvent.PointerProperties() }
        val coords = Array(count) { MotionEvent.PointerCoords() }
        frame.pointers.forEachIndexed { index, point ->
            properties[index].id = point.id
            properties[index].toolType = MotionEvent.TOOL_TYPE_FINGER
            coords[index].x = window.bounds.left + point.x * window.bounds.width()
            coords[index].y = window.bounds.top + point.y * window.bounds.height()
            coords[index].pressure = 1f
            coords[index].size = 1f
        }
        val index = frame.pointers.indexOfFirst { it.id == frame.pointerId }
        return MotionEvent.obtainNanoseconds(
            downTimeNanos, nowNanos, encodeAction(frame.action, index, count), count, properties, coords,
            0, 0, 1f, 1f, DEVICE_ID, 0, InputDevice.SOURCE_TOUCHSCREEN, window.displayId, 0,
            MotionEvent.CLASSIFICATION_NONE,
        )
    }

    /** The first finger down and the last finger up are plain DOWN and UP, the others carry their index. */
    private fun encodeAction(action: TouchAction, index: Int, count: Int): Int {
        val shifted = index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
        val isOnly = count == 1
        return when (action) {
            TouchAction.MOVE -> MotionEvent.ACTION_MOVE
            TouchAction.DOWN -> if (isOnly) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_POINTER_DOWN or shifted
            TouchAction.UP -> if (isOnly) MotionEvent.ACTION_UP else MotionEvent.ACTION_POINTER_UP or shifted
        }
    }

    private companion object {
        // Not a real device: the dispatcher keeps its own touch state for it, apart from the touchscreen's.
        const val DEVICE_ID = 0

        /** An event that waited longer than this (a busy thread) does not set the tick's frames further back. */
        const val MAX_LAG_NANOS = 50_000_000L
    }
}
