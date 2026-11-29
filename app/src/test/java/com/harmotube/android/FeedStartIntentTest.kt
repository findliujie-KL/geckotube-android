package com.harmotube.android
import org.junit.Assert.*
import org.junit.Test
class FeedStartIntentTest {
 @Test fun onlyTypedAutoplayRequestsCanBeResolved(){
  val audio=mozilla.components.concept.engine.permission.Permission.ContentAutoPlayAudible()
  val silent=mozilla.components.concept.engine.permission.Permission.ContentAutoPlayInaudible()
  val mic=mozilla.components.concept.engine.permission.Permission.ContentAudioMicrophone()
  assertTrue(FeedStartIntent.autoplayOnly(listOf(audio,silent)))
  assertFalse(FeedStartIntent.autoplayOnly(emptyList()))
  assertFalse(FeedStartIntent.autoplayOnly(listOf(mic)))
  assertFalse(FeedStartIntent.autoplayOnly(listOf(audio,mic)))
 }

 private val url="https://m.youtube.com/watch?v=abcdefghijk"
 private val intent=FeedStartIntent("watch",url,"token",1000)
 @Test fun scopedToNewWatchAndBriefForegroundIntent(){
  assertTrue(intent.allows("watch",url,true,true,false,1000))
  assertTrue(intent.allows("watch",url+"&t=10",true,true,false,31000))
  assertFalse(intent.allows("feed",url,true,true,false,1001))
  assertFalse(intent.allows("watch",url,false,true,false,1001))
  assertFalse(intent.allows("watch",url,true,false,false,1001))
  assertFalse(intent.allows("watch",url,true,true,true,1001))
  assertFalse(intent.allows("watch",url,true,true,false,31001))
  assertFalse(intent.allows("watch",url,true,true,false,999))
 }
 @Test fun unrelatedVideosOriginsAndFeedNeverReceiveGrant(){
  for(other in listOf("https://m.youtube.com/shorts/abcdefghijk","https://m.youtube.com/live/abcdefghijk","https://m.youtube.com/","https://m.youtube.com/watch?v=xxxxxxxxxxx","https://www.youtube.com/watch?v=abcdefghijk","https://evil.example/watch?v=abcdefghijk","http://m.youtube.com/watch?v=abcdefghijk"))assertFalse(intent.allows("watch",other,true,true,false,2000))
 }
}
