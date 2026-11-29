package com.harmotube.android.legacy
import com.harmotube.android.BrowserPlaybackPolicy
import org.junit.Assert.*
import org.junit.Test
class LegacyMiniPolicyTest {
 @Test fun disabledInAppMiniDoesNotDisableSystemPip(){
  assertFalse(LegacyMiniPolicy.canEnterInApp(false,false,false,true,true))
  assertTrue(BrowserPlaybackPolicy.canSystemPip(true,true,true,false,false))
  assertTrue(LegacyMiniPolicy.canEnterInApp(true,false,false,true,true))
  assertFalse(LegacyMiniPolicy.canEnterInApp(true,false,false,true,false))
  assertFalse(LegacyMiniPolicy.canEnterInApp(true,true,false,true,true))
  assertFalse(LegacyMiniPolicy.canEnterInApp(true,false,true,true,true))
 }
}
