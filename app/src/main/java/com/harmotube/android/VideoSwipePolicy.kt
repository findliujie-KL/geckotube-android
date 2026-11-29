package com.harmotube.android

/** Shared gesture geometry for browser and native PiP entry. */
object VideoSwipePolicy {
    fun downward(dx:Float,dy:Float,threshold:Float)=dy>threshold && dy>kotlin.math.abs(dx)*1.5f
}
