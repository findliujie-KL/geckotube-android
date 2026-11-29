package com.harmotube.android
import org.junit.Assert.*
import org.junit.Test
class BrowserPipClosePolicyTest {
 @Test fun dismissalRetainsOnlySelectedPageWithReturnToFeedOff(){
  assertTrue(BrowserPipClosePolicy.keepSelectedPage(false,true))
  assertFalse(BrowserPipClosePolicy.keepSelectedPage(false,false))
  assertFalse(BrowserPipClosePolicy.keepSelectedPage(true,true))
  assertFalse(BrowserPipClosePolicy.keepSelectedPage(true,false))
 }

 @Test fun hiddenSourceCannotContinueAfterUnrequestedEngineExitOrFailure(){
  assertTrue(BrowserPipClosePolicy.pause(false,false,false))
 }
 @Test fun expansionPreservesPlaybackBeforeAsyncTabSelectionCompletes(){
  assertFalse(BrowserPipClosePolicy.pause(false,false,true))
  assertFalse(BrowserPipClosePolicy.pause(false,true,true))
 }
 @Test fun visibleBrowserTabKeepsOrdinaryBackgroundPlayback(){
  assertFalse(BrowserPipClosePolicy.pause(false,true,false))
 }
 @Test fun explicitDismissalAlwaysPauses(){
  for(visible in listOf(false,true))for(restoring in listOf(false,true))
   assertTrue(BrowserPipClosePolicy.pause(true,visible,restoring))
 }
}
