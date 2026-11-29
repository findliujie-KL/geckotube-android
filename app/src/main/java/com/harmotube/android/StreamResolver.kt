package com.harmotube.android

import org.json.JSONObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder

/** Anonymous transport: deliberately never reads Android WebView cookies. */
class StreamResolver(private val nativeClient:okhttp3.OkHttpClient?=null) {
    @Volatile private var call:okhttp3.Call?=null
    @Volatile private var connection: HttpURLConnection? = null
    fun cancel() { connection?.disconnect();call?.cancel() }
    data class Stream(val video: String, val audio: String, val title: String, val hdr: Boolean, val height: Int, val videoLength:Long=0, val audioLength:Long=0, val audioTrackId:String="")
    companion object {
        const val MEDIA_UA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15"
        fun mediaUrl(value: String): Boolean = try {
            val u = URI(value)
            u.scheme == "https" && u.host?.endsWith(".googlevideo.com") == true && u.userInfo == null && (u.port == -1 || u.port == 443)
        } catch (_: Exception) { false }
        fun contentLength(f:JSONObject):Long {
            f.optString("contentLength").toLongOrNull()?.takeIf {it>0}?.let {return it}
            return runCatching {
                val address=f.optString("url");if(!mediaUrl(address))return 0
                val values=URI(address).rawQuery.orEmpty().split('&').filter {it.substringBefore('=')=="clen"}
                URLDecoder.decode(values.singleOrNull()?.substringAfter('=') ?: "","UTF-8").toLongOrNull()?.takeIf {it>0} ?: 0
            }.getOrDefault(0)
        }
        fun restricted(r: JSONObject): Boolean {
            val d = r.optJSONObject("videoDetails") ?: JSONObject()
            val reason = r.optJSONObject("playabilityStatus")?.optString("reason").orEmpty()
            return listOf("isMfk", "is_mfk", "isMadeForKids", "isMembersOnly").any { d.optBoolean(it) } ||
                Regex("members.only|join this channel.*(?:access|watch)", RegexOption.IGNORE_CASE).containsMatchIn(reason)
        }
        fun hdr(f: JSONObject): Boolean = f.optString("qualityLabel").contains("HDR", true) ||
            Regex("SMPTE(?:ST)?2084|HLG", RegexOption.IGNORE_CASE).containsMatchIn(f.optJSONObject("colorInfo")?.optString("transferCharacteristics").orEmpty())
        fun hdrOptions(r:JSONObject,id:String,audioId:String):List<Stream> = options(r,id,audioId,true)
        fun options(r:JSONObject,id:String,audioId:String,hdrOnly:Boolean):List<Stream> {
            val formats=r.optJSONObject("streamingData")?.optJSONArray("adaptiveFormats")
            val supported=(0 until (formats?.length() ?: 0)).map {formats!!.getJSONObject(it)}
                .filter {it.optString("mimeType").startsWith("video/") && mediaUrl(it.optString("url")) && Regex("avc1|vp9|vp09").containsMatchIn(it.optString("mimeType"))}
            val candidates=supported.filter {hdr(it)}.ifEmpty {if(hdrOnly)emptyList() else supported}
            val heights=candidates.map {it.optInt("height")}.filter {it>0}.distinct().sortedDescending()
            require(heights.isNotEmpty()) {if(hdrOnly)"No HDR stream. Using the YouTube web player." else "No supported direct video stream. Using the YouTube web player."}
            return heights.map {select(r,id,maxHeight=it,audioId=audioId,hdrOnly=hdrOnly)}.distinctBy {it.height}
        }
        /** Explicit YouTube content classification, not display text, language or default status. */
        private fun audioContent(f:JSONObject):String? = runCatching {
            val address=f.optString("url");if(!mediaUrl(address))return null
            val tags=URI(address).rawQuery.orEmpty().split('&').filter {it.substringBefore('=')=="xtags"}
            val tag=tags.singleOrNull()?.substringAfter('=') ?: return null
            val content=URLDecoder.decode(tag,"UTF-8").split(':').filter {it.substringBefore('=')=="acont"}
            content.singleOrNull()?.substringAfter('=')
        }.getOrNull()
        private fun originalAudio(audios:List<JSONObject>):JSONObject? {
            val groups=audios.groupBy {it.optJSONObject("audioTrack")?.optString("id").orEmpty()}
            val originals=groups.filter { (id,formats) ->
                id.isNotBlank() && formats.any {audioContent(it)=="original"} &&
                formats.all {audioContent(it).let {content -> content==null || content=="original"} && it.optJSONObject("audioTrack")?.optBoolean("isAutoDubbed")!=true}
            }
            // Several encodings of one soundtrack are fine; several originals are ambiguous.
            return originals.values.singleOrNull()?.firstOrNull {audioContent(it)=="original"}
        }
        fun select(r: JSONObject, id: String, maxHeight: Int = 2160, audioId: String = "", hdrOnly: Boolean = false): Stream {
            require(r.optJSONObject("videoDetails")?.optString("videoId") == id) { "Video metadata changed. Try again." }
            require(!restricted(r)) { "This video uses the signed-in YouTube web player." }
            require(r.optJSONObject("playabilityStatus")?.optString("status") == "OK") { "This video uses the YouTube web player." }
            val array = r.optJSONObject("streamingData")?.optJSONArray("adaptiveFormats")
            val formats = (0 until (array?.length() ?: 0)).map { array!!.getJSONObject(it) }.filter { mediaUrl(it.optString("url")) }
            val videos = formats.filter { it.optString("mimeType").startsWith("video/") && Regex("avc1|vp9|vp09").containsMatchIn(it.optString("mimeType")) }
            val pool = videos.filter { hdr(it) }.ifEmpty { videos.filter { !hdr(it) } }.sortedWith(compareByDescending<JSONObject> { it.optInt("height") }.thenByDescending { it.optInt("fps") })
            val video = pool.firstOrNull { it.optInt("height") <= maxHeight } ?: pool.lastOrNull() ?: error("No supported direct video stream. Using the YouTube web player.")
            val audios = formats.filter { it.optString("mimeType").startsWith("audio/mp4") }.sortedByDescending { it.optInt("bitrate") }
            val original=originalAudio(audios)
            val audio = original ?: if(audioId.isNotEmpty()) {
                audios.firstOrNull {it.optJSONObject("audioTrack")?.optString("id")==audioId}
                    ?: throw IllegalArgumentException("Selected audio is unavailable. Using the YouTube web player.")
            } else {
                // No selected identity: only a single known soundtrack is safe, never a default dub.
                require(audios.map {it.optJSONObject("audioTrack")?.optString("id").orEmpty()}.distinct().size<=1) { "Selected audio is unavailable. Using the YouTube web player." }
                audios.firstOrNull() ?: error("No supported audio stream. Using the YouTube web player.")
            }
            require(!hdrOnly || hdr(video)) { "No HDR stream. Using the YouTube web player." }
            return Stream(video.getString("url"), audio.getString("url"), r.optJSONObject("videoDetails")?.optString("title").orEmpty(), hdr(video), video.optInt("height"), contentLength(video), contentLength(audio), audio.optJSONObject("audioTrack")?.optString("id").orEmpty())
        }
    }
    private fun request(address: String, cookie: String, body: String? = null, visitor: String = ""): Pair<String,List<String>> {
        nativeClient?.let {return requestWithGoogleDns(it,address,cookie,body,visitor)}
        val stage=if(body==null) "watch" else "player"
        val started=android.os.SystemClock.elapsedRealtime()
        var phase="setup"
        var status=0
        fun diagnostic(event:String,category:String="none") {
            if(BuildConfig.DEBUG)runCatching {android.util.Log.i("HarmoResolve","stage=$stage event=$event phase=$phase elapsed_ms=${android.os.SystemClock.elapsedRealtime()-started} http=$status category=$category")}
        }
        diagnostic("start")
        val c = URL(address).openConnection() as HttpURLConnection
        connection=c
        try {
            check(!Thread.currentThread().isInterrupted)
            c.connectTimeout = 15000; c.readTimeout = 25000
            c.setRequestProperty("User-Agent", if (body == null) "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/147.0.0.0 Safari/537.36" else MEDIA_UA)
            c.setRequestProperty("Cookie", cookie)
            if (body != null) {
                c.requestMethod = "POST"; c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.setRequestProperty("X-Youtube-Client-Name", "101"); c.setRequestProperty("X-Youtube-Client-Version", "1.02")
                c.setRequestProperty("Origin", "https://www.youtube.com")
                if (visitor.isNotEmpty()) c.setRequestProperty("X-Goog-Visitor-Id", visitor)
                phase="send";c.outputStream.use { it.write(body.toByteArray()) }
            }
            phase="response";status=c.responseCode;diagnostic("response")
            require(status == 200) { "The GeckoTube player could not open this stream. Using the YouTube web player." }
            val cookies = c.headerFields.filterKeys { it?.equals("set-cookie", true) == true }.values.flatten().map { it.substringBefore(';') }
            phase="body";val result=c.inputStream.bufferedReader().use { it.readText() }
            diagnostic("complete")
            return result to cookies
        } catch(e:Exception) {
            diagnostic("error",if(status!=0 && status!=200) "http" else MediaRequestTrace.category(e))
            throw e
        } finally { c.disconnect();connection=null }
    }
    private fun requestWithGoogleDns(client:okhttp3.OkHttpClient,address:String,cookie:String,body:String?,visitor:String):Pair<String,List<String>> {
        val stage=if(body==null) "watch" else "player"
        val start=android.os.SystemClock.elapsedRealtime()
        var phase="setup";var status=0
        fun diagnostic(event:String,category:String="none") {
            if(BuildConfig.DEBUG)runCatching {android.util.Log.i("HarmoResolve","stage=$stage event=$event phase=$phase elapsed_ms=${android.os.SystemClock.elapsedRealtime()-start} http=$status category=$category")}
        }
        diagnostic("start")
        try {
            check(!Thread.currentThread().isInterrupted)
            val builder=okhttp3.Request.Builder().url(address).header("User-Agent",if(body==null) "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/147.0.0.0 Safari/537.36" else MEDIA_UA).header("Cookie",cookie)
            if(body!=null) {
                builder.header("X-Youtube-Client-Name","101").header("X-Youtube-Client-Version","1.02").header("Origin","https://www.youtube.com")
                if(visitor.isNotEmpty())builder.header("X-Goog-Visitor-Id",visitor)
                builder.post(body.toRequestBody("application/json".toMediaType()))
            }
            phase="response";val request=client.newCall(builder.build());call=request
            request.execute().use {response ->
                status=response.code;diagnostic("response")
                require(status==200){"The GeckoTube player could not open this stream. Using the YouTube web player."}
                val cookies=response.headers.values("Set-Cookie").map {it.substringBefore(';')}
                phase="body";val text=response.body?.string() ?: "";diagnostic("complete")
                return text to cookies
            }
        }catch(e:Exception){diagnostic("error",if(status!=0 && status!=200)"http" else MediaRequestTrace.category(e));throw e}
        finally {call=null}
    }
    fun resolve(id: String, audioId: String, hdrOnly: Boolean = false): Stream =
        select(resolveMetadata(id),id,audioId=audioId,hdrOnly=hdrOnly)
    fun resolveHdrOptions(id:String,audioId:String):List<Stream> = hdrOptions(resolveMetadata(id),id,audioId)
    fun resolveOptions(id:String,audioId:String,hdrOnly:Boolean):List<Stream> = options(resolveMetadata(id),id,audioId,hdrOnly)
    private fun resolveMetadata(id: String): JSONObject {
        require(Regex("[A-Za-z0-9_-]{11}").matches(id))
        val initialCookie = "PREF=hl=en&tz=UTC; SOCS=CAI"
        val (html,cookies) = request("https://www.youtube.com/watch?v=$id&bpctr=9999999999&has_verified=1", initialCookie)
        val visitor = Regex("\"VISITOR_DATA\"\\s*:\\s*\"([^\"]+)\"").find(html)?.groupValues?.get(1).orEmpty()
        val sts = Regex("\"STS\"\\s*:\\s*(\\d+)").find(html)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val client = JSONObject().put("clientName","VISIONOS").put("clientVersion","1.02").put("deviceMake","Apple").put("deviceModel","RealityDevice17,1").put("userAgent",MEDIA_UA).put("osName","visionOS").put("osVersion","26.5.23O471").put("hl","en").put("timeZone","UTC").put("utcOffsetMinutes",0)
        val body = JSONObject().put("context",JSONObject().put("client",client)).put("videoId",id).put("contentCheckOk",true).put("racyCheckOk",true)
            .put("playbackContext",JSONObject().put("contentPlaybackContext",JSONObject().put("html5Preference","HTML5_PREF_WANTS").put("signatureTimestamp",sts)))
        val (data,_) = request("https://www.youtube.com/youtubei/v1/player?prettyPrint=false", (listOf(initialCookie)+cookies).joinToString("; "), body.toString(), visitor)
        return try {JSONObject(data)} catch(e:Exception) {
            if(BuildConfig.DEBUG)android.util.Log.i("HarmoResolve","stage=player event=error phase=parse elapsed_ms=0 http=200 category=invalid_json")
            throw e
        }
    }
}
