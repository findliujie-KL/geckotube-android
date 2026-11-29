package com.harmotube.android

import android.app.Activity
import android.app.KeyguardManager
import android.os.PowerManager

/** A PiP window becoming hidden by screen-off/lock is not an explicit dismissal. */
object PipStopPolicy {
    fun preserve(finishing:Boolean,interactive:Boolean,locked:Boolean)=!finishing && (!interactive || locked)
    fun preserve(activity:Activity):Boolean=preserve(
        activity.isFinishing,
        activity.getSystemService(PowerManager::class.java)?.isInteractive ?: true,
        activity.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked ?: false)
}
