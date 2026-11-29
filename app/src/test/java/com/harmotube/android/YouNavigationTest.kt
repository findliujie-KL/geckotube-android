package com.harmotube.android

import org.junit.Assert.*
import org.junit.Test

class YouNavigationTest {
 private val root="https://m.youtube.com/feed/you"
 private val history="https://m.youtube.com/feed/history"
 private val playlist="https://m.youtube.com/playlist?list=PLexample"
 private fun allow(nav:YouNavigation,id:String,url:String,blocked:Boolean=false)=BrowserUiPolicy.websiteHistory(url,blocked,nav.fromYou(id) || nav.fromSubscriptionsChannel(id,url))
 @Test fun backFromYouHistoryAndDeeperPagesUsesHistoryUntilYouReturns(){
  val nav=YouNavigation();nav.observe("a",root);assertFalse(allow(nav,"a",root))
  nav.observe("a",history);assertTrue(allow(nav,"a",history))
  nav.observe("a",playlist);assertTrue(allow(nav,"a",playlist))
  nav.observe("a",history);assertTrue(allow(nav,"a",history))
  nav.observe("a",root);assertFalse(allow(nav,"a",root))
 }
 @Test fun ordinaryFeedsAndOtherSessionsDoNotInheritYouContext(){
  val nav=YouNavigation();nav.observe("a",root);nav.observe("a",history)
  nav.observe("b","https://m.youtube.com/");nav.observe("b",history)
  assertTrue(allow(nav,"a",history));assertFalse(allow(nav,"b",history))
  nav.observe("a","https://m.youtube.com/feed/subscriptions");nav.observe("a",history);assertFalse(allow(nav,"a",history))
  nav.reconcile(listOf("b" to history),"b");assertFalse(nav.fromYou("a"))
 }
 @Test fun playerRoutesAndAllPipContextsKeepExistingBack(){
  val nav=YouNavigation();nav.observe("a",root);nav.observe("a",history)
  for(url in listOf("https://m.youtube.com/watch?v=abcdefghijk","https://m.youtube.com/shorts/abcdefghijk","https://m.youtube.com/live/abcdefghijk","https://m.youtube.com/clip/test","https://m.youtube.com/embed/abcdefghijk")){
   nav.observe("a",url);assertFalse(allow(nav,"a",url));assertFalse(allow(nav,"a",url,true))
  }
  nav.observe("a",history);assertTrue(allow(nav,"a",history));assertFalse(allow(nav,"a",history,true))
 }
 @Test fun youtubeOriginsAndYouRootAreBounded(){
  val nav=YouNavigation();nav.observe("a","https://m.youtube.com/feed/library/");nav.observe("a",playlist);assertTrue(allow(nav,"a",playlist))
  for(url in listOf("http://m.youtube.com/feed/history","https://user@m.youtube.com/feed/history","https://m.youtube.com:8443/feed/history","https://user@elsewhere.example/"))assertFalse(allow(nav,"a",url))
  nav.observe("a","http://outside.example/");nav.observe("a",history);assertFalse(allow(nav,"a",history))
 }
 @Test fun externalPagesOpenedFromYouUseHistoryWithoutGrantingPageAccess(){
  val nav=YouNavigation();val google="https://myaccount.google.com/"
  assertFalse(allow(nav,"a",google));nav.observe("a",root);nav.observe("a",google)
  assertTrue(allow(nav,"a",google));assertFalse(allow(nav,"a",google,true))
  nav.observe("a","https://support.google.com/");assertTrue(allow(nav,"a","https://support.google.com/"))
 }
 @Test fun newlyOpenedSessionReturnsToOriginalYouSessionWhenHistoryEnds(){
  val nav=YouNavigation();val google="https://myaccount.google.com/"
  nav.reconcile(listOf("a" to root),"a")
  nav.reconcile(listOf("a" to root,"b" to "about:blank"),"b")
  nav.reconcile(listOf("a" to root,"b" to google),"b")
  assertTrue(allow(nav,"b",google));assertEquals("a",nav.origin("b"))
  nav.reconcile(listOf("a" to root,"b" to "https://myaccount.google.com/security"),"b")
  assertEquals("a",nav.origin("b"))
 }
 @Test fun switchingToAnExistingSessionDoesNotAdoptYouContext(){
  val nav=YouNavigation();nav.reconcile(listOf("a" to root,"b" to history),"a")
  nav.reconcile(listOf("a" to root,"b" to history),"b");assertFalse(allow(nav,"b",history));assertNull(nav.origin("b"))
 }
 @Test fun retainedVideoSessionKeepsPlayerBackAndPreservesSourceHistory(){
  val nav=YouNavigation();val watch="https://m.youtube.com/watch?v=abcdefghijk"
  nav.reconcile(listOf("feed" to root),"feed")
  nav.reconcile(listOf("feed" to history),"feed")
  nav.reconcile(listOf("feed" to history,"watch" to watch),"watch")
  assertFalse(allow(nav,"watch",watch));assertFalse(allow(nav,"watch",watch,true))
  nav.reconcile(listOf("feed" to history,"watch" to watch),"feed")
  assertTrue(allow(nav,"feed",history));assertFalse(allow(nav,"feed",history,true))
 }
 @Test fun subscriptionsChannelUsesHistoryButOtherFeedsRemainUnchanged(){
  val nav=YouNavigation();val subscriptions="https://m.youtube.com/feed/subscriptions";val channel="https://m.youtube.com/@creator";val videos="https://m.youtube.com/@creator/videos"
  nav.observe("a",subscriptions);assertFalse(allow(nav,"a",subscriptions))
  nav.observe("a",channel);assertTrue(allow(nav,"a",channel));assertFalse(allow(nav,"a",channel,true))
  nav.observe("a",videos);assertTrue(allow(nav,"a",videos))
  nav.observe("a",subscriptions);assertFalse(allow(nav,"a",subscriptions))
  nav.observe("a",history);assertFalse(allow(nav,"a",history))
  nav.observe("b","https://m.youtube.com/");nav.observe("b",channel);assertFalse(allow(nav,"b",channel))
 }
 @Test fun subscriptionsNewChannelSessionReturnsToSourceAndVideoRetainsPriority(){
  val nav=YouNavigation();val subscriptions="https://m.youtube.com/feed/subscriptions";val channel="https://m.youtube.com/channel/UCexample";val watch="https://m.youtube.com/watch?v=abcdefghijk"
  nav.reconcile(listOf("feed" to subscriptions),"feed")
  nav.reconcile(listOf("feed" to subscriptions,"channel" to "about:blank"),"channel")
  nav.reconcile(listOf("feed" to subscriptions,"channel" to channel),"channel")
  assertTrue(allow(nav,"channel",channel));assertEquals("feed",nav.origin("channel"))
  nav.observe("channel",watch);assertFalse(allow(nav,"channel",watch));assertFalse(allow(nav,"channel",watch,true))
  nav.observe("channel",channel);assertTrue(allow(nav,"channel",channel));assertFalse(allow(nav,"channel",channel,true))
 }
}
