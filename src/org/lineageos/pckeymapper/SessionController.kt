package org.lineageos.pckeymapper

import android.content.pm.PackageManager
import android.graphics.Rect
import android.hardware.input.InputManager
import android.view.InputDevice
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.lineageos.pckeymapper.core.Hotkey
import org.lineageos.pckeymapper.core.KeyCodes
import org.lineageos.pckeymapper.core.KeyMapEngine
import org.lineageos.pckeymapper.core.KeymapperSettings
import org.lineageos.pckeymapper.core.PadAxes
import org.lineageos.pckeymapper.core.Profile
import org.lineageos.pckeymapper.core.WindowSize
import kotlin.math.max

/**
 * Decides what the app is doing now. The game in front with an enabled profile starts the mapping; the
 * editor hotkey opens the editor over it; leaving the game stops everything. Keys and the mouse come in
 * from the accessibility service and go down a short list of routes, the first that takes the event wins.
 */
class SessionController(private val service: KeyMapperService) {
    private val store = KeyMapperStore.get(service)
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val tracker = GameWindowTracker(service.packageName)
    private val windowStack = WindowStack(service)
    private val inputManager = service.getSystemService(InputManager::class.java)
    private val injector = TouchInjector(inputManager)
    private val pointer = PointerControl(inputManager)
    private val inputHider = InputHider(service)
    private val labels = BindingLabels(service)

    private var game: ActiveGame? = null
    private var editor: EditorOverlay? = null
    private var editorPackage: String? = null
    private var pendingEditor: PendingEditor? = null
    private var isTicking = false
    private var consumedSources = 0
    private val swallowedKeys = mutableSetOf<Int>()
    private val dismissedHints = mutableSetOf<String>()

    private val pollRunnable = object : Runnable {
        override fun run() {
            refresh()
            if (isPollNeeded()) handler.postDelayed(this, POLL_MS)
        }
    }
    private val tickRunnable = object : Runnable {
        override fun run() {
            game?.engine?.onTick(SystemClock.uptimeMillis())
            isTicking = isTicking && isTickNeeded()
            if (isTicking) handler.postDelayed(this, findTickMs())
        }
    }
    private val keyRoutes: List<(KeyEvent) -> Boolean> = listOf(::routeHotkey, ::routeEditor, ::routeGame)

    /** The aim's mouse movement not handed to the engine yet, and the time of its newest event: see [queueAimMove]. */
    private var pendingDx = 0f
    private var pendingDy = 0f
    private var pendingAimNanos = 0L
    private var isAimMoveQueued = false
    private var lastAimMoveAt = 0L
    private val aimMoveRunnable = Runnable { flushAimMove() }

    private inner class ActiveGame(var window: GameWindow, val profile: Profile) {
        var isPaused = false
        val engine = KeyMapEngine(profile, SystemClock::uptimeMillis, { frame -> injector.inject(frame, window) }) { index ->
            onSchemeChanged(this, index)
        }
        private val forwarded = ForwardedMouse(engine, injector)
        val mouse = MouseTouchRouter(
            engine, HiddenMouse(engine, handler) { event -> fractionOf(this, event) }, forwarded,
            isOverGame = { event -> isGameUnder(this, event) },
            placeOf = { event -> fractionOf(this, event) },
        )

        /** The hint, the key labels and the layout note go on the game's display, whichever it is. */
        private val overlayContext = service.createOverlayContext(window.displayId)
        val hint = HintOverlay(overlayContext)
        val labelsOverlay = LabelsOverlay(overlayContext, labels)
        val schemeToast = SchemeToast(overlayContext)

        /**
         * The hidden mouse, "Mouse clicks as touch", or a layout that maps a mouse button or the wheel outside aim: the
         * service then takes the mouse outside aim, and over the game the left button is a finger at the pointer. A
         * mapped button or wheel only reaches the app while it takes the mouse.
         */
        val isMouseTouch: Boolean get() = profile.isInputHidden || profile.isMouseTouch || engine.readsMouseOutsideAim

        init {
            engine.setWindow(findSize(window))
        }

        fun updateWindow(newWindow: GameWindow) {
            window = newWindow
            engine.setWindow(findSize(newWindow))
        }

        fun hideOverlays() {
            hint.hide()
            labelsOverlay.hide()
            schemeToast.hide()
        }
    }

