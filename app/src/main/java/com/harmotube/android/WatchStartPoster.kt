package com.harmotube.android

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.*
import android.widget.FrameLayout
import android.widget.ImageView
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.*
import kotlin.math.roundToInt

/** One small, short-lived image of the selected thumbnail. Never capture a whole screen or persist it. */
internal class WatchStartPoster(private val frame: FrameLayout, private val browser: View, private val bridge: HdrBridge) {
    private class Capture(val source: String, val url: String) { var bitmap: Bitmap? = null }
    private var capture: Capture? = null
    private var image: ImageView? = null
    private var fetch: Job? = null
    private var region: PlayerRegion? = null
    private var started = 0L
    private val expire = Runnable { clear("timeout") }
    private val releaseUnused = Runnable { if (bridge.posterTarget == null) clear("unused") }

    private fun surface(v: View): SurfaceView? {
        if (v is SurfaceView && v.isShown && v.holder.surface.isValid) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) surface(v.getChildAt(i))?.let {return it}
        return null
    }

    fun prepare(source: String, url: String, data: JSONObject) {
        if (capture?.let { it.source == source && it.url == url } == true) return
        clear("replace")
        val area = PlayerRegion.parse(data) ?: return
        val pending = Capture(source,url)
        capture = pending
        frame.postDelayed(releaseUnused,2500)
        val view = surface(browser)
        val box = view?.let {area.bounds(0,0,it.width,it.height)}
        // Partially visible artwork is recovered from the exact card URL instead of cropping it.
        if (view != null && box != null && area.y >= 0 &&
            (area.y + area.height) * view.width / area.viewportWidth <= view.height + 1) {
            val src = Rect(box[0],box[1],box[2],box[3])
            val scale = minOf(1f,480f/maxOf(src.width(),src.height()))
            val bitmap = Bitmap.createBitmap(maxOf(1,(src.width()*scale).toInt()),maxOf(1,(src.height()*scale).toInt()),Bitmap.Config.ARGB_8888)
            val requested = runCatching {
                PixelCopy.request(view,src,bitmap,{result ->
                    if (capture === pending) {
                        if (result == PixelCopy.SUCCESS) ready(pending,bitmap) else recover(pending,data.optString("thumbnail"))
                    }
                },Handler(Looper.getMainLooper()))
            }
            if (requested.isSuccess) return
        }
        recover(pending,data.optString("thumbnail"))
    }

    private fun recover(pending: Capture, address: String) {
        val url = runCatching { URL(address) }.getOrNull() ?: return
        if (url.protocol != "https" || !url.host.endsWith(".ytimg.com") || url.userInfo != null || url.port !in listOf(-1,443)) return
        fetch = CoroutineScope(Dispatchers.Main).launch {
            val bitmap = withContext(Dispatchers.IO) { runCatching {
                val c = url.openConnection() as HttpsURLConnection
                try {
                    c.instanceFollowRedirects=false; c.connectTimeout=1500; c.readTimeout=1500
                    val bytes=c.inputStream.use {input ->
                        val output=java.io.ByteArrayOutputStream()
                        val chunk=ByteArray(8192)
                        while(true) {
                            val count=input.read(chunk)
                            if(count<0)break
                            if(output.size()+count>512*1024)return@runCatching null
                            output.write(chunk,0,count)
                        }
                        output.toByteArray()
                    }
                    val bounds=BitmapFactory.Options().apply {inJustDecodeBounds=true}
                    BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
                    if(bounds.outWidth !in 1..4096 || bounds.outHeight !in 1..4096) return@runCatching null
                    val options=BitmapFactory.Options()
                    while(maxOf(bounds.outWidth,bounds.outHeight)/options.inSampleSize.coerceAtLeast(1)>640)
                        options.inSampleSize=options.inSampleSize.coerceAtLeast(1)*2
                    BitmapFactory.decodeByteArray(bytes,0,bytes.size,options)
                } finally {c.disconnect()}
            }.getOrNull() }
            if(bitmap!=null) ready(pending,bitmap)
        }
    }

    private fun ready(pending: Capture, bitmap: Bitmap) {
        if(capture !== pending) return
        pending.bitmap=bitmap
        if(bridge.posterTarget != null) display(bitmap)
    }

    fun show(source: String, url: String, watch: String) {
        val pending=capture?.takeIf {it.source==source && it.url==url} ?: return
        frame.removeCallbacks(releaseUnused)
        bridge.posterTarget=watch to HdrBridge.videoId(url)
        started=SystemClock.elapsedRealtime()
        frame.postDelayed(expire,15000)
        pending.bitmap?.let(::display)
        bridge.settingsChanged()
    }

    private fun display(bitmap: Bitmap) {
        if(image!=null) return
        val config=frame.resources.configuration
        val unfolded=config.smallestScreenWidthDp>=600
        val width=if(unfolded && frame.width>frame.height)(frame.width*0.7).roundToInt() else frame.width
        val top=if(unfolded || frame.width>frame.height)0 else (48*frame.resources.displayMetrics.density).roundToInt()
        image=ImageView(frame.context).apply {
            scaleType=ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(android.graphics.Color.BLACK)
            setImageBitmap(bitmap)
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            elevation=frame.resources.displayMetrics.density
            frame.addView(this,params(0,top,width,(width*9f/16).roundToInt()))
        }
        region?.let(::place)
        if(BuildConfig.DEBUG) Log.i("GeckoWatchPoster","shown elapsed_ms=${SystemClock.elapsedRealtime()-started}")
    }
    private fun params(x:Int,y:Int,w:Int,h:Int)=FrameLayout.LayoutParams(w,h,Gravity.TOP or Gravity.LEFT).apply {leftMargin=x;topMargin=y}
    fun place(area: PlayerRegion) {
        region=area
        val view=image ?: return
        val b=area.bounds(0,0,frame.width,frame.height) ?: return
        view.layoutParams=params(b[0],b[1],b[2]-b[0],b[3]-b[1])
    }
    fun reconcile(selected:String?, id:String) {
        val target=bridge.posterTarget ?: return
        if(target.first!=selected || target.second!=id) clear("navigation")
    }
    fun clear(reason:String) {
        frame.removeCallbacks(expire);frame.removeCallbacks(releaseUnused)
        fetch?.cancel();fetch=null
        if(bridge.posterTarget!=null && BuildConfig.DEBUG) Log.i("GeckoWatchPoster","removed reason=$reason elapsed_ms=${SystemClock.elapsedRealtime()-started}")
        image?.let {frame.removeView(it);it.setImageDrawable(null)}
        bridge.posterTarget=null;image=null;capture=null;region=null
    }
}
