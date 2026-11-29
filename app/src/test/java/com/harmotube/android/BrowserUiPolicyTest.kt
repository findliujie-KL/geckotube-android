package com.harmotube.android
import org.junit.Assert.*
import org.junit.Test
class BrowserUiPolicyTest {
 @Test fun threeTabsAndPendingCreationAreBounded(){assertTrue(BrowserUiPolicy.canAdd(2,false));assertFalse(BrowserUiPolicy.canAdd(3,false));assertFalse(BrowserUiPolicy.canAdd(1,true))}
 @Test fun downwardHideKeepsThresholdButOnlyTopReveals(){val p=BrowserUiPolicy(24f);assertNull(p.scroll(10f,false));assertEquals(false,p.scroll(15f,false));assertNull(p.scroll(-5f,false));assertNull(p.scroll(-2000f,false));assertEquals(true,p.scroll(1f,true))}
 @Test fun directionChangeDoesNotAccumulateOpposingMotion(){val p=BrowserUiPolicy(24f);p.scroll(20f,false);assertNull(p.scroll(-10f,false));assertNull(p.scroll(-15f,false));assertNull(p.scroll(15f,false));assertEquals(false,p.scroll(10f,false));assertNull(p.scroll(Float.NaN,false))}
 @Test fun idleBackScrollsToTopThenHome(){
  assertEquals(BrowserUiPolicy.BackAction.SCROLL_TOP,BrowserUiPolicy.backAction(false,false,false,false))
  assertEquals(BrowserUiPolicy.BackAction.HOME,BrowserUiPolicy.backAction(false,false,false,true))
 }
 @Test fun playingInlineVideoEntersPipBeforeAnyFeedAction(){
  for(top in listOf(false,true))assertEquals(BrowserUiPolicy.BackAction.ENTER_PIP,BrowserUiPolicy.backAction(false,false,true,top))
 }
 @Test fun presentedPipOnAWatchPageReturnsHomeWithoutAScrollOrPlaybackRequirement(){
  for(host in listOf("m.youtube.com","www.youtube.com"))
   assertTrue(BrowserUiPolicy.pipWatchHome("https://$host/watch?v=abcdefghijk",true))
 }
 @Test fun unpresentedPipAndOtherPageTypesKeepTheirBackBehavior(){
  assertFalse(BrowserUiPolicy.pipWatchHome("https://m.youtube.com/watch?v=abcdefghijk",false))
  for(path in listOf("/","/feed/subscriptions","/feed/you","/@example","/results?search_query=test","/account","/watch","/watch?v=invalid","/shorts/abcdefghijk","/live/abcdefghijk","/embed/abcdefghijk"))
   assertFalse(path,BrowserUiPolicy.pipWatchHome("https://m.youtube.com$path",true))
  for(url in listOf("https://evil.example/watch?v=abcdefghijk","http://m.youtube.com/watch?v=abcdefghijk","invalid"))
   assertFalse(url,BrowserUiPolicy.pipWatchHome(url,true))
 }
 @Test fun existingPipOnOrdinaryFeedsStillScrollsThenHomeRegardlessOfPlayback(){
  for(playing in listOf(false,true)){
   assertEquals(BrowserUiPolicy.BackAction.SCROLL_TOP,BrowserUiPolicy.backAction(false,true,playing,false))
   assertEquals(BrowserUiPolicy.BackAction.HOME,BrowserUiPolicy.backAction(false,true,playing,true))
  }
 }
 @Test fun pendingPipConsumesRepeatedBackWithoutNavigation(){
  for(active in listOf(false,true))for(playing in listOf(false,true))for(top in listOf(false,true))
   assertEquals(BrowserUiPolicy.BackAction.WAIT,BrowserUiPolicy.backAction(true,active,playing,top))
 }
 @Test fun videoPagesNeverAllowPullRefreshEvenAfterCleanup(){
  for(url in listOf("https://m.youtube.com/watch?v=abcdefghijk","https://m.youtube.com/watch","https://m.youtube.com/shorts/abcdefghijk","https://m.youtube.com/live/abcdefghijk","https://m.youtube.com/embed/abcdefghijk")){
   assertTrue(url,BrowserUiPolicy.videoPage(url));assertFalse(url,BrowserUiPolicy.pullRefresh(url,false,false,false,false))
  }
 }
 @Test fun ordinaryFeedsKeepRefreshWithExistingUiGuards(){
  for(url in listOf("https://m.youtube.com/","https://m.youtube.com/feed/subscriptions","https://m.youtube.com/results?search_query=example")){
   assertTrue(BrowserUiPolicy.pullRefresh(url,false,false,false,false));assertFalse(BrowserUiPolicy.pullRefresh(url,true,false,false,false));assertFalse(BrowserUiPolicy.pullRefresh(url,false,true,false,false));assertFalse(BrowserUiPolicy.pullRefresh(url,false,false,true,false));assertFalse(BrowserUiPolicy.pullRefresh(url,false,false,false,true))
  }
 }
 @Test fun toolbarIsVideoOnlyEvenWhenAlwaysShowPreferenceIsSelected(){
  for(url in listOf("https://m.youtube.com/","https://m.youtube.com/feed/subscriptions","https://m.youtube.com/@example","https://m.youtube.com/results?search_query=test"))
   for(collapse in listOf(false,true))assertFalse(BrowserUiPolicy.toolbar(url,true,true,collapse,false))
  for(url in listOf("https://m.youtube.com/watch?v=abcdefghijk","https://m.youtube.com/watch","https://m.youtube.com/shorts/abcdefghijk","https://m.youtube.com/live/abcdefghijk")){
   assertTrue(BrowserUiPolicy.toolbar(url,true,true,true,false))
   assertFalse(BrowserUiPolicy.toolbar(url,true,false,true,false))
   assertTrue(BrowserUiPolicy.toolbar(url,true,false,false,false))
   assertFalse(BrowserUiPolicy.toolbar(url,true,true,false,true))
   assertFalse(BrowserUiPolicy.toolbar(url,false,true,false,false))
  }
 }
 @Test fun signInRecoveryStaysScopedToGoogleAccountsAndAvailableAtEveryStep(){
  for(url in listOf("https://accounts.google.com/v3/signin/identifier","https://accounts.google.com/v3/signin/challenge/pwd","https://accounts.google.com/signin/v2/challenge","https://accounts.google.com:443/")){
   assertTrue(url,BrowserUiPolicy.signInRecovery(url,false));assertFalse(url,BrowserUiPolicy.signInRecovery(url,true))
  }
  for(url in listOf("https://m.youtube.com/","https://accounts.google.com.evil.example/","https://evil.example/accounts.google.com","https://accounts.google.com@evil.example/","https://user@accounts.google.com/","http://accounts.google.com/","https://accounts.google.com:8443/","not a url",""))
   assertFalse(url,BrowserUiPolicy.signInRecovery(url,false))
 }
 @Test fun auxiliaryYouTubePagesUseHistoryWithoutAnAccountRouteList(){
  for(host in listOf("m.youtube.com","www.youtube.com"))for(path in listOf("/account","/account_sharing","/settings/general","/select_site","/paid_memberships/manage","/purchases","/privacy/new_option","/new_account_area","/future_section/unknown_preference"))
   assertTrue(path,BrowserUiPolicy.websiteHistory("https://$host$path"))
 }
 @Test fun primaryBrowsingAndVideoBackAreNotReplacedByHistory(){
  for(host in listOf("m.youtube.com","www.youtube.com"))for(path in listOf("","/","/watch","/watch?v=abcdefghijk","/shorts/abcdefghijk","/live/abcdefghijk","/embed/abcdefghijk","/clip/example","/v/example","/videoseries","/feed","/feed/you","/feed/subscriptions","/results?search_query=test","/results/","/playlist?list=test","/@example/videos","/channel/example","/channel","/c/example","/user/example","/new_page?v=abcdefghijk"))
   assertFalse(path,BrowserUiPolicy.websiteHistory("https://$host$path"))
 }
 @Test fun appPlaybackContextsAndUntrustedOriginsNeverUseGeneralHistory(){
  for(path in listOf("/select_site","/paid_memberships","/future_section/preference"))assertFalse(BrowserUiPolicy.websiteHistory("https://m.youtube.com$path",true))
  for(url in listOf("https://evil.example/account","https://m.youtube.com.evil.example/settings","http://m.youtube.com/account","https://user@m.youtube.com/account","https://m.youtube.com:8443/account","https://accounts.google.com/","about:license","invalid"))assertFalse(url,BrowserUiPolicy.websiteHistory(url))
 }
}
