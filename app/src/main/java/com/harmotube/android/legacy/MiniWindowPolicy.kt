package com.harmotube.android.legacy

import com.harmotube.android.*

import kotlin.math.*

object MiniWindowPolicy {
    data class Size(val width:Int,val height:Int)
    fun size(requested:Int,parentWidth:Int,parentHeight:Int,margin:Int,minimum:Int,maximum:Int,aspect:Double):Size {
        val ratio=aspect.takeIf {it.isFinite() && it>0} ?: (16.0/9)
        val w=(parentWidth-2*margin).coerceAtLeast(1)
        val h=(parentHeight-2*margin).coerceAtLeast(1)
        val cap=minOf(w,maximum,(h*ratio).toInt().coerceAtLeast(1))
        val width=requested.coerceIn(minOf(minimum,cap),cap)
        return Size(width,(width/ratio).roundToInt().coerceIn(1,h))
    }
    /** Deliberate over-drag or a fast outward swipe docks; an ordinary move snaps inside. */
    fun dock(x:Float,width:Int,parentWidth:Int,velocity:Float,minVelocity:Float):Int = when {
        x < -width*0.25f || (velocity < -minVelocity && x<parentWidth*0.4f) -> -1
        x+width>parentWidth+width*0.25f || (velocity>minVelocity && x+width>parentWidth*0.6f) -> 1
        else -> 0
    }
}