    /** The layout key was pressed: the labels follow the new layout and a short note says which one it is. */
    private fun onSchemeChanged(active: ActiveGame, index: Int) {
        syncLabels()
        val name = active.profile.schemes[index].name.ifBlank { service.getString(R.string.scheme_default_name, index + 1) }
        active.schemeToast.show(active.window, name)
    }

    private class PendingEditor(val packageName: String, val expiresAt: Long)

    /** A run of the app that died while aiming left the pointer hidden and the mouse taken: both go back first. */
    fun start() {
        releaseInput()
        scope.launch {
            combine(store.profiles, store.settings) { _, _ -> Unit }.collect { refresh() }
        }
        refresh()
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        closeEditorWindow()
        stopGame()
        releaseInput()
        scope.cancel()
    }

    /** The mouse, the cursor, the mouse speed and the keyboard back to the system and the game, unconditionally. */
    fun releaseInput() {
        pointer.reset(service.findDisplayIds())
        consumedSources = -1
        applyMotionSources(0)
        inputHider.show()
    }

    /** The process is about to die: the fingers still down are cancelled, so none stays pressed in the game. */
    fun cancelTouches() = injector.cancelOpen()

    /** The settings page asks for the editor of a game it is about to bring to the front. */
    fun requestEditor(packageName: String) {
        pendingEditor = PendingEditor(packageName, SystemClock.uptimeMillis() + PENDING_MS)
        refresh()
    }

    fun onWindowEvent() {
        windowStack.invalidate()
        handler.removeCallbacks(refreshRunnable)
        handler.postDelayed(refreshRunnable, EVENT_DEBOUNCE_MS)
    }

    private val refreshRunnable = Runnable { refresh() }

    private fun isPollNeeded() = game != null || editor != null || pendingEditor != null ||
        store.profiles.value.values.any { it.isEnabled }

    private fun refresh() {
        windowStack.invalidate()
        val window = tracker.findFocused()
        openPendingEditor(window)
        syncEditor(window)
        syncGame(window)
        syncInput()
        syncHide()
        syncLabels()
        handler.removeCallbacks(pollRunnable)
        if (isPollNeeded()) handler.postDelayed(pollRunnable, POLL_MS)
    }

    private fun openPendingEditor(window: GameWindow?) {
        val pending = pendingEditor ?: return
        if (SystemClock.uptimeMillis() > pending.expiresAt) pendingEditor = null
        if (window?.packageName != pending.packageName) return
        pendingEditor = null
        openEditor(window)
    }

    private fun syncEditor(window: GameWindow?) {
        val open = editor ?: return
        if (window == null) return
        if (window.packageName != editorPackage) return closeEditor()
        if (window.displayId != open.displayId) return moveEditor(open, window)
        open.updateWindow(window)
    }

    /** The game went to another display: the editor goes there too, with the changes not saved yet. */
    private fun moveEditor(open: EditorOverlay, window: GameWindow) {
        open.dismiss()
        editor = buildEditor(window, open.draft).also { it.show() }
    }

    private fun syncGame(window: GameWindow?) {
        val profile = window?.let { store.findProfile(it.packageName) }?.takeIf { it.isEnabled }
        if (window == null || profile == null || editor != null) return stopGame()
        val current = game
        val isSameGame = current != null && current.window.packageName == window.packageName &&
            current.window.displayId == window.displayId && current.profile == profile
        if (isSameGame) return current!!.updateWindow(window)
        startGame(window, profile)
    }

    private fun startGame(window: GameWindow, profile: Profile) {
        stopGame()
        raiseInputPriority()
        game = ActiveGame(window, profile)
        updateHint()
    }

