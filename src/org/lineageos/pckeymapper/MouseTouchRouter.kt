package org.lineageos.pckeymapper

import android.os.Handler
import android.view.MotionEvent
import org.lineageos.pckeymapper.core.KeyMapEngine
import org.lineageos.pckeymapper.core.MouseButtons

/**
 * The mouse outside aim while the service takes it (the hidden mouse, "Mouse clicks as touch", or a layout that maps a
 * mouse button or the wheel): the left button is one finger at the pointer, down, drag and up, and the rest of the
 * mouse goes to [rest]. Over the game, a press that starts on a button the mapping takes goes to the engine as that
 * binding up to its release, and so does a press of a taken button during the left button's finger; a turn of the
 * wheel the mapping takes goes to the engine whatever is pressed. A press that
 * starts on another button belongs to [rest] until the mouse goes up, so a left click in the middle of a right
 * drag stays part of that drag. The system hands over a whole source, never one button, which is why the rest
 * of the mouse has to be routed here too.
 *
 * The source is taken on the whole display, so a press that starts where the game is not seen (outside its
 * window, or over a window drawn above it: the taskbar, the Start menu, a panel, another app) belongs to
 * [outside] up to its release, whatever the button, and the hover and the wheel there go to [outside] too.
 *
 * Over the game, [rest] is the [HiddenMouse] in both modes: the game gets no mouse event at all, not even the
 * hover. A game that switches its input mode by the last device it heard from (Unreal Engine) would otherwise
 * stay in mouse mode, and every injected mouse hover would cancel the finger's pointers in the dispatcher. The
 * pointer is still drawn by the system from the physical mouse.
 */
class MouseTouchRouter(
    private val engine: KeyMapEngine,
    private val rest: MouseRest,
    private val outside: MouseRest,
    /** Whether the game is the window seen at the event's place. */
    private val isOverGame: (MotionEvent) -> Boolean,
    /** Where the event is, as fractions of the game window. */
    private val placeOf: (MotionEvent) -> Pair<Float, Float>,
) {
    private var gesture: (MotionEvent) -> Unit = ::routeLoose

    fun route(event: MotionEvent) {
        if (isMappedWheel(event)) return engine.onWheel(wheelOf(event), event.getAxisValue(MotionEvent.AXIS_HSCROLL))
        gesture(event)
        if (event.actionMasked in GESTURE_ENDS) gesture = ::routeLoose
    }

    /** A direction of the wheel bound as a key, or a scroll control, over the game: the mapping takes it first. */
    private fun isMappedWheel(event: MotionEvent) =
        event.actionMasked == MotionEvent.ACTION_SCROLL && isOverGame(event) && engine.isTakingWheel(wheelOf(event))

    /** The finger and the mapped buttons go up and a press handed on is cancelled; the next press starts afresh. */
    fun release() {
        engine.mouseTouchUp()
        engine.releaseMouseButtons()
        rest.release()
        outside.release()
        gesture = ::routeLoose
    }

    /**
     * No button down: hover and the wheel, or the press that starts a gesture. The rest of a press this router did not
     * see start (the aim had the mouse then) is dropped.
     */
    private fun routeLoose(event: MotionEvent) {
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN) return startGesture(event)
        if (action !in LOOSE_ACTIONS) return
        if (!isOverGame(event)) return outside.onLoose(event)
        rest.onLoose(event)
    }

    private fun startGesture(event: MotionEvent) {
        gesture = findGesture(event)
        gesture(event)
    }

    private fun findGesture(event: MotionEvent): (MotionEvent) -> Unit {
        if (!isOverGame(event)) return outside::onGesture
        val button = MouseButtons.ALL.firstOrNull { event.buttonState and it != 0 }
        if (button != null && engine.isTakingButtonOutsideAim(button)) return ::routeButtons
        return if (event.isButtonPressed(MotionEvent.BUTTON_PRIMARY)) ::routeTouch else rest::onGesture
    }

    private fun routeTouch(event: MotionEvent) {
        TOUCH_STEPS[event.actionMasked]?.invoke(this, event)
    }

    /** A press that started on a mapped button: every button pressed meanwhile is a binding too, or nothing. */
    private fun routeButtons(event: MotionEvent) {
        BUTTON_STEPS[event.actionMasked]?.invoke(this, event)
    }

    /** A button pressed or let go: the engine takes it when a control is bound to it, otherwise it is dropped. */
    private fun sendButton(event: MotionEvent, isDown: Boolean) {
        engine.onMouseButton(event.actionButton, isDown)
    }

    private fun press(event: MotionEvent) {
        if (!event.isButtonPressed(MotionEvent.BUTTON_PRIMARY)) return
        val (x, y) = placeOf(event)
        engine.mouseTouchDown(x, y)
    }

    private fun move(event: MotionEvent) {
        val (x, y) = placeOf(event)
        engine.mouseTouchMove(x, y)
    }

    private fun lift(event: MotionEvent) {
        if (event.isButtonPressed(MotionEvent.BUTTON_PRIMARY)) return
        engine.mouseTouchUp()
    }

    /** The mouse went up: the finger and any button mapped during the press let go. */
    private fun endPress() {
        engine.mouseTouchUp()
        engine.releaseMouseButtons()
    }

    private companion object {
        val GESTURE_ENDS = setOf(MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL)
        val LOOSE_ACTIONS = setOf(
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE, MotionEvent.ACTION_HOVER_EXIT, MotionEvent.ACTION_SCROLL,
        )

        val TOUCH_STEPS: Map<Int, (MouseTouchRouter, MotionEvent) -> Unit> = mapOf(
            MotionEvent.ACTION_DOWN to { r, e -> r.press(e) },
            MotionEvent.ACTION_BUTTON_PRESS to { r, e ->
                r.sendButton(e, isDown = true)
                r.press(e)
            },
            MotionEvent.ACTION_MOVE to { r, e -> r.move(e) },
            MotionEvent.ACTION_BUTTON_RELEASE to { r, e ->
                r.sendButton(e, isDown = false)
                r.lift(e)
            },
            MotionEvent.ACTION_UP to { r, _ -> r.endPress() },
            MotionEvent.ACTION_CANCEL to { r, _ -> r.endPress() },
        )

        val BUTTON_STEPS: Map<Int, (MouseTouchRouter, MotionEvent) -> Unit> = mapOf(
            MotionEvent.ACTION_BUTTON_PRESS to { r, e -> r.sendButton(e, isDown = true) },
            MotionEvent.ACTION_BUTTON_RELEASE to { r, e -> r.sendButton(e, isDown = false) },
            MotionEvent.ACTION_UP to { r, _ -> r.engine.releaseMouseButtons() },
            MotionEvent.ACTION_CANCEL to { r, _ -> r.engine.releaseMouseButtons() },
        )
    }
}

