package com.harmotube.android
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
class StreamResolverTest {
 private val id="abcdefghijk"
 private fun sample()=JSONObject("""{"videoDetails":{"videoId":"abcdefghijk","title":"Fixture"},"playabilityStatus":{"status":"OK"},"streamingData":{"adaptiveFormats":[{"url":"https://r.example.googlevideo.com/video","mimeType":"video/webm; codecs=vp9.2","height":1080,"colorInfo":{"transferCharacteristics":"SMPTEST2084"}},{"url":"https://r.example.googlevideo.com/audio","mimeType":"audio/mp4","bitrate":128000}]}}""")
 @Test fun hdrAndAudioAreSelectedTogether(){val s=StreamResolver.select(sample(),id);assertTrue(s.hdr);assertEquals(1080,s.height);assertTrue(s.audio.endsWith("/audio"))}
 @Test fun rejectsUnexpectedMediaHosts(){for(u in listOf("http://r.googlevideo.com/v","https://googlevideo.com.evil.test/v","https://user@r.googlevideo.com/v","https://r.googlevideo.com:81/v"))assertFalse(StreamResolver.mediaUrl(u))}
 @Test fun restrictedWinsOverHdr(){val r=sample();r.getJSONObject("videoDetails").put("isMfk",true);assertTrue(StreamResolver.restricted(r));try{StreamResolver.select(r,id);fail()}catch(_:IllegalArgumentException){}}
 @Test fun staleMetadataRejected(){try{StreamResolver.select(sample(),"xxxxxxxxxxx");fail()}catch(_:IllegalArgumentException){}}
 @Test fun noCipherFallback(){val r=sample();r.getJSONObject("streamingData").getJSONArray("adaptiveFormats").getJSONObject(0).remove("url");try{StreamResolver.select(r,id);fail()}catch(_:IllegalStateException){}}
 @Test fun selectedAudioTrackPreserved(){val r=sample();r.getJSONObject("streamingData").getJSONArray("adaptiveFormats").put(JSONObject("""{"url":"https://r.example.googlevideo.com/french","mimeType":"audio/mp4","bitrate":64000,"audioTrack":{"id":"fr"}}"""));assertTrue(StreamResolver.select(r,id,audioId="fr").audio.endsWith("/french"))}
 @Test fun hdrOnlyRejectsSdr(){val r=sample();r.getJSONObject("streamingData").getJSONArray("adaptiveFormats").getJSONObject(0).remove("colorInfo");try{StreamResolver.select(r,id,hdrOnly=true);fail()}catch(_:IllegalArgumentException){}}
 @Test fun missingSelectedAudioFallsBackToBrowser(){try{StreamResolver.select(sample(),id,audioId="unavailable",hdrOnly=true);fail()}catch(_:IllegalArgumentException){}}
 @Test fun availableHdrQualitiesExcludeSdrAndRetainSelectedAudio(){
  val r=sample();val formats=r.getJSONObject("streamingData").getJSONArray("adaptiveFormats")
  formats.put(JSONObject(formats.getJSONObject(0).toString()).put("height",2160))
  formats.put(JSONObject(formats.getJSONObject(0).toString()).put("height",720))
  val sdr=JSONObject(formats.getJSONObject(0).toString()).put("height",1440);sdr.remove("colorInfo");formats.put(sdr)
  val options=StreamResolver.hdrOptions(r,id,"")
  assertEquals(listOf(2160,1080,720),options.map {it.height});assertTrue(options.all {it.hdr})
  try{StreamResolver.hdrOptions(r,id,"missing");fail()}catch(_:IllegalArgumentException){}
 }
 @Test fun manualSdrOptionsKeepRestrictionAndAudioChecks(){
  val r=sample();r.getJSONObject("streamingData").getJSONArray("adaptiveFormats").getJSONObject(0).remove("colorInfo")
  val options=StreamResolver.options(r,id,"",false);assertEquals(1,options.size);assertFalse(options[0].hdr)
  try{StreamResolver.options(r,id,"missing",false);fail()}catch(_:IllegalArgumentException){}
  r.getJSONObject("videoDetails").put("isMembersOnly",true)
  try{StreamResolver.options(r,id,"",false);fail()}catch(_:IllegalArgumentException){}
 }
 @Test fun selectedVideoAndAudioRetainTheirOwnLengths(){
  val r=sample();val formats=r.getJSONObject("streamingData").getJSONArray("adaptiveFormats")
  formats.getJSONObject(0).put("contentLength","1916173");formats.getJSONObject(1).put("contentLength","300000")
  val stream=StreamResolver.select(r,id);assertEquals(1916173L,stream.videoLength);assertEquals(300000L,stream.audioLength)
 }
 @Test fun lengthFallsBackToSignedUrlMetadataWithoutRewritingIt(){
  val f=JSONObject().put("url","https://r.example.googlevideo.com/media?clen=9876543210&sig=fixture")
  assertEquals(9876543210L,StreamResolver.contentLength(f));assertTrue(f.getString("url").endsWith("sig=fixture"))
  f.put("contentLength","123");assertEquals(123L,StreamResolver.contentLength(f))
 }
 @Test fun invalidLengthsRemainUnknownRatherThanInventingBounds(){
  for(value in listOf("","-1","0","oops","999999999999999999999999"))assertEquals(0L,StreamResolver.contentLength(JSONObject().put("contentLength",value)))
  for(url in listOf("https://evil.example/media?clen=123","https://r.example.googlevideo.com/media?clen=10&clen=20","https://r.example.googlevideo.com/media?clen=-10"))assertEquals(0L,StreamResolver.contentLength(JSONObject().put("url",url)))
 }
 @Test fun stableAudioIdSelectsExactVariantNotDefaultOrSameLanguageDub(){
  val r=sample();val f=r.getJSONObject("streamingData").getJSONArray("adaptiveFormats")
  for(id in listOf("en-US.4","en-US.10","en-GB.4","fr-FR.10"))f.put(JSONObject().put("url","https://r.example.googlevideo.com/"+id).put("mimeType","audio/mp4").put("bitrate",128000).put("audioTrack",JSONObject().put("id",id).put("audioIsDefault",id=="en-US.10")))
  for(id in listOf("en-US.4","en-US.10","en-GB.4","fr-FR.10"))assertTrue(StreamResolver.select(r,this.id,audioId=id).audio.endsWith("/"+id))
  for(id in listOf("en-US.3","en.4","251;unresolved"))try{StreamResolver.select(r,this.id,audioId=id);fail("Must not substitute soundtrack")}catch(_:IllegalArgumentException){}
 }
 private fun track(id:String,kind:String,rate:Int=128000)=JSONObject().put("url","https://r.example.googlevideo.com/"+id+"?xtags=acont%3D"+kind+"%3Alang%3Den-US").put("mimeType","audio/mp4").put("bitrate",rate).put("audioTrack",JSONObject().put("id",id))
 @Test fun nativePrefersExplicitOriginalOverSelectedDubAtEveryQuality(){
  val r=sample();val f=r.getJSONObject("streamingData").getJSONArray("adaptiveFormats")
  f.put(track("en-US.10","dubbed-auto").put("audioTrack",JSONObject().put("id","en-US.10").put("audioIsDefault",true)))
  f.put(track("en-US.4","original",64000));f.put(track("en-US.4","original",128000))
  f.put(JSONObject(f.getJSONObject(0).toString()).put("height",720))
  for(selected in listOf("en-US.10","missing","")){
   val options=StreamResolver.options(r,id,selected,true)
   assertTrue(options.all {it.audioTrackId=="en-US.4"})
   assertEquals(1,options.map {it.audio}.distinct().size)
  }
 }
 @Test fun ambiguousOriginalsPreserveExactBrowserChoice(){
  val r=sample();val f=r.getJSONObject("streamingData").getJSONArray("adaptiveFormats")
  f.put(track("en-US.4","original"));f.put(track("fr.4","original"));f.put(track("es.3","dubbed"))
  assertEquals("es.3",StreamResolver.select(r,id,audioId="es.3").audioTrackId)
  try{StreamResolver.select(r,id,audioId="missing");fail()}catch(_:IllegalArgumentException){}
 }
 @Test fun labelsDefaultsAndConflictingMetadataCannotProveOriginal(){
  for(kind in listOf("dubbed","dubbed-auto","descriptive","not-original","original:acont=dubbed")){
   val r=sample();val f=r.getJSONObject("streamingData").getJSONArray("adaptiveFormats")
   val misleading=track("en-US.4",kind);misleading.getJSONObject("audioTrack").put("displayName","English original").put("audioIsDefault",true)
   f.put(misleading);f.put(track("fr.3","dubbed"))
   assertEquals("fr.3",StreamResolver.select(r,id,audioId="fr.3").audioTrackId)
  }
  val r=sample();val f=r.getJSONObject("streamingData").getJSONArray("adaptiveFormats")
  f.put(track("en-US.4","original"));f.put(track("en-US.4","descriptive"));f.put(track("fr.3","dubbed"))
  assertEquals("fr.3",StreamResolver.select(r,id,audioId="fr.3").audioTrackId)
 }
 @Test fun unsupportedOriginalDoesNotSubstituteAnotherSoundtrack(){
  val r=sample();val f=r.getJSONObject("streamingData").getJSONArray("adaptiveFormats")
  f.put(track("en-US.4","original").put("mimeType","audio/webm"));f.put(track("fr.3","dubbed"))
  assertEquals("fr.3",StreamResolver.select(r,id,audioId="fr.3").audioTrackId)
  try{StreamResolver.select(r,id,audioId="missing");fail()}catch(_:IllegalArgumentException){}
 }
 @Test fun absentSelectionAndSeveralUnknownSoundtracksMustNotGuess(){
  val r=sample();r.getJSONObject("streamingData").getJSONArray("adaptiveFormats").put(track("fr.3","dubbed"))
  try{StreamResolver.select(r,id,audioId="");fail()}catch(_:IllegalArgumentException){}
 }
}
