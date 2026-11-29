package com.harmotube.android
import org.junit.Assert.*
import org.junit.Test
class BrowserPlaybackPolicyTest {
 @Test fun feedFirstPairPreservesFeedSlotOrder(){
  val ids=listOf("first","feed","third","watch")
  assertEquals(listOf("first","watch","third"),BrowserPlaybackPolicy.visibleIds(ids,"watch","feed",false))
  assertEquals(listOf("first","feed","third"),BrowserPlaybackPolicy.visibleIds(ids,"watch","feed",true))
 }
 @Test fun retainOnlyOptedInSameOriginFeedToOrdinaryWatch(){
  val feed="https://m.youtube.com/feed/subscriptions"
  val watch="https://m.youtube.com/watch?v=abcdefghijk&list=example"
  assertTrue(BrowserPlaybackPolicy.retainFeed(true,feed,watch))
  assertFalse(BrowserPlaybackPolicy.retainFeed(false,feed,watch))
  assertFalse(BrowserPlaybackPolicy.retainFeed(true,watch,watch))
  assertFalse(BrowserPlaybackPolicy.retainFeed(true,"https://accounts.google.com/",watch))
  for(url in listOf("https://www.youtube.com/watch?v=abcdefghijk","https://m.youtube.com/shorts/abcdefghijk","https://m.youtube.com/live/abcdefghijk","https://m.youtube.com/watch?v=bad","https://m.youtube.com/watch?v=abcdefghijk#x","https://evil.example/watch?v=abcdefghijk"))assertFalse(BrowserPlaybackPolicy.retainFeed(true,feed,url))
 }
 @Test fun systemPipRequiresPlayingSourceAndNoCompetingUiOrNativeOwner(){
  for(source in listOf(false,true))for(playing in listOf(false,true))for(enabled in listOf(false,true))for(native in listOf(false,true))for(settings in listOf(false,true)){
   assertEquals(source && playing && enabled && !native && !settings,BrowserPlaybackPolicy.canSystemPip(source,playing,enabled,native,settings))
  }
 }
 @Test fun retainedBrowserRequiresKnownEligibleVideo(){
  val url="https://m.youtube.com/watch?v=abcdefghijk"
  assertTrue(BrowserPlaybackPolicy.eligible(url,false,false))
  assertFalse(BrowserPlaybackPolicy.eligible(url,null,false))
  assertFalse(BrowserPlaybackPolicy.eligible(url,true,false))
  assertFalse(BrowserPlaybackPolicy.eligible(url,false,true))
  for(u in listOf("https://m.youtube.com/shorts/abcdefghijk","https://evil.example/watch?v=abcdefghijk","http://m.youtube.com/watch?v=abcdefghijk","https://m.youtube.com/","https://m.youtube.com/watch?v=bad"))assertFalse(BrowserPlaybackPolicy.eligible(u,false,false))
 }
 @Test fun pairedSessionsOccupyOneSlotAndRetainOriginalOrder(){
  val ids=listOf("first","watch","third","browse")
  assertEquals(listOf("first","browse","third"),BrowserPlaybackPolicy.visibleIds(ids,"watch","browse",true))
  assertEquals(listOf("first","watch","third"),BrowserPlaybackPolicy.visibleIds(ids,"watch","browse",false))
  assertEquals(3,BrowserPlaybackPolicy.visibleIds(ids,"watch","browse",true).size)
  assertEquals(ids,BrowserPlaybackPolicy.visibleIds(ids,"watch",null,true))
 }
 @Test fun threeVisibleTabsRemainThreeWithInternalPlayer(){
  for(count in 1..3){val visible=(1..count).map {"tab$it"};val ids=visible+"helper"
   assertEquals(count,BrowserPlaybackPolicy.visibleIds(ids,"tab1","helper",true).size)
   assertEquals(visible,BrowserPlaybackPolicy.visibleIds(ids,"tab1","helper",false))
  }
  assertEquals(listOf("helper"),BrowserPlaybackPolicy.visibleIds(listOf("helper"),"gone","helper",true))
 }
 @Test fun priorBrowsingDestinationExcludesAccountAndVideoPages(){
  assertTrue(BrowserPlaybackPolicy.browsingPage("https://m.youtube.com/results?search_query=test"))
  assertFalse(BrowserPlaybackPolicy.browsingPage("https://m.youtube.com/signin"))
  assertFalse(BrowserPlaybackPolicy.browsingPage("https://accounts.google.com/"))
  assertFalse(BrowserPlaybackPolicy.browsingPage("https://m.youtube.com/watch?v=abcdefghijk"))
 }
}
