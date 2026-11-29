package com.harmotube.android
import org.junit.Assert.*
import org.junit.Test
class RetainedHomeTabsTest {
 @Test fun oneVisibleSlotSwitchesBetweenSameHomeAndWatch(){
  val p=RetainedHomeTabs();p.remember("home");p.watch("watch")
  val ids=listOf("home","second","third","watch")
  assertEquals(listOf("watch","second","third"),p.visible(ids,"watch"))
  assertEquals(listOf("home","second","third"),p.visible(ids,"home"))
  assertEquals(listOf("home","second","third"),p.visible(ids,"third"))
  assertEquals("home",p.home);assertEquals("watch",p.watch)
 }
 @Test fun replaceWatchDoesNotReplaceTheOriginalHome(){
  val p=RetainedHomeTabs();p.remember("home");p.watch("old");p.watch("new");p.remember("other")
  assertEquals("home",p.home);assertEquals("new",p.watch)
  assertEquals(listOf("new"),p.visible(listOf("home","new"),"new"))
 }
 @Test fun closedWatchRestoresHomeAndMissingHomeClearsPair(){
  val p=RetainedHomeTabs();p.remember("home");p.watch("watch");p.reconcile(setOf("home","other"))
  assertEquals("home",p.home);assertNull(p.watch);assertEquals(listOf("home","other"),p.visible(listOf("home","other"),"home"))
  p.watch("watch");p.reconcile(setOf("watch"));assertNull(p.home);assertNull(p.watch)
 }
 @Test fun closeAndRecreateCannotHideAnUnrelatedTab(){
  val p=RetainedHomeTabs();p.remember("a");p.watch("b");p.clear()
  assertEquals(listOf("a","b","c"),p.visible(listOf("a","b","c"),"c"))
  p.remember("c");p.watch("d");assertEquals(listOf("a","b","d"),p.visible(listOf("a","b","c","d"),"d"))
 }
 @Test fun onlyTrustedMobileFeedsToWatchAreRetained(){
  val home="https://m.youtube.com/";val watch="https://m.youtube.com/watch?v=abcdefghijk"
  assertTrue(RetainedHomeTabs.accepts(home,watch))
  for(from in listOf("https://m.youtube.com/feed/subscriptions","https://m.youtube.com/results?search_query=test","https://m.youtube.com/playlist?list=example","https://m.youtube.com/@example"))assertTrue(from,RetainedHomeTabs.accepts(from,watch))
  assertFalse(RetainedHomeTabs.homepage("https://m.youtube.com/feed/subscriptions"))
  assertFalse(RetainedHomeTabs.browsingFeed("https://m.youtube.com/account"));assertTrue(RetainedHomeTabs.homepage(home+"?app=m"))
  for(from in listOf("https://www.youtube.com/",home+"?v=",watch,"http://m.youtube.com/","https://evil.example/","https://user@m.youtube.com/"))assertFalse(from,RetainedHomeTabs.accepts(from,watch))
  for(to in listOf("https://www.youtube.com/watch?v=abcdefghijk",watch+"#x","https://m.youtube.com/shorts/abcdefghijk","https://m.youtube.com/watch?v=bad"))assertFalse(to,RetainedHomeTabs.accepts(home,to))
 }
 @Test fun channelHandoffOnlyAcceptsTrustedMobileWatchToChannel(){
  val watch="https://m.youtube.com/watch?v=abcdefghijk"
  for(to in listOf("https://m.youtube.com/@example","https://m.youtube.com/@example/videos","https://m.youtube.com/channel/UCexample","https://m.youtube.com/channel/UCexample/streams?view=0"))assertTrue(to,RetainedHomeTabs.channelDestination(watch,to))
  for(to in listOf("https://www.youtube.com/@example","http://m.youtube.com/@example","https://user@m.youtube.com/@example","https://m.youtube.com:444/@example","https://m.youtube.com/@example#x","https://m.youtube.com/@example?v=abcdefghijk","https://m.youtube.com/@","https://m.youtube.com/channel/","https://m.youtube.com/account","https://evil.example/@test"))assertFalse(to,RetainedHomeTabs.channelDestination(watch,to))
  for(from in listOf("https://m.youtube.com/","https://m.youtube.com/watch?v=bad","https://www.youtube.com/watch?v=abcdefghijk","http://m.youtube.com/watch?v=abcdefghijk"))assertFalse(from,RetainedHomeTabs.channelDestination(from,"https://m.youtube.com/@example"))
 }
 @Test fun browseTopReturnsToYoutubeHomeBeforeLauncher(){
  for(url in listOf("https://m.youtube.com/@example","https://m.youtube.com/channel/UCexample","https://m.youtube.com/feed/subscriptions","https://m.youtube.com/results?search_query=test"))assertTrue(url,RetainedHomeTabs.browseBackHome(true,url))
  for(url in listOf("https://m.youtube.com/","https://m.youtube.com/?app=m","https://m.youtube.com/watch?v=abcdefghijk","https://evil.example/@example","https://m.youtube.com/account"))assertFalse(url,RetainedHomeTabs.browseBackHome(true,url))
  assertFalse(RetainedHomeTabs.browseBackHome(false,"https://m.youtube.com/@example"))
 }
}
