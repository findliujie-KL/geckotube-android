package com.harmotube.android

import android.app.*
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.*
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.*
import androidx.media3.exoplayer.source.*
import java.util.concurrent.Executors

/** On-device stream/player owner. Activity lifetime does not govern audio lifetime. */
@UnstableApi
class NativePlaybackService:Service() {
    private val app get()=application as HarmoApplication
    private val main=Handler(Looper.getMainLooper())
    private val worker=Executors.newSingleThreadExecutor()
    private val googleDnsEnabled by lazy {getSharedPreferences("settings",0).getBoolean("native_google_dns",false)}
    private val googleDnsClient by lazy {if(googleDnsEnabled)NativeGoogleDns.client() else null}
    private val resolver by lazy {StreamResolver(googleDnsClient)}
    private lateinit var session:MediaSession
    lateinit var player:ExoPlayer
        private set
    var request:HdrBridge.Request?=null
        private set
    var streams:List<StreamResolver.Stream> = emptyList()
        private set
    var selectedHeight=0
        private set
    private var kind="video"
    var status="Opening video…"
        private set
    var failed=false
        private set
    var onChanged:(()->Unit)?=null
    val extras by lazy {NativeExtras(this,app)}
    private val extrasTick=object:Runnable {override fun run(){if(closed)return;extras.tick();main.postDelayed(this,250)}}
    private var closed=false
    val isClosing get()=closed
    private var resolving=false
    private var startPosition=0L
    private var startedAt=0L
    private val bufferStats=NativeBufferStats{SystemClock.elapsedRealtime()}
    private val bufferReport=object:Runnable {
        override fun run(){if(closed)return;reportBuffer();main.postDelayed(this,5000)}
    }
    private fun reportBuffer(){
        if(!BuildConfig.DEBUG || !::player.isInitialized)return
        DiagnosticMediaDataSource.reportReads()
        val s=bufferStats.sample()
        val state=when(player.playbackState){Player.STATE_BUFFERING->"buffering";Player.STATE_READY->"ready";Player.STATE_ENDED->"ended";else->"idle"}
        android.util.Log.i("HarmoBuffer","state=$state height=$selectedHeight kind=$kind interval_ms=${s.intervalMs} loading=${player.isLoading} play=${player.playWhenReady} buffered_ms=${player.totalBufferedDuration.coerceAtLeast(0)} video_bytes=${s.videoBytes} audio_bytes=${s.audioBytes} video_active=${s.videoActive} audio_active=${s.audioActive} video_idle_ms=${s.videoIdleMs} audio_idle_ms=${s.audioIdleMs}")
    }
    private var diagnosticSourceId=0L
    private fun sourceFactory(track:NativeBufferStats.Track,contentLength:Long,sourceId:Long):ProgressiveMediaSource.Factory {
        val http:androidx.media3.datasource.HttpDataSource.Factory=googleDnsClient?.let {androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(it).setUserAgent(StreamResolver.MEDIA_UA)}
            ?: DefaultHttpDataSource.Factory().setUserAgent(StreamResolver.MEDIA_UA)
        http.setDefaultRequestProperties(mapOf("Referer" to "https://www.youtube.com/"))
        val listener=object:TransferListener {
            override fun onTransferInitializing(source:DataSource,dataSpec:DataSpec,isNetwork:Boolean){}
            override fun onTransferStart(source:DataSource,dataSpec:DataSpec,isNetwork:Boolean){if(isNetwork)bufferStats.started(track)}
            override fun onBytesTransferred(source:DataSource,dataSpec:DataSpec,isNetwork:Boolean,bytesTransferred:Int){if(isNetwork)bufferStats.received(track,bytesTransferred)}
            override fun onTransferEnd(source:DataSource,dataSpec:DataSpec,isNetwork:Boolean){if(isNetwork)bufferStats.ended(track)}
        }
        val upstream=DataSource.Factory {http.createDataSource().apply {if(BuildConfig.DEBUG)addTransferListener(listener)}}
        val bounded=BoundedMediaDataSource.Factory(upstream,contentLength){e ->
            if(BuildConfig.DEBUG)android.util.Log.i("HarmoRange","track=${track.name} source=$sourceId known=${e.known} bounded=${e.bounded} requested_bytes=${e.requestedBytes} response=${e.response} verified=${e.verified}")
        }
        return ProgressiveMediaSource.Factory(if(BuildConfig.DEBUG)DataSource.Factory {
            DiagnosticMediaDataSource(bounded.createDataSource(),track.name,sourceId)
        } else bounded)
            // Scheduling checkpoints, not HTTP range sizes: revisit A/V balance frequently.
            .setContinueLoadingCheckIntervalBytes(if(track==NativeBufferStats.Track.AUDIO)32*1024 else 256*1024)
    }
    private fun mediaSource(track:NativeBufferStats.Track,length:Long,url:String):MediaSource {
        val sourceId=++diagnosticSourceId
        val source=sourceFactory(track,length,sourceId).createMediaSource(MediaItem.fromUri(url))
        if(BuildConfig.DEBUG)source.addEventListener(main,object:MediaSourceEventListener {
            private val errors=mutableMapOf<Long,Int>()
            private fun log(stage:String,event:LoadEventInfo,extra:String="") {
                runCatching {android.util.Log.i("HarmoLoad","track=${track.name} source=$sourceId task=${event.loadTaskId} stage=$stage duration_ms=${event.loadDurationMs} bytes=${event.bytesLoaded} $extra")}
            }
            override fun onLoadStarted(windowIndex:Int,mediaPeriodId:MediaSource.MediaPeriodId?,loadEventInfo:LoadEventInfo,mediaLoadData:MediaLoadData,retryCount:Int){log("started",loadEventInfo,"retry_count=$retryCount")}
            override fun onLoadCompleted(windowIndex:Int,mediaPeriodId:MediaSource.MediaPeriodId?,loadEventInfo:LoadEventInfo,mediaLoadData:MediaLoadData){log("completed",loadEventInfo,"errors=${errors.remove(loadEventInfo.loadTaskId) ?: 0}")}
            override fun onLoadCanceled(windowIndex:Int,mediaPeriodId:MediaSource.MediaPeriodId?,loadEventInfo:LoadEventInfo,mediaLoadData:MediaLoadData){log("canceled",loadEventInfo,"errors=${errors.remove(loadEventInfo.loadTaskId) ?: 0}")}
            override fun onLoadError(windowIndex:Int,mediaPeriodId:MediaSource.MediaPeriodId?,loadEventInfo:LoadEventInfo,mediaLoadData:MediaLoadData,error:java.io.IOException,wasCanceled:Boolean){
                val count=(errors[loadEventInfo.loadTaskId] ?: 0)+1
                val code=(error as? androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException)?.responseCode ?: 0
                log("error",loadEventInfo,"error_index=$count canceled=$wasCanceled http=$code category=${MediaRequestTrace.category(error)}")
                if(wasCanceled)errors.remove(loadEventInfo.loadTaskId) else errors[loadEventInfo.loadTaskId]=count
            }
        })
        return source
    }
    inner class LocalBinder:Binder(){val service get()=this@NativePlaybackService}
    override fun onBind(intent:Intent?)=LocalBinder()
    override fun onCreate() {
        super.onCreate();app.nativePlaybackService=this
        val nm=getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("native_hdr","GeckoTube player",NotificationManager.IMPORTANCE_LOW))
        player=ExoPlayer.Builder(this).setSeekBackIncrementMs(NativePlaybackPolicy.SEEK_INCREMENT_MS).setSeekForwardIncrementMs(NativePlaybackPolicy.SEEK_INCREMENT_MS).setLoadControl(DefaultLoadControl.Builder()
            // Keep an actual time reserve for bursty HDR delivery, rather than chasing first frame.
            .setBufferDurationsMs(15000,45000,4000,8000)
            .setPrioritizeTimeOverSizeThresholds(true).build()).build().apply {
            setAudioAttributes(AudioAttributes.DEFAULT,true);setHandleAudioBecomingNoisy(true)
            setWakeMode(C.WAKE_MODE_NETWORK);setSeekParameters(SeekParameters.EXACT)
        }
        session=MediaSession(this,"HarmoTubeNative").apply {
            setCallback(object:MediaSession.Callback(){
                override fun onPlay(){player.play()}
                override fun onPause(){player.pause()}
                override fun onSeekTo(pos:Long){seekTo(pos)}
                override fun onStop(){finishPlayback(false,false)}
            })
            setSessionActivity(openPlayer());isActive=true
        }
        player.addListener(object:Player.Listener {
            override fun onEvents(p:Player,events:Player.Events){
                if(closed)return
                if(!resolving)status=when(p.playbackState){
                    Player.STATE_BUFFERING -> "Buffering · ${selectedHeight}p $kind"
                    Player.STATE_READY -> "${selectedHeight}p $kind"
                    Player.STATE_ENDED -> "Finished"
                    else -> status
                }
                if(events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED))reportBuffer()
                publish();onChanged?.invoke()
            }
            override fun onPositionDiscontinuity(oldPosition:Player.PositionInfo,newPosition:Player.PositionInfo,reason:Int){extras.changedPosition()}
            override fun onPlayerError(error:PlaybackException){
                android.util.Log.w("HarmoHdr","player_error code=${error.errorCode}")
                app.nativeCache=null;fail("player_error")
            }
            override fun onRenderedFirstFrame(){
                request?.let { if(app.hdr.posterTarget==(it.tabId to it.id))app.hdr.onPosterEvent?.invoke("native-frame",null) }
                android.util.Log.i("HarmoHdr","first_frame elapsed_ms=${SystemClock.elapsedRealtime()-startedAt}")}
        })
        main.post(extrasTick)
        if(BuildConfig.DEBUG)main.postDelayed(bufferReport,5000)
    }
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        when(intent?.action){
            "pause" -> player.pause()
            "play" -> player.play()
            "stop" -> finishPlayback(false,false)
            else -> if(request==null){
                startForeground(2102,notification())
                val r=app.hdr.active
                if(r==null || !app.hdr.valid(r)){stopSelf();return START_NOT_STICKY}
                if(BuildConfig.DEBUG)android.util.Log.i("HarmoDns","mode=${if(googleDnsEnabled) "google_udp" else "system"} event=session_start")
                request=r;startPosition=(r.position*1000).toLong();startedAt=SystemClock.elapsedRealtime()
                resolving=true;status="Finding video qualities…";player.playWhenReady=true
                val cache=app.nativeCache?.takeIf {it.id==r.id && it.audioId==r.audioId && it.hdrOnly==r.hdrOnly && SystemClock.elapsedRealtime()-it.at in 0L..120000L}
                worker.execute {
                    try {
                        val options=cache?.streams ?: resolver.resolveOptions(r.id,r.audioId,r.hdrOnly)
                        main.post {
                            if(closed)return@post
                            if(!app.hdr.valid(r)){finishPlayback(false,false);return@post}
                            streams=options;resolving=false
                            app.nativeCache=HarmoApplication.NativeStreamCache(r.id,r.audioId,r.hdrOnly,cache?.at ?: SystemClock.elapsedRealtime(),options)
                            android.util.Log.i("HarmoHdr","resolved elapsed_ms=${SystemClock.elapsedRealtime()-startedAt} cached=${cache!=null} qualities=${options.size}")
                            val preferred=getSharedPreferences("settings",0).getInt("native_height",1080)
                            switchQuality(NativePlaybackPolicy.height(options.map {it.height},preferred),false)
                        }
                    }catch(e:Exception){
                        val reason=when(e.message){
                            "Selected audio is unavailable. Using the YouTube web player." -> "selected_audio_unavailable"
                            "No HDR stream. Using the YouTube web player." -> "hdr_unavailable"
                            "No supported direct video stream. Using the YouTube web player." -> "direct_video_unavailable"
                            "No supported audio stream. Using the YouTube web player." -> "audio_unavailable"
                            else -> "resolve_failed"
                        }
                        if(BuildConfig.DEBUG)android.util.Log.i("HarmoResolve","stage=overall event=error elapsed_ms=${SystemClock.elapsedRealtime()-startedAt} reason=$reason category=${MediaRequestTrace.category(e)}")
                        main.post {if(!closed)fail(reason)}
                    }
                }
            }
        }
        return START_NOT_STICKY
    }
    fun seekTo(positionMs:Long){
        if(closed)return
        val target=positionMs.coerceAtLeast(0)
        if(player.mediaItemCount==0)startPosition=target else player.seekTo(target)
    }
    fun switchQuality(height:Int,remember:Boolean=true) {
        if(closed)return
        val stream=streams.firstOrNull {it.height==height} ?: return
        val position=if(player.mediaItemCount>0)player.currentPosition else startPosition
        val playing=player.playWhenReady
        if(remember)getSharedPreferences("settings",0).edit().putInt("native_height",height).apply()
        selectedHeight=height;kind=if(stream.hdr)"HDR" else "SDR";status="Buffering · ${height}p $kind"
        player.setMediaSource(MergingMediaSource(true,true,
            mediaSource(NativeBufferStats.Track.VIDEO,stream.videoLength,stream.video),
            mediaSource(NativeBufferStats.Track.AUDIO,stream.audioLength,stream.audio)),position)
        player.prepare();player.playWhenReady=playing
        session.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,"GeckoTube player")
            .putLong(MediaMetadata.METADATA_KEY_DURATION,if(player.duration>0)player.duration else -1).build())
        publish();onChanged?.invoke()
    }
    private fun fail(reason:String){
        if(closed)return
        failed=true;android.util.Log.w("HarmoHdr","native_failure reason=$reason")
        if(onChanged!=null)onChanged?.invoke() else finishPlayback(false,true)
    }
    private fun openPlayer():PendingIntent {
        val inline=app.nativeInlineToken!=null && app.nativeInlineToken==app.hdr.active?.token
        val target=if(inline)MainActivity::class.java else NativeHdrActivity::class.java
        return PendingIntent.getActivity(this,if(inline)1 else 0,Intent(this,target).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
    private fun action(name:String)=PendingIntent.getService(this,name.hashCode(),Intent(this,NativePlaybackService::class.java).setAction(name),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun notification():Notification {
        val playing=player.playWhenReady
        return Notification.Builder(this,"native_hdr").setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("GeckoTube player").setContentText(status).setContentIntent(openPlayer())
            .setOnlyAlertOnce(true).setOngoing(playing).setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(Notification.Action.Builder(if(playing)android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,if(playing)"Pause" else "Play",action(if(playing)"pause" else "play")).build())
            .addAction(Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"Stop",action("stop")).build())
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0,1)).build()
    }
    private fun publish(){
        if(closed)return
        session.setSessionActivity(openPlayer())
        val state=when {player.playbackState==Player.STATE_ENDED -> PlaybackState.STATE_STOPPED
            !player.playWhenReady -> PlaybackState.STATE_PAUSED
            resolving || player.playbackState==Player.STATE_BUFFERING -> PlaybackState.STATE_BUFFERING
            else -> PlaybackState.STATE_PLAYING}
        session.setPlaybackState(PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_STOP)
            .setState(state,player.currentPosition,if(player.isPlaying)1f else 0f).build())
        getSystemService(NotificationManager::class.java).notify(2102,notification())
    }
    fun finishPlayback(resumeBrowser:Boolean,bypass:Boolean){
        if(closed)return
        extras.stop()
        closed=true
        if(app.nativeInlineToken==request?.token)app.nativeInlineToken=null
        val position=if(player.mediaItemCount>0)player.currentPosition else startPosition
        player.pause();request?.let {app.hdr.release(it,position/1000.0,resumeBrowser,bypass)}
        onChanged?.invoke();stopForeground(STOP_FOREGROUND_REMOVE);stopSelf()
    }
    override fun onTaskRemoved(rootIntent:Intent?){finishPlayback(false,false)}
    override fun onDestroy(){
        if(!closed)finishPlayback(false,false)
        onChanged=null;resolver.cancel();worker.shutdownNow();main.removeCallbacksAndMessages(null)
        session.release();player.release();if(app.nativePlaybackService===this)app.nativePlaybackService=null;super.onDestroy()
    }
}