internal fun wheelOf(event: MotionEvent) = event.getAxisValue(MotionEvent.AXIS_VSCROLL)

/** What the mouse does besides the left button's finger. */
interface MouseRest {
    /** Hover and the wheel, with no button down. */
    fun onLoose(event: MotionEvent)

    /** Every event of a press that did not start on the left button, from its down to its up. */
    fun onGesture(event: MotionEvent)

    fun release() {}
}

/**
 * The mouse where the game is not seen (outside its window, or under the taskbar, the Start menu, a panel or
 * another app), in both modes: every button, the wheel and the hover are injected back as they came, so those
 * windows get their clicks. It is not used over the game, where the mouse never reaches the game as a mouse. Injected events all share one device in the dispatcher, the
 * mapped fingers included, and a mouse press there would end the fingers' gesture. So nothing is handed on while
 * a finger is down: hover and the wheel are dropped meanwhile, and a press that starts then is dropped up to its
 * release.
 */
class ForwardedMouse(private val engine: KeyMapEngine, private val injector: TouchInjector) : MouseRest {
    /** The last event of the press handed on, kept until its up, so the press can be cancelled. */
    private var open: MotionEvent? = null
    private var isDropping = false

    override fun onLoose(event: MotionEvent) {
        if (engine.hasFingersDown) return
        injector.forward(event)
    }

    override fun onGesture(event: MotionEvent) {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) isDropping = engine.hasFingersDown
        if (isDropping) return
        injector.forward(event)
        keep(event)
    }

    private fun keep(event: MotionEvent) {
        open?.recycle()
        open = null
        if (event.actionMasked in ENDS) return
        open = MotionEvent.obtain(event)
    }

    override fun release() {
        isDropping = false
        val last = open ?: return
        open = null
        last.action = MotionEvent.ACTION_CANCEL
        injector.forward(last)
        last.recycle()
    }

    private companion object {
        val ENDS = setOf(MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL)
    }
}

/**
 * The hidden mouse: the game sees no mouse at all, so only the wheel does something, a short swipe at the
 * pointer (up on the wheel drags the finger down, like a touch scroll).
 */
class HiddenMouse(
    private val engine: KeyMapEngine,
    private val handler: Handler,
    private val placeOf: (MotionEvent) -> Pair<Float, Float>,
) : MouseRest {
    override fun onLoose(event: MotionEvent) {
        val axis = wheelOf(event)
        if (event.actionMasked != MotionEvent.ACTION_SCROLL || axis == 0f || engine.isMouseTouching) return
        val (x, y) = placeOf(event)
        val target = (y + Math.signum(axis) * SCROLL_STEP).coerceIn(0f, 1f)
        engine.mouseTouchDown(x, y)
        engine.mouseTouchMove(x, target)
        handler.postDelayed({ engine.mouseTouchUp() }, SCROLL_MS)
    }

    override fun onGesture(event: MotionEvent) = Unit

    private companion object {
        const val SCROLL_STEP = 0.08f
        const val SCROLL_MS = 40L
    }
}
