package com.harmotube.android
import org.junit.Assert.*
import org.junit.Test
class PipStopPolicyTest {
 @Test fun screenOffAndLockDoNotDismiss(){
  assertTrue(PipStopPolicy.preserve(false,false,false))
  assertTrue(PipStopPolicy.preserve(false,false,true))
  assertTrue(PipStopPolicy.preserve(false,true,true))
 }
 @Test fun normalAwakeDismissalAndExplicitFinishStillClose(){
  assertFalse(PipStopPolicy.preserve(false,true,false))
  for(interactive in listOf(false,true))for(locked in listOf(false,true))
   assertFalse(PipStopPolicy.preserve(true,interactive,locked))
 }
}
