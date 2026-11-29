package com.harmotube.android

/** Pure choices shared by native resolution and PiP UI. */
object NativePlaybackPolicy {
    const val SEEK_INCREMENT_MS = 10000L
    fun browsePipReady(active:Boolean,expanded:Boolean,browsing:Boolean,playing:Boolean,ready:Boolean,videoWidth:Int,hasView:Boolean)=
        active && !expanded && !browsing && playing && ready && videoWidth>0 && hasView
    fun height(available:List<Int>,preferred:Int):Int = available.filter {it<=preferred}.maxOrNull() ?: available.minOrNull() ?: 1080
    fun pipRatio(width:Int,height:Int,pixelRatio:Float):Float =
        if(width>0 && height>0 && pixelRatio.isFinite() && pixelRatio>0) (width*pixelRatio/height).coerceIn(1f/2.39f,2.39f) else 16f/9f
}
