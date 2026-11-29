package com.harmotube.android

import android.content.Context
import android.graphics.Rect
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.ViewConfiguration
import android.view.MotionEvent
import android.view.View
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView

/** Observe video-area double taps without taking taps from the timeline or player buttons. */
@UnstableApi
class InlineGesturePlayerView(context:Context, private val seek:(Int)->Boolean):PlayerView(context) {

 private val hint=TextView(context).apply {
  gravity=Gravity.CENTER;setTextColor(Color.WHITE);textSize=14f
  val pad=(12*resources.displayMetrics.density).toInt();setPadding(pad,pad,pad,pad)
  background=GradientDrawable().apply {shape=GradientDrawable.OVAL;setColor(Color.argb(155,0,0,0))}
  visibility=View.GONE;isClickable=false;importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
 }
 private val hideHint=Runnable {hint.visibility=View.GONE}
 init {addView(hint,FrameLayout.LayoutParams((100*resources.displayMetrics.density).toInt(),(76*resources.displayMetrics.density).toInt(),Gravity.CENTER_VERTICAL or Gravity.START))}
 private fun showHint(direction:Int, steps:Int){
  val seconds = steps * (NativePlaybackPolicy.SEEK_INCREMENT_MS / 1000)
  hint.text = (if (direction < 0) "◀◀" else "▶▶") + "\n$seconds seconds"
  (hint.layoutParams as FrameLayout.LayoutParams).let {it.gravity=Gravity.CENTER_VERTICAL or if(direction<0)Gravity.START else Gravity.END;hint.layoutParams=it}
  bringChildToFront(hint);hint.visibility=View.VISIBLE;removeCallbacks(hideHint);postDelayed(hideHint,SeekTapSeries.CONTINUE_MS)
 }
 private val config = ViewConfiguration.get(context)
 private val series = SeekTapSeries(ViewConfiguration.getDoubleTapTimeout().toLong(), config.scaledDoubleTapSlop)
 private var side = 0
 private var startX = 0f
 private var startY = 0f
 private var consume = false
 private val controlIds = intArrayOf(androidx.media3.ui.R.id.exo_rew_with_amount,
     androidx.media3.ui.R.id.exo_ffwd_with_amount, androidx.media3.ui.R.id.exo_play_pause)

 private fun tapSide(e: MotionEvent): Int {
     if (!useController || width <= 0 || e.y < height * .15f || e.y > height * .78f) return 0
     if (controlIds.any { id ->
         findViewById<View>(id)?.let { v ->
             val r = Rect()
             v.isShown && v.getGlobalVisibleRect(r) && r.contains(e.rawX.toInt(), e.rawY.toInt())
         } == true
     }) return 0
     return when { e.x < width * .33f -> -1; e.x > width * .67f -> 1; else -> 0 }
 }

 fun clearSeekHint() {
     removeCallbacks(hideHint)
     hint.visibility = View.GONE
     series.reset()
     side = 0
 }
 override fun onDetachedFromWindow() { clearSeekHint(); super.onDetachedFromWindow() }

 override fun dispatchTouchEvent(event: MotionEvent): Boolean {
     if (event.actionMasked == MotionEvent.ACTION_DOWN) {
         startX = event.x
         startY = event.y
         side = tapSide(event)
         consume = series.continues(side, event.downTime, startX, startY)
         if (!consume) clearSeriesForNewTap()
     }
     val handled = consume
     val dx = event.x - startX
     val dy = event.y - startY
     val slop = config.scaledTouchSlop.toFloat()
     if (event.pointerCount != 1 || event.actionMasked == MotionEvent.ACTION_CANCEL ||
         dx * dx + dy * dy > slop * slop) clearSeekHint()

     if (event.actionMasked == MotionEvent.ACTION_UP) {
         if (side != 0 && tapSide(event) == side &&
             event.eventTime - event.downTime < ViewConfiguration.getLongPressTimeout()) {
             val steps = series.finish(side, event.eventTime, startX, startY)
             if (steps > 0) {
                 if (seek(side)) showHint(side, steps) else clearSeekHint()
             }
         } else clearSeekHint()
         side = 0
         consume = false
     }
     return handled || super.dispatchTouchEvent(event)
 }
 private fun clearSeriesForNewTap() {
     series.reset()
     removeCallbacks(hideHint)
     hint.visibility = View.GONE
 }
}
