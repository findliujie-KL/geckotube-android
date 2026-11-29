package com.harmotube.android.legacy
import org.junit.Assert.*
import org.junit.Test
class MiniWindowPolicyTest {
 @Test fun sizingFitsFrameAndPreservesSourceAspect(){
  assertEquals(MiniWindowPolicy.Size(208,117),MiniWindowPolicy.size(208,432,800,8,160,400,16.0/9))
  val portrait=MiniWindowPolicy.size(400,432,480,8,160,400,9.0/16)
  assertTrue(portrait.height<=464);assertEquals(9.0/16,portrait.width.toDouble()/portrait.height,0.01)
  val small=MiniWindowPolicy.size(160,100,80,8,160,400,16.0/9);assertTrue(small.width<=84);assertTrue(small.height<=64)
 }
 @Test fun deliberateDragOrOutwardSwipeHides(){
  assertEquals(0,MiniWindowPolicy.dock(200f,208,432,0f,900f))
  assertEquals(-1,MiniWindowPolicy.dock(-80f,208,432,0f,900f))
  assertEquals(1,MiniWindowPolicy.dock(300f,208,432,0f,900f))
  assertEquals(1,MiniWindowPolicy.dock(200f,208,432,1200f,900f))
 }
}
