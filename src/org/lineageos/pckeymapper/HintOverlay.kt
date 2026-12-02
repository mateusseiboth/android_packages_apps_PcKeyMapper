package org.lineageos.pckeymapper

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The small note at the top of the game window: which mode is on and how to open the editor. It fades by
 * itself and has a close button; while the mouse is captured it lets every touch through.
 */
class HintOverlay(private val context: Context) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val density = context.resources.displayMetrics.density
    private val hideRunnable = Runnable { hide() }
    private var root: LinearLayout? = null
    private var label: TextView? = null
    private var onDismiss: () -> Unit = {}

    val isShowing: Boolean get() = root != null

    fun show(window: GameWindow, text: String, isTouchable: Boolean, onDismiss: () -> Unit) {
        this.onDismiss = onDismiss
        val view = root ?: buildView().also { root = it; windowManager.addView(it, buildParams(window, isTouchable)) }
        label?.text = text
        windowManager.updateViewLayout(view, buildParams(window, isTouchable))
        handler.removeCallbacks(hideRunnable)
        handler.postDelayed(hideRunnable, VISIBLE_MS)
    }

    fun hide() {
        handler.removeCallbacks(hideRunnable)
        val view = root ?: return
        root = null
        label = null
        runCatching { windowManager.removeView(view) }
    }

    private fun dismiss() {
        hide()
        onDismiss()
    }

    private fun buildView(): LinearLayout {
        val text = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = 13f
        }
        val close = TextView(context).apply {
            this.text = "×"
            setTextColor(Color.WHITE)
            textSize = 18f
            setPadding(dp(12), 0, dp(2), 0)
            setOnClickListener { dismiss() }
        }
        label = text
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(6), dp(10), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.argb(200, 20, 20, 20))
                cornerRadius = dp(16).toFloat()
            }
            addView(text)
            addView(close)
        }
    }

    private fun buildParams(window: GameWindow, isTouchable: Boolean): WindowManager.LayoutParams {
        val touchFlag = if (isTouchable) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        val displayWidth = windowManager.currentWindowMetrics.bounds.width()
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or touchFlag,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = window.bounds.centerX() - displayWidth / 2
            y = window.bounds.top + dp(8)
            setTitle(context.getString(R.string.app_name))
        }
    }

    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        const val VISIBLE_MS = 7000L
    }
}
