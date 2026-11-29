package com.harmotube.android
import org.junit.Assert.*
import org.junit.Test
class PausedExitPolicyTest {
 @Test fun onlySamePausedBackgroundSessionCanExpire(){
  for(visible in listOf(false,true))for(pip in listOf(false,true))for(paused in listOf(false,true))for(same in listOf(false,true))
   assertEquals(!visible && !pip && paused && same,PausedExitPolicy.release(visible,pip,paused,same))
  assertEquals(5000L,PausedExitPolicy.DELAY_MS)
 }
}
