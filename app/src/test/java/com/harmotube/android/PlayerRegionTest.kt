package com.harmotube.android
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
class PlayerRegionTest {
 @Test fun geometryMapsCssViewportIntoNativeCoordinates(){
  val r=PlayerRegion.parse(JSONObject("""{"x":0,"y":40,"width":432,"height":243,"viewportWidth":432}"""))!!
  assertTrue(r.contains(200f,200f,0,50,432));assertFalse(r.contains(200f,40f,0,50,432))
  assertTrue(r.contains(400f,400f,0,50,864));assertFalse(r.contains(900f,400f,0,50,864))
 }
 @Test fun pipHintUsesOnlyVisibleVideoInsteadOfTheWholeBrowser(){
  val inline=PlayerRegion(0.0,40.0,432.0,243.0,432.0)
  assertArrayEquals(intArrayOf(0,180,1080,787),inline.bounds(0,80,1080,2100))
  val scrolled=PlayerRegion(0.0,-100.0,432.0,243.0,432.0)
  assertArrayEquals(intArrayOf(0,80,1080,437),scrolled.bounds(0,80,1080,2100))
  assertNull(PlayerRegion(0.0,-300.0,432.0,243.0,432.0).bounds(0,80,1080,2100))
 }
 @Test fun absentOrInvalidGeometryCannotCaptureGestures(){
  assertNull(PlayerRegion.parse(null));assertNull(PlayerRegion.parse(JSONObject("{}")))
  assertNull(PlayerRegion.parse(JSONObject("""{"x":0,"y":0,"width":0,"height":100,"viewportWidth":432}""")))
 }
}
