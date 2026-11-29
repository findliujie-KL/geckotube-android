package com.harmotube.android
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
class HdrBridgeTest {
 private fun message()=JSONObject("""{"type":"hdr","id":"abcdefghijk","hdr":true,"restricted":false,"position":12.5}""")
 @Test fun matchingHttpsYoutubeOnly(){assertTrue(HdrBridge.valid(message(),"https://m.youtube.com/watch?v=abcdefghijk"));for(url in listOf("https://youtube.com.evil/watch?v=abcdefghijk","http://m.youtube.com/watch?v=abcdefghijk","https://user@m.youtube.com/watch?v=abcdefghijk","https://m.youtube.com/watch?v=xxxxxxxxxxx"))assertFalse(HdrBridge.valid(message(),url))}
 @Test fun restrictedSdrAndInvalidTimesNeverHandoff(){assertFalse(HdrBridge.valid(message().put("restricted",true),"https://m.youtube.com/watch?v=abcdefghijk"));assertFalse(HdrBridge.valid(message().put("hdr",false),"https://m.youtube.com/watch?v=abcdefghijk"));assertFalse(HdrBridge.valid(message().put("position",-1),"https://m.youtube.com/watch?v=abcdefghijk"))}
 @Test fun spaOriginDoesNotNeedWatchPath(){assertTrue(HdrBridge.trusted("https://m.youtube.com/"));assertEquals("abcdefghijk",HdrBridge.videoId("https://www.youtube.com/shorts/abcdefghijk"))}
 @Test fun titlesRequireMatchingVideoAndTrustedPage(){
  val m=JSONObject().put("type","title").put("id","abcdefghijk").put("title"," Video name ")
  assertEquals("Video name",HdrBridge.title(m,"https://m.youtube.com/watch?v=abcdefghijk"))
  for(url in listOf("https://m.youtube.com/","https://m.youtube.com/watch?v=xxxxxxxxxxx","https://evil.example/watch?v=abcdefghijk"))assertNull(HdrBridge.title(m,url))
  assertNull(HdrBridge.title(m.put("title","  "),"https://m.youtube.com/watch?v=abcdefghijk"))
 }
 @Test fun sdrRequiresExplicitHostAuthorization(){
  val m=message().put("type","native").put("hdr",false)
  val url="https://m.youtube.com/watch?v=abcdefghijk"
  assertFalse(HdrBridge.valid(m,url));assertTrue(HdrBridge.valid(m,url,true))
  assertFalse(HdrBridge.valid(m,"https://m.youtube.com/watch?v=xxxxxxxxxxx",true))
  assertFalse(HdrBridge.valid(m.put("restricted",true),url,true))
 }
 @Test fun automaticSdrRequiresOptInAndPreservesRestrictions(){
  val url="https://m.youtube.com/watch?v=abcdefghijk"
  val m=message().put("type","sdr").put("hdr",false)
  assertFalse(HdrBridge.valid(m,url))
  assertTrue(HdrBridge.valid(m,url,sdrAllowed=true))
  assertFalse(HdrBridge.valid(m,"https://m.youtube.com/shorts/abcdefghijk",sdrAllowed=true))
  assertFalse(HdrBridge.valid(m,"https://m.youtube.com/watch?v=xxxxxxxxxxx",sdrAllowed=true))
  assertFalse(HdrBridge.valid(m.put("restricted",true),url,sdrAllowed=true))
 }
}
