package com.harmotube.android

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Display

/** Keep the player's requested orientation separate from the temporary cover lock. */
class FoldOrientation(private val activity: Activity, private val fullscreen: () -> Boolean) : SensorEventListener {
    private val manager = activity.getSystemService(SensorManager::class.java)
    private val hinge = manager.getDefaultSensor(Sensor.TYPE_HINGE_ANGLE)
    private val prefs = activity.getSharedPreferences("settings", Context.MODE_PRIVATE)
    val available get() = hinge != null
    private var listening = false
    private var closed = false

    var playerRequest = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        set(value) {
            field = value
            refresh()
        }

    fun start() {
        if (hinge != null && prefs.getBoolean(KEY, true)) {
            if (!listening) listening = manager.registerListener(this, hinge, SensorManager.SENSOR_DELAY_NORMAL)
        } else {
            stop()
        }
        refresh()
    }

    fun stop() {
        if (listening) manager.unregisterListener(this)
        listening = false
        closed = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!listening) return
        val nowClosed = isClosed(event.values[0], closed)
        if (nowClosed == closed) return
        closed = nowClosed
        refresh()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    fun refresh() {
        val inAppWindow = activity.display?.displayId == Display.DEFAULT_DISPLAY &&
            !activity.isInMultiWindowMode && !activity.isInPictureInPictureMode
        val target = effectiveRequest(playerRequest, listening && closed, inAppWindow, fullscreen())
        if (activity.requestedOrientation != target) activity.requestedOrientation = target
    }

    companion object {
        const val KEY = "folded_portrait_lock"
        // A small dead band avoids switching back and forth near the closed stop.
        fun isClosed(angle: Float, previouslyClosed: Boolean): Boolean =
            angle >= 0f && angle <= if (previouslyClosed) 8f else 3f

        fun effectiveRequest(playerRequest: Int, foldedLock: Boolean, inAppWindow: Boolean, fullscreen: Boolean): Int =
            if (foldedLock && inAppWindow && !fullscreen) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else playerRequest
    }
}