    /**
     * Keys and the mouse reach the service on this thread, and the touches leave from it. The app is not the one in
     * front, so the thread ran at the normal priority while the game kept the cores busy, and every key and mouse event
     * could wait for its turn on the CPU before it became a touch (#695). Android's own input threads (InputReader,
     * InputDispatcher) run at this priority. Set again for every game, since the system puts the main thread back when
     * the app's own window leaves the front; it stays otherwise, the thread sleeps while nothing comes in.
     */
    private fun raiseInputPriority() {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY) }
    }

    private fun stopGame() {
        dropAimMove()
        val current = game ?: return
        current.mouse.release()
        current.engine.releaseAll()
        game = null
        syncInput()
        syncHide()
        current.hideOverlays()
    }

    private fun togglePause() {
        val current = game ?: return
        current.isPaused = !current.isPaused
        current.mouse.release()
        current.engine.releaseAll()
        syncInput()
        syncHide()
        syncLabels()
        updateHint()
    }

    private fun toggleEditor(window: GameWindow) {
        if (editor != null) return closeEditor()
        openEditor(window)
    }

    private fun openEditor(window: GameWindow) {
        stopGame()
        val profile = store.findProfile(window.packageName) ?: Profile(window.packageName, findLabel(window.packageName))
        editorPackage = window.packageName
        editor = buildEditor(window, profile).also { it.show() }
        syncInput()
    }

    /** On the game's display: an overlay added through the service itself only reaches the default display. */
    private fun buildEditor(window: GameWindow, profile: Profile) = EditorOverlay(
        service.createOverlayContext(window.displayId), window, profile, labels, ::saveFromEditor, ::closeEditor,
    )

    private fun saveFromEditor(profile: Profile) {
        store.saveProfile(profile.copy(isEnabled = true))
        closeEditor()
    }

    private fun closeEditor() {
        closeEditorWindow()
        refresh()
    }

    private fun closeEditorWindow() {
        editor?.dismiss()
        editor = null
        editorPackage = null
        syncInput()
    }

    private fun findLabel(packageName: String): String = runCatching {
        val packages = service.packageManager
        packages.getApplicationLabel(packages.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))).toString()
    }.getOrDefault(packageName)

    /**
     * Brings the tick, the pointer and the mouse in line with what runs now. Every change of state ends here (keys,
     * pause, editor, game started or stopped, focus gone) and so does the poll, so a missed change mends itself.
     */
    private fun syncInput() {
        syncTick()
        syncCapture()
        syncMouseConsumed()
    }

    /**
     * The pointer is hidden (and the mouse raw) exactly while the aim is on and the mapping runs. The aim takes the
     * mouse first: a click turned into a finger, or a press handed on to the game, lets go when it starts.
     */
    private fun syncCapture() {
        val current = game
        val wantsCapture = current != null && !current.isPaused && current.engine.isAimActive
        if (wantsCapture == pointer.isCaptured) return
        if (wantsCapture) startCapture(current) else pointer.restore()
        updateHint()
    }

    private fun startCapture(current: ActiveGame?) {
        val active = current ?: return
        active.mouse.release()
        pointer.capture(active.window.displayId)
    }

    /** On demand: only while a handler is active (a held autofire key, a gesture running, a finger of the aim down). */
    private fun isTickNeeded(): Boolean {
        val current = game ?: return false
        return !current.isPaused && current.engine.isBusy
    }

    /** Called after every input: starts the tick when something became active, the tick itself stops when all is idle. */
    private fun syncTick() {
        val wantsTick = isTickNeeded()
        if (wantsTick == isTicking) return
        isTicking = wantsTick
        handler.removeCallbacks(tickRunnable)
        if (wantsTick) handler.postDelayed(tickRunnable, findTickMs())
    }

    private fun findTickMs() = if (game?.engine?.needsFastTick == true) AUTOFIRE_TICK_MS else TICK_MS

    /**
     * The service takes the mouse from the game while aiming, and while its left button is turned into touches (which
     * includes a layout that maps a mouse button or the wheel outside aim).
     * While aiming it also takes the captured mouse (SOURCE_MOUSE_RELATIVE), so the aim keeps working when the game
     * asks for pointer capture itself. It takes the gamepad sticks while the layout reads an axis (and while the
     * editor waits for one).
     */
    private fun syncMouseConsumed() {
        val aim = if (pointer.isCaptured) InputDevice.SOURCE_MOUSE or InputDevice.SOURCE_MOUSE_RELATIVE else 0
        val mouse = if (isTouchingWithMouse() || isFollowingPointer()) InputDevice.SOURCE_MOUSE else 0
        val pad = if (isReadingPadAxes()) InputDevice.SOURCE_JOYSTICK else 0
        applyMotionSources(aim or mouse or pad)
    }

    /** Remembered only once the system took it, so a change that did not reach it is sent again on the next sync. */
    private fun applyMotionSources(sources: Int) {
        if (sources == consumedSources) return
        if (service.setMotionSources(sources)) consumedSources = sources
    }

    /** A skill cast held needs the pointer position, so the mouse comes to the service for as long as the key is down. */
    private fun isFollowingPointer(): Boolean {
        val current = game ?: return false
        return !current.isPaused && current.engine.wantsPointer
    }

    private fun isReadingPadAxes(): Boolean {
        if (editor != null) return true
        val current = game ?: return false
        return !current.isPaused && current.engine.usesPadAxes
    }

    private fun isTouchingWithMouse(): Boolean {
        val current = game ?: return false
        return !current.isPaused && current.isMouseTouch
    }

    private fun isHidingInput(): Boolean {
        val current = game ?: return false
        return !current.isPaused && current.profile.isInputHidden
    }

    /**
     * The game does not see the keyboard and mouse exactly while its mapping runs (not paused, not in the
     * editor) and the profile asks for it. Written again on every refresh: the system also clears it by
     * itself when the focus leaves the game, and this puts it back when the game returns.
     */
    private fun syncHide() {
        syncMouseConsumed()
        val current = game
        if (!isHidingInput() || current == null) return inputHider.show()
        inputHider.hide(current.window.packageName)
    }

    /** The key labels show exactly while the mapping runs (not paused, not in the editor) and are not turned off. */
    private fun syncLabels() {
        val current = game ?: return
        val opacity = store.settings.value.labelOpacity
        if (current.isPaused || opacity <= 0) return current.labelsOverlay.hide()
        current.labelsOverlay.show(current.window, current.profile.withActiveScheme(current.engine.schemeIndex), opacity)
    }

    private fun updateHint() {
        val current = game ?: return
        val settings = store.settings.value
        val isHidden = !settings.isHintShown || current.window.packageName in dismissedHints
        if (isHidden) return current.hint.hide()
        val text = buildHintText(current, settings)
        val isTouchableAt = { area: Rect -> !pointer.isCaptured && !hasControlIn(current, area) }
        current.hint.show(current.window, text, isTouchableAt) { dismissedHints.add(current.window.packageName) }
    }

    /**
     * Whether a control of any layout of the game lies in [area] of the screen. The note over it then lets touches
     * through, or the finger of that control would press the note instead of the game (#673). Every layout counts,
     * since the layout key can switch while the note shows.
     */
    private fun hasControlIn(game: ActiveGame, area: Rect): Boolean {
        val size = findSize(game.window)
        val origin = game.window.bounds
        return game.profile.schemes.flatMap { it.controls }.any { control ->
            val b = control.findBounds(size)
            val onScreen = Rect(
                origin.left + b.left.toInt(), origin.top + b.top.toInt(),
                origin.left + b.right.toInt(), origin.top + b.bottom.toInt(),
            )
            Rect.intersects(area, onScreen)
        }
    }

    private fun releaseHintRes(current: ActiveGame) =
        if (current.engine.isReleaseHoldMode) R.string.hint_aim_release_hold else R.string.hint_aim_release

    private fun suspendedHintRes(current: ActiveGame) =
        if (current.engine.isReleaseHoldMode) R.string.hint_aim_suspended_hold else R.string.hint_aim_suspended

    private fun buildHintText(current: ActiveGame, settings: KeymapperSettings): String {
        val editorKeys = labels.ofHotkey(settings.editorHotkey)
        val aimKey = labels.ofKey(current.profile.aimToggleKey)
        val releaseKey = current.engine.releaseKey.takeIf { it != KeyCodes.NONE }?.let(labels::ofKey)
        return when {
            current.isPaused -> service.getString(R.string.hint_paused, labels.ofHotkey(settings.pauseHotkey))
            pointer.isCaptured && releaseKey != null -> service.getString(releaseHintRes(current), aimKey, releaseKey)
            pointer.isCaptured -> service.getString(R.string.hint_aim, aimKey)
            current.engine.isAimSuspended && releaseKey != null -> service.getString(suspendedHintRes(current), releaseKey)
            else -> service.getString(R.string.hint_on, editorKeys)
        }
    }

    // Keys

    /**
     * The touches a key makes carry the key's own time ([TouchInjector.injectAt]), and the aim's movement queued before
     * it goes out first, so the stream keeps the order the hand made (#807).
     */
    fun onKeyEvent(event: KeyEvent): Boolean {
        flushAimMove()
        val isConsumed = injector.injectAt(event.eventTimeNanos) { keyRoutes.any { it(event) } }
        syncInput()
        return isConsumed
    }

    private fun routeHotkey(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (event.action == KeyEvent.ACTION_UP) return swallowedKeys.remove(code)
        if (code in swallowedKeys) return true
        val action = HOTKEY_ACTIONS.firstOrNull { (select, _) ->
            select(store.settings.value).isMatching(code, event.metaState)
        }?.second ?: return false
        val window = tracker.findFocused() ?: return false
        swallowedKeys.add(code)
        action(this, window)
        return true
    }

    private fun routeEditor(event: KeyEvent): Boolean {
        val open = editor ?: return false
        open.onKey(event)
        return true
    }

    private fun routeGame(event: KeyEvent): Boolean {
        val current = game?.takeUnless { it.isPaused } ?: return false
        val isDown = event.action == KeyEvent.ACTION_DOWN
        if (event.isFromSource(InputDevice.SOURCE_GAMEPAD)) return current.engine.onPadButton(event.keyCode, isDown)
        return current.engine.onKey(event.keyCode, isDown)
    }

    // Mouse (only arrives while the service consumes it: aiming, a skill held, the hidden mouse, or clicks as touch)

    /** The touches a button, the wheel or a stick makes carry the event's own time, like the aim's moves (#807). */
    fun onMotionEvent(event: MotionEvent) {
        try {
            injector.injectAt(event.eventTimeNanos) { routeMotion(event) }
        } finally {
            syncInput()
        }
    }

    private fun routeMotion(event: MotionEvent) {
        if (event.isFromSource(InputDevice.SOURCE_JOYSTICK)) routePad(event) else routeMouse(event)
    }

    /** Sticks, triggers and the hat: every axis the profile can read goes to the engine, or to the editor that waits for one. */
    private fun routePad(event: MotionEvent) {
        val open = editor
        if (open != null) return PadAxes.ALL.forEach { open.onPadAxis(it, event.getAxisValue(it)) }
        val current = game?.takeUnless { it.isPaused } ?: return
        PadAxes.ALL.forEach { current.engine.onPadAxis(it, event.getAxisValue(it)) }
    }

    /** A captured mouse (the game asked for pointer capture) has no place on the screen, only movement: it only aims. */
    private fun routeMouse(event: MotionEvent) {
        val current = game?.takeUnless { it.isPaused } ?: return
        val isCapturedByGame = event.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE)
        if (current.engine.wantsPointer && !isCapturedByGame) trackPointer(current, event)
        if (current.engine.isAimActive) return routeAim(current, event)
        if (isCapturedByGame || !current.isMouseTouch) return
        current.mouse.route(event)
    }

    /**
     * Movement is added up ([queueAimMove]); a button, the wheel or the mouse going up first hands on the movement before
     * it. Then a mapped button that the event shows up lets go: its release got lost, and the fire stayed pressed (#807).
     */
    private fun routeAim(current: ActiveGame, event: MotionEvent) {
        routeAimEvent(current, event)
        releaseLostButtons(current.engine, event.buttonState)
    }

    private fun routeAimEvent(current: ActiveGame, event: MotionEvent) {
        if (event.actionMasked in POINTER_ACTIONS) {
            val dx = event.getAxisValue(MotionEvent.AXIS_RELATIVE_X)
            return queueAimMove(dx, event.getAxisValue(MotionEvent.AXIS_RELATIVE_Y), event.eventTimeNanos)
        }
        flushAimMove()
        AIM_ROUTES[event.actionMasked]?.invoke(current.engine, event)
    }

    /** The movement queued goes out before the release, so the stream keeps its order. */
    private fun releaseLostButtons(engine: KeyMapEngine, buttonState: Int) {
        if (!engine.hasLostMouseRelease(buttonState)) return
        flushAimMove()
        engine.releaseMouseButtonsNotIn(buttonState)
    }

    /**
     * A fast mouse (500 or 1000 reports a second) sends more moves than a game reads (one a frame), and injecting each
     * one on its own let the main thread fall behind the hand: keys and clicks then waited in the same queue. The moves
     * add up here and go to the engine as one when the queue reaches them, right away when nothing waits. The camera
     * finger's step is linear in the movement, so the sum lands where the single moves would. The move carries the time
     * of the newest mouse event in it ([TouchInjector.injectAt]), so the game reads the speed of the hand.
     */
    private fun queueAimMove(dx: Float, dy: Float, timeNanos: Long) {
        pendingDx += dx
        pendingDy += dy
        pendingAimNanos = timeNanos
        if (isAimMoveQueued) return
        isAimMoveQueued = true
        handler.postAtTime(aimMoveRunnable, findAimMoveAt())
    }

    /**
     * Right away with no interval set (the default). With one (Settings, 1 to 20 ms) the finger moves at most once per
     * interval, by everything the mouse did meanwhile, so the game gets steps at an even pace (#695).
     */
    private fun findAimMoveAt(): Long =
        max(SystemClock.uptimeMillis(), lastAimMoveAt + store.settings.value.aimIntervalMs)

    private fun flushAimMove() {
        val dx = pendingDx
        val dy = pendingDy
        val timeNanos = pendingAimNanos
        dropAimMove()
        if (dx == 0f && dy == 0f) return
        val engine = game?.takeUnless { it.isPaused }?.engine ?: return
        lastAimMoveAt = SystemClock.uptimeMillis()
        injector.injectAt(timeNanos) { engine.onMouseMove(dx, dy) }
    }

    private fun dropAimMove() {
        handler.removeCallbacks(aimMoveRunnable)
        isAimMoveQueued = false
        pendingDx = 0f
        pendingDy = 0f
        pendingAimNanos = 0L
    }

    /** A skill held follows the pointer: its place in the window goes to the engine on every move. */
    private fun trackPointer(game: ActiveGame, event: MotionEvent) {
        if (event.actionMasked !in POINTER_ACTIONS) return
        val (x, y) = fractionOf(game, event)
        game.engine.onPointer(x, y)
    }

    /**
     * A click there reaches the game: on its display, inside its window and under no other window (taskbar, Start
     * menu, a panel). The pointer on another display has the same coordinates over a window there.
     */
    private fun isGameUnder(game: ActiveGame, event: MotionEvent) =
        event.displayId == game.window.displayId && windowStack.isGameAt(game.window, event.x, event.y)

    private fun fractionOf(game: ActiveGame, event: MotionEvent): Pair<Float, Float> {
        val bounds = game.window.bounds
        return ((event.x - bounds.left) / bounds.width()) to ((event.y - bounds.top) / bounds.height())
    }

    private companion object {
        const val POLL_MS = 1000L
        const val TICK_MS = 30L
        const val AUTOFIRE_TICK_MS = 15L
        val POINTER_ACTIONS = setOf(MotionEvent.ACTION_HOVER_MOVE, MotionEvent.ACTION_MOVE)
        const val EVENT_DEBOUNCE_MS = 120L
        const val PENDING_MS = 20_000L

        fun findSize(window: GameWindow) =
            WindowSize(window.bounds.width().toFloat(), window.bounds.height().toFloat())

        val HOTKEY_ACTIONS: List<Pair<(KeymapperSettings) -> Hotkey, (SessionController, GameWindow) -> Unit>> = listOf(
            { s: KeymapperSettings -> s.editorHotkey } to { c: SessionController, w: GameWindow -> c.toggleEditor(w) },
            { s: KeymapperSettings -> s.pauseHotkey } to { c: SessionController, _: GameWindow -> c.togglePause() },
        )

        /**
         * Buttons, the wheel and the mouse going up while aiming; the movement goes through [queueAimMove]. The mouse up
         * (the last button released) and its cancel let go of every mapped button, as outside aim ([MouseTouchRouter]).
         */
        val AIM_ROUTES: Map<Int, (KeyMapEngine, MotionEvent) -> Unit> = mapOf(
            MotionEvent.ACTION_BUTTON_PRESS to { engine, e -> engine.onMouseButton(e.actionButton, true) },
            MotionEvent.ACTION_BUTTON_RELEASE to { engine, e -> engine.onMouseButton(e.actionButton, false) },
            MotionEvent.ACTION_UP to { engine, _ -> engine.releaseMouseButtons() },
            MotionEvent.ACTION_CANCEL to { engine, _ -> engine.releaseMouseButtons() },
            MotionEvent.ACTION_SCROLL to { engine, e -> engine.onWheel(wheelOf(e), e.getAxisValue(MotionEvent.AXIS_HSCROLL)) },
        )
    }
}
