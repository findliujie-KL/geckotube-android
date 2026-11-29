package com.harmotube.android
import org.json.JSONObject

/** Geometry only; current tab/video identity is validated separately by the bridge. */
data class PlayerRegion(val x:Double,val y:Double,val width:Double,val height:Double,val viewportWidth:Double){
 companion object {
  fun parse(s:JSONObject?):PlayerRegion? {
   if(s==null)return null
   val values=listOf("x","y","width","height","viewportWidth").map {s.optDouble(it,Double.NaN)}
   if(values.any {!it.isFinite() || kotlin.math.abs(it)>100000})return null
   val (x,y,w,h,vw)=values
   if(w<=0 || h<=0 || vw<=0 || vw>10000)return null
   return PlayerRegion(x,y,w,h,vw)
  }
 }
 fun bounds(left:Int,top:Int,viewWidth:Int,viewHeight:Int):IntArray? {
  if(viewWidth<=0 || viewHeight<=0)return null
  val scale=viewWidth/viewportWidth
  val l=(left+x*scale).toInt().coerceIn(left,left+viewWidth)
  val t=(top+y*scale).toInt().coerceIn(top,top+viewHeight)
  val r=(left+(x+width)*scale).toInt().coerceIn(left,left+viewWidth)
  val b=(top+(y+height)*scale).toInt().coerceIn(top,top+viewHeight)
  return if(r>l && b>t)intArrayOf(l,t,r,b) else null
 }
 fun contains(rawX:Float,rawY:Float,left:Int,top:Int,viewWidth:Int):Boolean {
  if(viewWidth<=0)return false
  val scale=viewWidth/viewportWidth
  return rawX>=left+x*scale && rawX<=left+(x+width)*scale && rawY>=top+y*scale && rawY<=top+(y+height)*scale
 }
}
