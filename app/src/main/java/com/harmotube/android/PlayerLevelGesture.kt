package com.harmotube.android

import android.app.Activity
import android.graphics.Rect
import android.media.AudioManager
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.TextView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import kotlin.math.abs
import kotlin.math.roundToInt

/** A visible-overlay side swipe owns the stream only after a deliberate vertical move. */
@UnstableApi
internal class PlayerLevelGesture(private val activity: Activity) {
    companion object {
        const val KEY = "player_level_gestures"
        fun nativeBounds(view: PlayerView?): Rect? {
            if (view == null || !view.isShown || !view.useController || !view.isControllerFullyVisible) return null
            val xy = IntArray(2)
            view.getLocationOnScreen(xy)
            return Rect(xy[0], xy[1], xy[0]+view.width, xy[1]+view.height)
        }
    }
    private val prefs = activity.getSharedPreferences("settings", 0)
    private val audio = activity.getSystemService(AudioManager::class.java)
    private val slop = ViewConfiguration.get(activity).scaledTouchSlop
    private var area: Rect? = null
    private var x = 0f
    private var y = 0f
    private var volume = false
    private var claimed = false
    private var cancelled = false
    private var initial = 0f
    private var previous = -1
    private var badge: TextView? = null

    // null routes to the existing PiP recognizer. Pending taps still reach the player.
    fun dispatch(e: MotionEvent, bounds: () -> Rect?, player: (MotionEvent) -> Boolean): Boolean? {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            reset()
            if (!prefs.getBoolean(KEY, true) || activity.isInPictureInPictureMode) return null
            val r = bounds() ?: return null
            x = e.rawX; y = e.rawY
            if (!r.contains(x.toInt(), y.toInt()) || r.width() <= 0 || r.height() <= 0) return null
            val u = (x-r.left)/r.width()
            val v = (y-r.top)/r.height()
            if (u !in .05f.. .34f && u !in .66f.. .95f || v !in .20f.. .73f) return null
            area = r
            volume = u < .5f
        }
        val r = area ?: return null
        val dy = y-e.rawY
        val dx = abs(e.rawX-x)
        if (e.pointerCount != 1) cancelled = true
        if (e.actionMasked == MotionEvent.ACTION_MOVE && !cancelled) {
            if (!claimed && dx > slop && dx >= abs(dy)) cancelled = true
            if (!claimed && abs(dy) > slop * 1.5f && abs(dy) > dx * 1.4f) {
                claimed = true
                val cancel = MotionEvent.obtain(e)
                cancel.action = MotionEvent.ACTION_CANCEL
                try { player(cancel) } finally { cancel.recycle() }
                initial = if (volume) {
                    audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() /
                        audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                } else activity.window.attributes.screenBrightness.takeIf { it >= 0f }
                    ?: (Settings.System.getInt(activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)/255f)
            }
            if (claimed) adjust((initial + dy/r.height()).coerceIn(0f, 1f), r)
        }
        val handled = claimed || player(e)
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) reset()
        return handled
    }

    private fun adjust(level: Float, r: Rect) {
        val max = if (volume) audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) else 100
        val value = (level*max).roundToInt().coerceIn(if (volume) 0 else 1, max)
        if (value == previous) return
        previous = value
        val percent = if (volume) {
            if (!audio.isVolumeFixed) runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0) }
            (100f*audio.getStreamVolume(AudioManager.STREAM_MUSIC)/max).roundToInt()
        } else {
            val attrs = activity.window.attributes
            attrs.screenBrightness = value/100f
            activity.window.attributes = attrs
            value
        }
        val root = activity.findViewById<FrameLayout>(android.R.id.content)
        val label = badge ?: TextView(activity).also {
            it.setTextColor(android.graphics.Color.WHITE)
            it.setBackgroundColor(0xD9222222.toInt())
            val pad = (8*activity.resources.displayMetrics.density).roundToInt()
            it.setPadding(pad*2,pad,pad*2,pad)
            root.addView(it, FrameLayout.LayoutParams(-2,-2,Gravity.TOP or Gravity.LEFT))
            badge = it
        }
        label.text = (if (volume) "Volume" else "Brightness") + "  $percent%"
        label.measure(0,0)
        val origin = IntArray(2)
        root.getLocationOnScreen(origin)
        label.translationX = r.exactCenterX()-origin[0]-label.measuredWidth/2f
        label.translationY = r.exactCenterY()-origin[1]-label.measuredHeight/2f
    }
    fun reset() {
        badge?.let { (it.parent as? FrameLayout)?.removeView(it) }
        badge = null; area = null; claimed = false; cancelled = false; previous = -1
    }
}
