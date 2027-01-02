# PcKeyMapper

Key mapping for games on LineageOS for PCs. Keyboard keys and the mouse become touches on chosen places of
the game's window, the way the key mapping tools of the PC Android emulators work. Games like Call of Duty
Mobile only show their touch controls; with this app they are played with keyboard and mouse.

Platform signed priv-app in `system_ext`, Kotlin and Jetpack Compose for the settings, plain views for the
overlays. The mapping rules live in `core/` (plain Kotlin, no Android) and `src/` reads the device.

## What it does

- **Profile per game** (one per package name), saved on the device (`files/profiles/<package>.json`).
  Each profile can be turned on or off. The mapping starts by itself when that game has the focus and
  stops when it loses it.
- **Editor over the running game.** Open it with the shortcut (default `Ctrl + Shift + K`) or with
  *Edit layout* in the app. Add controls, drag them over the game's own buttons, drag the corner to
  resize, press keys to assign them, Save. The tool panel moves by dragging its bar (or its background), like a
  window, and *Hide tools* folds it to that bar and the status line, so the game's buttons under it can be
  reached (#606).
- **Controls**
  - *Tap*: a key or a mouse button taps a point. Press is touch down, release is touch up, so holding works.
  - *Joystick*: four keys (WASD by default, any keys) drag a finger around a center with a radius,
    diagonals included.
  - *Aim*: the mouse drags a camera finger that goes down in the middle of a region, with a sensitivity. The aim
    key (default `F1`, per profile) switches between aim mode (mouse captured, pointer hidden) and the normal
    mouse. Like BlueStacks, the finger goes down once and stays down for as long as the aim is on: every mouse
    event moves it at once, by the whole step, without rounding, and nothing stops it at the edge of the region,
    the window or the screen (its place may go negative or past the screen size), so a long turn never stalls
    and never starts a new touch. It lifts only when the aim is turned off, another camera takes the mouse (free
    look), the layout or the game changes or the key mapper stops; and, as a safety valve, when it drifts more
    than 28000 px from the window's corner (several full turns in one direction), it lifts and goes down again in
    the middle with the same step. The first touch of the aim goes down a touch slop (12 px) behind the middle and
    crosses it with its first move, so the game does not eat the first small move; a touch again while aiming goes
    down right in the middle, since the slop read as a jump of the camera (#807). The aim key also works in a layout without an
    aim, while the aim is on, so the mouse can always be given back.
    Like BlueStacks' *Aim, Pan and Shoot*, the aim also fires. Its *fire* binding (*Left click* by default, any
    mouse button, key or gamepad button) puts a second finger down on the *fire point* (the game's fire button,
    set with *Fire point* in the editor) and holds it there, still, while held; letting go lifts only that finger.
    The camera finger keeps following the mouse the whole time, X and Y, through bursts and scoping, so the player
    turns and pulls against the recoil while firing. The fire button itself is never dragged. Without a fire point
    the aim does not fire (profiles saved before this have none).
    Its *release key* (*X* by default, a keyboard key) frees the mouse for a moment, the way BlueStacks' "release
    mouse" key does: both aim fingers lift, the pointer comes back and clicks work as they do outside aim (a mouse,
    or touches with *Mouse clicks as touch*). In *hold* mode (the default for a new aim) the mouse is free only while
    the key is held and the aim comes back when it is let go; in *toggle* mode the same key aims again on its next
    press. The *Free mouse* button of the editor switches the mode. It only acts while aiming or freed, never
    reaches the game and puts no finger down; a key another control of the layout uses stays that control's.
  - *Scroll*: a short drag of one finger, centered on a point, along one axis. Two keys (up or left, down or
    right) and the mouse wheel start it; a held key keeps scrolling. The length of one scroll (*Step*), the
    axis and its reversal (*Direction*) and whether the wheel takes part (*Wheel*) are set in the editor.
  - *Swipe*: one key press drags a finger from point A to point B in a set time (100, 200, 400 or 800 ms)
    and lifts it. Letting go early does not cut it short.
  - *Pinch*: two fingers on a horizontal line through a point move apart (zoom in) or together (zoom out),
    from two keys or the wheel (wheel up zooms in), then lift. A held key repeats.
  - *Free look*: a key held turns the mouse into a second camera on its own region. A finger goes down in
    the middle of the region and the mouse drags it with the sensitivity of this control (X and Y apart), with
    no edge, like the aim's finger. Letting go of the key lifts it. The normal aim lets its finger go meanwhile and picks up again after.
    If the mouse was not aiming, holding the key switches the aim on and letting go switches it back off.
  - *Layouts*: a profile holds one or more layouts, each a full set of controls (for example walking, driving,
    inventory). The *layout key* (`schemeKey`, F2 when the second layout is added) switches to the next one:
    everything the old layout held lets go, the new controls and key labels take over, and a short note with
    the layout name shows at the top of the game (it never takes a touch). The aim state stays as it was. A game
    always starts on its first layout. Old profiles load as one layout.
  - *Skill* (MOBA style cast): holding the key puts a finger on the skill button; the mouse pointer, seen
    from a *center point* (usually the character), drags it: the farther the pointer is from the center, the
    farther the finger is from the button, up to the circle's radius when the pointer is *range* away.
    Letting go of the key lifts the finger, which casts. An optional *cancel point* (the game's cancel button)
    takes the finger while the pointer is over that spot, and an optional cancel key does the same at once:
    the cast is dropped. The mouse comes to the app only while a skill key is held; the pointer stays visible.
  - *Gamepad*: buttons (`KEYCODE_BUTTON_*` and the pad's d-pad keys) and axes (triggers, the hat, sticks as
    on/off past 60%) are bindings like keys, in every *Set key* slot (press the button or push the axis). An
    *Analog stick* can be added to a *Joystick* (the finger distance from the center follows the deflection,
    with a 15% dead zone), to *Aim* and to *Free look* (the deflection is the camera speed). The aim key and
    the layout key stay keyboard keys.
  - Mouse buttons are mapped like keys. A tap on *Right click*, *Middle click* or another button fires outside aim
    too; a tap on *Left click* fires while aiming, and outside aim only in a layout without an aim (with an aim,
    the left click stays the pointer's click outside aim). The aim's own fire acts only while aiming. While a
    layout maps a mouse button or a direction of the wheel this way, the mouse outside aim works over the game as
    with *Mouse clicks as touch* (below): the left button is a finger at the pointer, the mapped buttons and the
    wheel go to their controls, and the rest of the mouse does nothing there. A held tap keeps its finger still on
    its button while the mouse keeps moving the aim's finger, the same way the aim's own fire works. Use one or the
    other for the same button: with both, two fingers go down.
  - *Wheel up* and *Wheel down* are two more bindings, apart from each other (for example the next and the
    previous weapon). They go in the slot of a tap, the aim's fire, a skill and its cancel, and a swipe: turn the
    wheel while *Set key* waits for that slot. Each notch is one tap of the control (down 30 ms, then up, at least
    30 ms before the next); a fast spin taps once per notch, the notches that come faster wait in a line (up to 8),
    so none is lost and none becomes a held press. High resolution wheels count whole notches. A bound direction
    of the wheel never reaches the game as a scroll and goes before a scroll or pinch control with *Wheel* on; the
    other direction is, outside aim, a short swipe at the pointer, as with *Mouse clicks as touch*. A bound direction
    works while aiming and outside aim. The key labels show *Wheel up* or *Wheel down*.
  - Several fingers at once with stable pointer ids: moving with the joystick while aiming and firing.
- **Hint** at the top of the game window: which mode is on and how to open the editor. It fades by itself
  and has a close button; it can be turned off in the settings.
- **Key labels over the game**: while the mapping runs, each control shows its key on its place, as a small
  key cap. The overlay is not touchable (`FLAG_NOT_TOUCHABLE`), so injected touches go through it. It hides
  on pause, in the editor and when the game leaves the front. The strength is set in the app
  (*Keys over the game*, 0 to 100 in steps of 10, 0 is off; `labelOpacity` in `settings.json`, default 70).
- **Hide keyboard and mouse from this game** (switch on the game card, off by default, `hideInput` in the
  profile file): some games detect a physical keyboard and mouse and switch to their own controls. With it
  on, while the mapping runs, the game is told there is no keyboard or mouse and none of their events reach
  it (the system keys, Meta, Alt, volume and power, still work). Touches, aiming and the shortcuts keep
  working, and outside aim the mouse is turned into touches at the pointer (left button, drag and wheel), so
  menus still work. It ends on pause, in the editor and when the game leaves the front. The app writes the
  secure setting `pc_keymapper_hide_uid` (the game's uid); `PcTabletModeController` and the input dispatcher
  read it. Without the matching system change the switch does nothing.
- **Mouse clicks as touch** (switch on the game card, off by default, `mouseTouch` in the profile file): for
  games that ignore the mouse and only take touches. While the mapping runs, outside aim, the left button
  becomes one finger at the pointer (click = tap, drag = swipe), next to the fingers of the mapped keys. The
  game does not get the left click as a mouse click too, nor any other mouse event: the right and middle
  buttons do nothing there, the pointer moving is not sent (so a game that follows the last device used,
  like Unreal Engine ones, stays in touch mode), and the wheel is a short swipe at the pointer (a scroll
  control with *Wheel* still takes it). The cursor stays on the screen, and the aim takes the mouse as always. Outside the game window, and over windows drawn above it
  (taskbar, Start menu, panels, other apps), the mouse stays a mouse, with every button. It ends on pause, in the editor, when
  the game leaves the front, when the switch goes off and when the service stops; a finger still down goes up
  then.
- **Keep aim touches inside the game** (switch on the game card, off by default, `aimInWindow` in the profile
  file): for games whose camera stops turning, or is slow to come back, after a long turn. The camera finger of
  aim and free look then stays inside the game window and goes down again in the middle at its edge, instead of
  following the mouse past the edge (#697, "The aim finger past the screen edge").
- **Keep aim touches inside the aim area** (switch on the game card, off by default, `aimInArea` in the profile
  file): for games whose camera stops while turning, most often to the left, because the camera finger crossed
  into the game's movement stick or another control's area. The camera finger of aim and free look then stays
  inside the region drawn for it in the editor and goes down again in its middle at the region's edge. A smaller
  region re-centers sooner. It wins over the switch above (#782).
- **Aim update interval** (settings, 0 to 20 ms in steps of 1, `aimIntervalMs` in `settings.json`, default 0):
  0 moves the aim's finger as soon as the mouse moves. A longer interval moves it at most once per interval, by
  all the movement meanwhile, for a game that turns unevenly with many small steps (#695).
- **Settings** (the app): the list of games with a profile, on/off, sensitivity, the shortcuts, export and
  import of a profile as a `.keymap.json` file. On a wide window the mapping switch and the shortcuts sit in
  a column on the left and the games are cards in a grid on the right, with each game's icon.

Shortcuts (changeable in the settings): `Ctrl + Shift + K` opens or closes the editor, `Ctrl + Shift + M`
pauses or resumes the mapping of the game in front. The shortcut keys never reach the game.

## How to use

1. Open **Key Mapper** and turn *Key mapping* on (it switches its accessibility service on).
2. *Add game*, pick the game. It opens and the editor appears over it. Or open the game yourself and press
   `Ctrl + Shift + K`.
3. *Joystick*, *Tap* and *Aim* add a control. Drag it over the game's button or stick, drag the corner to
   resize (down to 1% of the screen's short side). The arrow keys move the selected control by 1 dp, by 10 dp
   with Shift. *Set key* asks for the key of the selected control (the four directions in turn for a joystick;
   for a tap you can click a mouse button or turn the mouse wheel up or down instead). *Aim key* sets the key
   that toggles the aim. Hover a control button, or long press it, to read in the status line what the control
   does in a game (a tooltip shows the same line).
   *Sens -* and *Sens +* change the sensitivity of the selected aim control. The *Axis* button picks what they
   change: X, Y or both (the aim label shows `x` and `y`).
   *Repeat* (with a tap selected) turns on autofire: off, 50, 100 or 200 ms. While the key is held, the finger
   goes down and up again at that interval. `Delete` removes a control.
   With an aim selected, *Set key* asks for the fire binding (click a mouse button or press a key) and then the
   release key (Esc keeps only the first); *Free mouse: hold* / *Free mouse: toggle* switches how the release key
   works; *Fire point* waits for a click on the game's fire button and *No fire
   point* removes it. The fire point shows as a ring with a dot, labelled with the fire key.
   *Scroll* adds a scroll control: drag it to the place to scroll (a list, a map), *Set key* asks for the two
   keys, *Step -* and *Step +* (or the corner) change how far it scrolls, *Direction* picks vertical or
   horizontal and whether it is reversed, *Wheel* lets the mouse wheel scroll there. With no scroll control
   the wheel keeps doing what it did (a short swipe at the pointer while the mouse is hidden or with
   *Mouse clicks as touch*).
   *Swipe* adds a swipe: the ring with the dot is where the finger starts, the ring with the arrow is where
   it ends. Drag the body to move both, drag the arrow end to change only B, *Set key* asks for the key and
   *Time* cycles how long the drag takes.
   *Pinch* adds a pinch zoom: the big circle is how far the fingers reach, the small one where they start;
   *Step -* and *Step +* set how much of the way they travel, the corner resizes the circle, *Set key* asks
   for the zoom in and zoom out keys and *Wheel* lets the wheel zoom (off by default, so it does not
   fight a scroll control for the wheel; with several controls on the wheel, the first one gets it).
   *Free look* adds a free look region: drag it over the camera area of the game, *Set key* asks for the
   key to hold (Left Alt by default), *Sens -*, *Sens +* and *Axis* work as for *Aim*.
   *New layout* adds an empty layout and opens it; the first button of that row (*Layout 1 of 2: name*)
   goes to the next layout to edit; *Rename layout* asks for a name (type it, Enter saves, Esc cancels);
   *Delete layout* removes the open one (the last one cannot be deleted); *Layout key* sets the key that
   switches layouts while playing. Up to 8 layouts. In the file, one unnamed layout is still saved as
   `controls`; more are saved as `schemes: [{name, controls}]` and `schemeKey` (version stays 1, both read).
   *Gamepad*: with the control selected, *Set key* also takes a gamepad button or a pushed axis (a trigger
   or the hat gives `Pad LT`, `Pad D-pad X-`). *Analog stick* (joystick, aim, free look) then waits for you to
   move a stick of the gamepad: the left or right stick picks its two axes. A joystick with a stick follows the
   deflection (a small push is a small step of the finger); the keys of the same joystick keep working.
   *Skill* adds a skill: drag the big circle over the skill button of the game (the corner sets how far the
   finger can go), *Set key* asks for the skill key and then, optionally, the cancel key (Esc keeps only the
   first). *Center point* and *Cancel point* wait for a click on the game to place the cross (center, usually
   the character) and the ring with the X (the cancel button); *No cancel point* removes the ring. *Step -* and
   *Step +* change the pointer distance that stands for the full reach.
4. *Keys over the game* in the settings sets how strongly the keys show on the controls while you play
   (slide to *Off* to hide them). They never take a touch and go away when you pause.
5. *Save*. The mapping is live. Press the aim key to capture the mouse, press it again to get it back.

## Technical decisions

Everything below was checked in this tree's source (frameworks/base and frameworks/native), not assumed.

### Injecting touches: `InputManager.injectInputEvent`, not uinput

The app is platform signed, so it holds `INJECT_EVENTS`. The engine produces frames (which finger goes
down, moves or up, with the full list of fingers) and `TouchInjector` turns each into one multi-pointer
`MotionEvent` (`SOURCE_TOUCHSCREEN`, `TOOL_TYPE_FINGER`, `ACTION_POINTER_DOWN/UP` with the pointer index,
pointer ids chosen by the engine and kept from down to up), injected asynchronously on the game's display.

Why not a virtual touchscreen through uinput: it needs a native helper with access to `/dev/uinput`,
sepolicy, a display association for the new device and a build of C++ code, for the same result. The
dispatcher treats an injected touch like a real one: the game receives ordinary fingers. Injected events
get the virtual device id (-1, `VIRTUAL_KEYBOARD_ID` in `InputDispatcher::injectInputEvent`), so the dispatcher
keeps their touch state apart from the real touchscreen's and the mouse's, and they work together.

### The aim finger past the screen edge

The held aim finger may move to coordinates outside the window and the display. Read in this tree, nothing on
the path of an injected touch clamps or drops them:

- `InputManagerGlobal.injectInputEvent` and `InputManagerService.injectInputEventToTarget` check the permission
  and the mode only; `nativeInjectInputEvent` copies the `MotionEvent` as it is.
- `InputDispatcher::injectInputEvent` checks the action, the pointer count and the pointer ids
  (`validateMotionEvent`), never the coordinates. `transformMotionEntryForInjectionLocked` maps them from the
  logical display to the display space with an affine transform, which keeps a point outside outside. Injected
  events skip the accessibility input filter (it is on the `notifyMotion` path only), so the app's own mouse
  capture does not see its touches. The stream checks (`InputVerifier`, on injection and in `InputPublisher`)
  look at the actions and the pointer ids; the coordinates are not passed on to them.
- `findTouchedWindowTargets` hit-tests a touch only on its first down (and the down of each new finger). A move
  goes to the windows that hold its pointer, whatever its place; only a `SLIPPERY` window lets a single finger
  move to another window, and a point off the display finds none. The window transform is applied when the event
  is sent, again without clamping.
- A real finger never leaves the screen, and some games stop a touch at the window's right and bottom edges (the
  touch keeps its place there, so the camera stops turning and does not come back until the finger has travelled
  back inside). For those the game card's *Keep aim touches inside the game* (`aimInWindow`) keeps the finger
  2 px inside the window (`AimBound.WINDOW`): when a step would take it out, it lifts and goes down again in the
  middle of its region with that step, right in the middle (a touch slop behind, as for the first touch, made the
  camera jump at every edge, #807). A step longer than the way to the edge stops at the edge. Off (the default), the finger may leave the window up to
  the bound below (`AimBound.DRIFT`).
- The region of the aim only placed the finger's first touch; nothing kept the finger in it. Games that read a
  touch as the camera only while it is over their look area (Gameloft's Modern Combat and N.O.V.A. Legacy keep the
  movement stick on the left half) stop turning once the finger crosses into another control's area. With the
  default region (the right half, middle at 72.5% of the width) a turn to the left reaches the left half after
  22.5% of the width, before a turn to the right reaches the window's edge at 27.5%, so the camera got stuck
  mostly to the left (#782). *Keep aim touches inside the aim area* (`aimInArea`) keeps the finger 2 px inside
  the region (`RectBound` of the region, the same clamp as `AimBound.WINDOW`, which is the window's `RectBound`)
  and re-centers it there the same way; a smaller region re-centers sooner.
- `PointerCoords` are 32-bit floats from end to end. The finger's place is kept as a double and turned into a
  float only for each event, so rounding never piles up; at 28000 px a float is still exact to about 1/500 px.
  Past that bound the finger goes down again in the middle (`LookFinger.DRIFT_LIMIT_PX`), which keeps the screen
  coordinates inside 16 bits even for a window placed a 4K screen's width away from the screen's corner.

### Capturing keys and mouse while the game keeps the focus: an accessibility service

- **Keys**: `AccessibilityService.onKeyEvent` with `FLAG_REQUEST_FILTER_KEY_EVENTS` sees every key before
  the game and returns true to consume it (`KeyboardInterceptor`). Mapped keys, the aim key and the
  shortcuts are consumed; every other key reaches the game.
- **Mouse**: `AccessibilityServiceInfo.setMotionEventSources(SOURCE_MOUSE)` makes
  `AccessibilityInputFilter` (the `FLAG_FEATURE_INTERCEPT_GENERIC_MOTION_EVENTS` stage) hand every mouse
  event to the service and keep it from the rest of the system. The app turns this on only while the aim
  is on, a skill is held, the mouse is hidden, *Mouse clicks as touch* is on or the layout maps a mouse button
  or the wheel outside aim (`KeyMapEngine.readsMouseOutsideAim`, #606), so in normal mouse mode the game gets
  the mouse untouched. While aiming, the moves that arrive before the main thread reaches them are added up into
  one move of the camera finger (`SessionController.queueAimMove`): a 1000 Hz mouse sent more injections than
  the thread could keep up with, and keys and clicks waited behind them (#606). The move carries the time of the
  newest mouse event in it (`eventTimeNanos`, through `TouchInjector.injectAt`), not the time it is sent: stamped
  when sent, moves that waited went out close together, several milliseconds of movement looked like a step made
  at once and the wait before it like a finger at rest, and games that turn by the finger's speed (and Android's
  touch resampling) turned too fast and then too slow (#697). Every injected event carries nanoseconds
  (`MotionEvent.obtainNanoseconds`; milliseconds put fast moves 0 or 2 ms apart at random) and never an earlier
  time than the one before it. Keys, buttons, the wheel and the gamepad carry the time of their own event too
  (#807): stamped with the time of now, a key went out ahead of the mouse moves of the same moment, and the moves
  after it, held back to keep the order, went out with one and the same time, a step made in no time that games
  read as a burst of speed while firing and walking. Frames of no event (autofire, gestures, a stick's tick) are
  set back by how late the last event came in (up to 50 ms), so they stay on the same time line. With an *Aim
  update interval* the move waits until that long after the last one (`SessionController.findAimMoveAt`). Finger ids go out in the order they
  were given back (`PointerPool`, the first ones from 0, always under 10): with the lowest free id, a finger that
  lifted and one that went down in the same game frame shared an id, and Unity games read them as one touch that
  never lifted (#807). Relative movement comes from
  `AXIS_RELATIVE_X/Y` (set for every mouse event by `CursorInputMapper` and kept by `PointerChoreographer`),
  so the screen edge does not stop the aim. Button presses are `ACTION_BUTTON_PRESS/RELEASE`. While aiming, the
  mouse going up (`ACTION_UP`, `ACTION_CANCEL`) lets go of every mapped button, and an event whose `buttonState`
  shows a held button up lets go of it, so a lost release no longer keeps the fire pressed (#807). While aiming the
  app also asks for `SOURCE_MOUSE_RELATIVE`: a game that requests pointer capture itself gets the mouse as
  relative events of that source, and the aim then keeps working (those events only aim, they have no place on
  the screen).
- **Mouse clicks as touch** (`MouseTouchRouter`): the system hands over the whole mouse source, never one
  button. A press that starts on the left button becomes the mouse finger of the engine. It takes an id from
  the same pool as the mapped fingers and gives it back on its release, so it stays under 10:
  Unreal Engine games drop touches with an index of 10 and up (#290). Over the game, a press that starts on a
  button a tap is bound to goes to that binding up to the mouse's release, and a turn of the wheel the layout
  takes goes to its control whatever is pressed (#606). Over the game any other press and the hover are dropped (`HiddenMouse`, as
  in the hidden mouse; injected hover made the dispatcher cancel the finger's pointers and kept games like
  UE4 in mouse mode, #290) and the wheel is a short swipe. Where the game is not seen they go to the window
  with `InputManager.injectInputEvent`, unchanged (`ForwardedMouse`). Injected events skip the accessibility filter, so they are not
  taken again. The dispatcher files every injected event under one device (`VIRTUAL_KEYBOARD_ID`), the
  mapped fingers included, and a mouse press there would end the fingers' gesture: so nothing is handed on
  while a finger is down (the hover and the wheel are dropped meanwhile, and a press that starts then is
  dropped up to its release). When the mode ends, or the aim starts, the mouse finger goes up and a press
  handed on is cancelled. The source is taken on the whole display, so the router first asks `WindowStack`
  whether the game is the window seen at the pointer: inside its bounds, and the top window at that point
  (from `getWindowsOnAllDisplays()`, layer order, touchable regions) belongs to the game's task. If not (the
  taskbar, the Start menu, the notification or quick settings panel, another app, the hint), the press goes on
  as a mouse whatever the button, with its moves and release, and the hover and the wheel there too; this
  holds with the mouse hidden as well (#383). The window list is read again after each window change event and
  on the one second poll, not on every mouse move.
- **Raw mouse**: while aiming the app calls `InputManager.setMouseScalingEnabled(false, display)`
  (`SET_POINTER_SPEED`), so the pointer acceleration does not bend the aim.
- **Pointer hidden**: the consumed mouse still moves the cursor drawn by the system, and nothing but
  `InputManagerInternal` could hide it. That needs one small framework change (below).
- **Giving the mouse back**: the mouse source, the hidden cursor and the raw mouse are worked out again from the
  state of the session (`SessionController.syncInput`) after every key, every mouse event, pause, the editor, the
  game starting or stopping (focus gone, another app, the profile changed) and on every refresh (window events
  and the one second poll), so a change that was missed mends itself. A source change is remembered only once
  the system took it. The cursor and the mouse speed belong to the display and outlive the app: the service puts
  them back on every display when it starts (a run that died while aiming), when it stops or is destroyed, and from its uncaught
  exception handler before the process dies.
- **Fingers on the way out**: stopping, pausing, leaving the game and switching layouts lift every finger with
  ordinary ups. The uncaught exception handler first cancels the fingers still down (`TouchInjector.cancelOpen`,
  one `ACTION_CANCEL` with the pointers of the last frame), so a held fire button does not keep firing. It also
  keeps later touches working: the dispatcher checks one stream of injected events per display for all injecting
  apps (`InputVerifier` in `InputDispatcher::shouldRejectInjectedMotionLocked`) and refuses a new down while an
  old stream still has pointers down. A process killed outright (no handler runs) can still leave a stream open.
- **Firing while aiming** (BlueStacks' *Aim, Pan and Shoot*, checked by a reporter with Pointer Location): the aim's
  fire binding (`fire` in the aim's entry of the profile file, default `mouse:1`) puts a finger at the fire point
  (`fireX`, `fireY`; absent means no fire) and keeps it there, still, while held. A tap on a mouse button, a key or
  a gamepad trigger does the same on its own point. The mouse moves only the aim's finger (`AimHandler`, every
  handler but a free look held gets `onMouseMove`, and only the camera fingers use it), so it never stops while
  firing. All fingers are pointers of one stream (`ACTION_POINTER_DOWN/UP` with the pointer index, ids from
  `PointerPool` kept from down to up, pointers in id order as the touchscreen mapper sends them). The aim's rare
  re-anchor past 28000 px lifts and puts down only its own finger, as a `POINTER_UP`/`POINTER_DOWN` pair, and the
  fire finger stays down through it. Aim off, the release key, pause, leaving the game and a crash (the cancel
  above) lift the fire finger of a mouse button like any other; one on a key stays while the key is held.
  The `dragAim` option of tap controls written by earlier builds (a drag shot) is ignored on load.
- **Wheel as two bindings**: `wheel:1` (up) and `wheel:-1` (down) in a binding field of the profile file, next to
  `key:`, `mouse:`, `pad:` and `axis:`. Profiles without them load as before; a build without wheel bindings reads
  such a field as not set. `KeyMapEngine.onWheel` sends a bound direction to `WheelTaps` (`core/Wheel.kt`) and only
  the other direction to a control with *Wheel* on. `WheelNotches` adds up the parts of a notch that high
  resolution wheels send and splits a value of several notches. Each notch is a press and a release of the binding
  through the same route as a key, timed by the engine tick (the fast one, 15 ms, while taps are waiting), so a
  game that samples touches once a frame sees every tap. While aiming the service has the whole mouse, so a bound
  wheel never reaches the game; outside aim `MouseTouchRouter` takes it first (`isTakingWheel`). The editor reads
  `ACTION_SCROLL` on its canvas while a slot in the control's `wheelSlots` waits, and ignores the rest of the same
  spin so it does not fill the next slot.
- **Releasing the mouse while aiming**: the aim's `releaseKey` (default `key:52`, X; absent means X, null means
  none) is read by `KeyMapEngine` next to the aim key, before the mapped keys, only while aiming or freed and only
  when no control of the layout maps that key. Pressing it turns the aim off and remembers that it was freed
  (`isAimSuspended`, the hint says which key aims again); in toggle mode pressing it again turns the aim on. With
  `releaseHold: true` (the aim's `isReleaseHold`) the key down frees the mouse and the key up aims again; the mode
  is read at the key down, auto-repeat is ignored, and the key up does nothing when the aim key, a layout switch,
  pause or leaving the game already ended the freed state (`releaseAll` clears it). A profile saved before the
  option has no `releaseHold` and loads as toggle; a new aim control holds. Its key up is taken too, so the game
  never sees it. The aim key also aims again from there.
  The mouse's side buttons (back and forward) also reach the system as `KEYCODE_BACK` and
  `KEYCODE_FORWARD` key events of the mouse source (`synthesizeButtonKeys` in `CursorInputMapper`), which the key
  filter of the service does not see (it takes keyboard sources only), so the game gets Back too: map the left,
  right or middle button for fire and scope.

Why not pointer capture (`View.requestPointerCapture`): `InputDispatcher::requestPointerCapture` ignores the
request unless the window asking is the focused one (`InputDispatcher.cpp`, "window does not have focus").
An overlay would have to take the focus from the game, and games that pause when their window loses the
focus would pause. The accessibility route keeps the game focused.

Why not a touchable overlay that eats the mouse: a targeted or untargeted injected touch is hit-tested
against windows by position, so a touchable overlay on top of the game would receive the injected fingers.

The app turns its own accessibility service on through `WRITE_SECURE_SETTINGS` (listed in
`etc/privapp-permissions-pckeymapper.xml`). While it is on, Android reports accessibility as enabled.

### Overlays: `TYPE_ACCESSIBILITY_OVERLAY`

Windows of this type, added from the accessibility service, sit at layer 31 in `WindowManagerPolicy`, above
the navigation bar and taskbar (24) and any app window, in fullscreen and in freeform (desktop mode), and
need no overlay permission. The editor covers the display, never takes the focus (the game keeps it and
keys reach the editor through the service) and is touchable; the hint is a small window that lets touches
through while the mouse is captured and whenever a control of the profile lies under it (a finger injected there
would press the hint instead of the game, #673). Every overlay goes on the game's display: the service's own window manager
only holds the overlay token of the default display, so the editor, the hint, the key labels and the layout note
are added through `createDisplayContext` of the game's display, and the editor follows the game when it moves to
another display (#507).

Colors: the settings screen follows the system theme (`KeyMapperTheme` wraps it in a `Surface`, so text outside
a card also gets the scheme's content color). The overlays sit over a game, so they do not follow the theme:
each piece of text is on its own dark scrim (toolbar, hint) or has a dark outline (control labels), and the
editor's buttons use the dark device theme. The colors are in `OverlayColors`.

### Gamepad input path (read in this tree's frameworks/base and frameworks/native)

- **Buttons** reach `onKeyEvent` like the keyboard. A gamepad device gets the `KEYBOARD`, `DPAD` and `GAMEPAD`
  classes in `InputDevice.cpp`, so `KeyboardInputMapper` makes its key events with the source
  `SOURCE_KEYBOARD | SOURCE_DPAD | SOURCE_GAMEPAD`, and `AccessibilityInputFilter.getEventStreamState` accepts
  them (`isFromSource(SOURCE_KEYBOARD)`), then `KeyboardInterceptor` hands them to the service. The session
  tells a pad button from a key by `isFromSource(SOURCE_GAMEPAD)`.
- **Sticks, triggers and the hat** are generic motion events of `SOURCE_JOYSTICK` (`JoystickInputMapper`).
  `AccessibilityServiceInfo.setMotionEventSources` accepts `SOURCE_JOYSTICK`, and
  `anyServiceWantsGenericMotionEvent` matches it, so `onMotionEvent` gets them while the app asks for it: only
  while the layout reads an axis, or while the editor is open to assign one. They are consumed, not
  observed: the game does not see the pad meanwhile (observing is `setObservedMotionEventSources`, hidden and
  flagged, not used).
- Not run on a real gamepad yet (no device was available).

### The input thread's priority

There is no fixed wait on the path of a key, a click or the aim: no sleep and no timer between the event and its
touch. The keys and the mouse reach the service on the app's main thread (the accessibility service's callbacks
run on its main executor) and the touches are injected from it. The app is a bound service, not the app in front,
so that thread ran at the normal priority while the game kept the cores busy, and each event could wait for a
turn on the CPU. While a game is mapped the thread runs at `THREAD_PRIORITY_URGENT_DISPLAY`, the priority of
Android's InputReader and InputDispatcher threads (`SessionController.raiseInputPriority`, set again for every
game since ActivityManager puts the saved priority back when the app's own window leaves the front, #695). The
rest of the way, the accessibility input filter and the hand over to the service in system_server, is the
framework's.

### The engine tick is on demand

Autofire, gestures and a gamepad stick that turns the camera run on a 15 ms tick (30 ms when the layout has no
autofire or gesture). The aim does not use the tick: each mouse event moves its finger right away, and the finger
has no idle lift. The tick starts after an input that made a handler active (`ControlHandler.isActive`: autofire
key held, gesture running, stick deflected) and stops by itself when every handler is idle, so a profile with
gesture controls does not wake the device 66 times a second while nothing happens.

### Which game is in front, and where

`ActivityTaskManager.getTasks` (`REAL_GET_TASKS`): the focused, visible standard task of the display that has
the keyboard, on any display (every display has a focused task; `getTasks` lists them first, from the top
display, and the display with the input focus is the top one), with `topActivityMainWindowFrame` (the window without the caption) or the task bounds. Controls
are saved as fractions of that window, so a profile follows the window when it moves or is resized (the
service looks again on every accessibility window event and once a second while a profile is enabled).

### Framework change (separate commit, local branch `keymapper` of frameworks/base, not pushed)

`Input: let a privileged app hide the mouse pointer of a display`: `IInputManager.setMousePointerVisible`
and `InputManager.setMousePointerVisible(visible, displayId)`, guarded by `SET_POINTER_SPEED` like
`setMouseScalingEnabled`, calling the existing per display `pointerIconVisible` of
`InputManagerService`. Java and AIDL only. The app calls it by name, so on an image without the commit
everything works and only the cursor stays on screen while aiming. The hidden state belongs to the display:
the app sets it back when the aim ends, the game loses the focus, the service stops or starts again, and before
the app process dies of an exception.

### The game hub reads which games have a profile

Many games never set Android's game category, so the game hub (PcGames) also lists every app that has a
profile here. `ProfilesProvider` (`content://org.lineageos.pckeymapper.profiles/packages`, column `package`)
gives their package names, behind the signature permission
`org.lineageos.pckeymapper.permission.READ_PROFILES`. It reads the same `KeyMapperStore` as the settings, so a
profile saved or deleted shows in the hub the next time it reads the list.

## Files

```
core/src/.../core/   Keys (key codes, hotkeys, bindings), Geometry, Control (tap, joystick, aim, free look, skill, scroll), Gestures (timed fingers: glide, scroll, swipe, pinch),
                     Wheel (wheel notches and the taps of wheel up and wheel down),
                     Engine (touch surface, pointer ids, handlers, KeyMapEngine), Profile (with layouts),
                     MiniJson, ProfileCodec (profile and settings files)
src/.../             KeyMapperService (accessibility service), SessionController (what runs now),
                     TouchInjector, MouseTouchRouter, PointerControl, InputHider, GameWindowTracker, KeyMapperStore, ServiceEnabler,
                     EditorOverlay, HintOverlay, SchemeToast, LabelsOverlay, ControlLabels, BindingLabels, MainActivity, ui/ (Compose settings),
                     ProfilesProvider (the games with a profile, for the game hub)
etc/                 privapp permissions
tools/typecheck.sh   compiles core and src on the host, no Android build
```

## Checking without a build

`tools/typecheck.sh` compiles `core/` and `src/` with the tree's Kotlin compiler and Compose plugin against
the androidx jars and the framework jar of an earlier build (`out/soong/.intermediates`, or the directory in
`$KEYMAPPER_JARS` holding `framework.jar` and `kotlinx_coroutines.jar`). `core/` is compiled first as its own
module, the way Soong builds it, so a smart cast that only works inside one module fails here as it would in
the build. It builds no APK.

## Limits

- Needs the accessibility service on. Some games or anti-cheat checks look at it.
- The game on any display, one game at a time: the one on the display that has the keyboard. The wheel only reaches the mapping while the mouse is aiming, hidden from the game or turned into touches; wheel up or wheel down bound to a control then takes it, then a scroll control, and without either it is a short swipe at the pointer (mouse hidden only). Outside aim, with the mouse a plain mouse, a bound wheel still scrolls the game, as mouse buttons still click it.
- Injected touches go to whatever is under the finger: a window of another app over the game would get them.
- With the keyboard and mouse hidden, the mouse turns into one finger outside aim, over the game window: left button = touch (click = tap, drag = swipe), wheel = a short swipe at the pointer. The other buttons do nothing there. Over other windows and the taskbar the mouse works as usual.
- With *Mouse clicks as touch*, the game gets no right or middle click and no hover; outside the game window,
  while a mapped key holds a finger down, the window gets no right or middle click, wheel or hover either, and
  a right drag that started before a mapped key goes down may be cut short.
- The pointer is hidden only with the frameworks/base commit; without it the cursor stays visible.
- While aiming, a real touchscreen still reaches the game; the keyboard mapped keys do not.
- Written without access to a device build: see CLAUDE.md for what has not been run.
