package com.harmotube.android

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

/** Fits the texture of the placed Gecko session into either Android PiP host. */
class CloneVideoFrame(context:Context, private val aspect:()->Double):FrameLayout(context) {
    private var geometry:CloneGeometry?=null

    override fun onMeasure(widthSpec:Int,heightSpec:Int) {
        val width=View.MeasureSpec.getSize(widthSpec)
        val height=View.MeasureSpec.getSize(heightSpec)
        setMeasuredDimension(width,height)
        geometry=CloneGeometry.fit(width,height,resources.displayMetrics.density,aspect())
        val child=getChildAt(0) ?: return
        val fit=geometry ?: return
        child.measure(View.MeasureSpec.makeMeasureSpec(fit.width,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(fit.height,View.MeasureSpec.EXACTLY))
    }

    override fun onLayout(changed:Boolean,left:Int,top:Int,right:Int,bottom:Int) {
        val child=getChildAt(0) ?: return
        val fit=geometry ?: return
        child.layout(0,0,fit.width,fit.height)
        child.pivotX=0f
        child.pivotY=0f
        child.scaleX=fit.scale
        child.scaleY=fit.scale
        child.translationX=(width-fit.width*fit.scale)/2f
        child.translationY=(height-fit.height*fit.scale)/2f
    }
}

data class CloneGeometry(val width:Int,val height:Int,val scale:Float) {
    companion object {
        fun fit(width:Int,height:Int,density:Float,aspect:Double):CloneGeometry? {
            if(width<=0 || height<=0)return null
            // Gecko's blank player document uses a 980 CSS-pixel viewport. A narrow
            // display can hit minimum page zoom and clip that document before composition.
            val ratio=aspect.takeIf {it.isFinite() && it>0} ?: (16.0/9)
            val renderWidth=maxOf(ceil(980*density).toInt(),min(width.toDouble(),height*ratio).roundToInt())
            val renderHeight=(renderWidth/ratio).roundToInt().coerceAtLeast(1)
            return CloneGeometry(renderWidth,renderHeight,min(width.toFloat()/renderWidth,height.toFloat()/renderHeight))
        }
    }
}
