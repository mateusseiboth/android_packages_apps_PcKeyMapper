package org.lineageos.pckeymapper

import android.graphics.Color

/**
 * Colors of the overlays drawn over a game. They do not follow the app's theme: the backdrop is the game, so
 * every piece of text sits on its own dark scrim (or carries a dark outline) and reads the same in both themes.
 */
object OverlayColors {
    val SCRIM: Int = Color.argb(210, 20, 20, 20)
    val HINT_SCRIM: Int = Color.argb(200, 20, 20, 20)
    val TEXT: Int = Color.WHITE
    val TEXT_OUTLINE: Int = Color.argb(230, 0, 0, 0)
    const val TEXT_OUTLINE_RADIUS_DP = 3
}
