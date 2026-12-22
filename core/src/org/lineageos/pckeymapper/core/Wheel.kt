package org.lineageos.pckeymapper.core

import kotlin.math.abs

/**
 * Whole notches out of the wheel's scroll axis. A plain wheel sends 1 per notch; a high resolution one sends parts of
 * a notch, and a fast spin can bring several in one event. The parts add up, and a turn the other way starts over.
 */
class WheelNotches {
    private var rest = 0f

    /** How many whole notches [vertical] completes, with what was left from before: positive up, negative down. */
    fun add(vertical: Float): Int {
        if (vertical * rest < 0f) rest = 0f
        rest += vertical
        val whole = (rest + Math.signum(rest) * ROUNDING).toInt()
        rest -= whole
        return whole
    }

    fun reset() {
        rest = 0f
    }

    private companion object {
        /** Parts that add up to a notch can miss it by a float rounding. */
        const val ROUNDING = 0.001f
    }
}

/**
 * The taps of one direction of the wheel: each notch is one full press and release of [binding]. The press lasts
 * [HOLD_MS] and the next one waits [GAP_MS] after the release, so a game that reads touches once a frame sees each
 * of them. Notches that come faster wait their turn (up to [MAX_WAITING]), so a fast spin loses none and never turns
 * into one long press.
 */
class WheelTaps(private val binding: Binding.Wheel, private val send: (Binding, Boolean) -> Unit) {
    private var waiting = 0
    private var isPressed = false
    private var changedAt = 0L

    /** True while a tap is down or more wait: the host keeps the tick running. */
    val isBusy: Boolean get() = isPressed || waiting > 0

    fun add(notches: Int, now: Long) {
        waiting = (waiting + abs(notches)).coerceAtMost(MAX_WAITING)
        advance(now)
    }

    /** Lets go of a press that lasted long enough, or starts the next one once the gap is over. */
    fun advance(now: Long) {
        if (isPressed) return releaseAfterHold(now)
        if (waiting == 0 || now - changedAt < GAP_MS) return
        waiting--
        isPressed = true
        changedAt = now
        send(binding, true)
    }

    private fun releaseAfterHold(now: Long) {
        if (now - changedAt < HOLD_MS) return
        isPressed = false
        changedAt = now
        send(binding, false)
    }

    /** Forgets every tap without sending anything: the controls let go by themselves (layout changed, stop). */
    fun clear() {
        waiting = 0
        isPressed = false
    }

    companion object {
        const val HOLD_MS = 30L
        const val GAP_MS = 30L
        const val MAX_WAITING = 8
    }
}
