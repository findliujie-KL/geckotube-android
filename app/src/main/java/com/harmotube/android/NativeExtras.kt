package com.harmotube.android

import android.app.AlertDialog
import android.content.Context
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color
import android.view.Gravity
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import org.json.JSONObject

/** Text-only metadata from the retained, trusted YouTube document. No URLs or credentials. */
@UnstableApi
class NativeExtras(private val service:NativePlaybackService,private val app:HarmoApplication) {
    data class Chapter(val title:String,val position:Double)
    var chapters:List<Chapter> = emptyList();private set
    var tracks:List<Pair<Int,String>> = emptyList();private set
    var selected=-1;private set
    var text="";private set
    var status="Subtitles off";private set
    private var revision=0
    private var started=false
    val enabled get()=app.getSharedPreferences("settings",0).getBoolean("native_extras",false)
    private val history get()=app.getSharedPreferences("settings",0).getBoolean("native_history",false)
    fun changedPosition(){revision++;text=""}
    fun tick(){
        if(!enabled){text="";chapters=emptyList();tracks=emptyList();selected=-1}
        if(!enabled&&!history){started=false;return}
        val r=service.request ?: return
        if(!started){started=app.hdr.nativeExtrasCommand(r,"start");if(!started)return}
        app.hdr.nativeExtrasCommand(r,"sample",JSONObject().put("position",service.player.currentPosition/1000.0)
            .put("playing",service.player.isPlaying).put("speed",service.player.playbackParameters.speed).put("revision",revision))
    }
    fun receive(m:JSONObject){
        if(m.optString("type")=="native-history-status"){
            if(BuildConfig.DEBUG)android.util.Log.i("HarmoHistory","status=${if(m.optString("status")=="sent")"sent" else "unavailable"}")
            return
        }
        if(m.optString("type")=="native-extra-diagnostic"){
            if(BuildConfig.DEBUG)android.util.Log.i("HarmoExtras","catalog_failed")
            return
        }
        if(!enabled)return
        when(m.optString("type")){
            "native-extra-catalog" -> {
                if(BuildConfig.DEBUG)android.util.Log.i("HarmoExtras","catalog chapters=${m.optJSONArray("chapters")?.length()?:0} tracks=${m.optJSONArray("tracks")?.length()?:0}")
                val cs=m.optJSONArray("chapters");chapters=(0 until minOf(cs?.length()?:0,500)).mapNotNull {i->
                    cs?.optJSONObject(i)?.let {c->val p=c.optDouble("position",Double.NaN);if(p.isFinite()&&p in 0.0..604800.0)Chapter(c.optString("title").take(200),p) else null}}
                val ts=m.optJSONArray("tracks");tracks=(0 until minOf(ts?.length()?:0,100)).mapNotNull {i->ts?.optJSONObject(i)?.let {t->val n=t.optInt("index",-1);if(n in 0..99)n to t.optString("label").take(200) else null}}
            }
            "native-extra-cue" -> text=m.optString("text").take(4000)
            "native-extra-status" -> {selected=m.optInt("selected",-1);status=when(m.optString("status")){"Subtitles on"->"Subtitles on";"Subtitles off"->"Subtitles off";else->"Subtitles unavailable. Try another track."};if(selected<0 && status!="Subtitles off")android.widget.Toast.makeText(app,status,android.widget.Toast.LENGTH_SHORT).show()}
        }
    }
    fun chapters(context:Context):AlertDialog {
        val list=chapters.toList()
        return AlertDialog.Builder(context).setTitle("Chapters")
            .apply {if(list.isEmpty())setMessage("No chapters available for this video.") else setItems(list.map {"${(it.position/60).toInt()}:${(it.position.toInt()%60).toString().padStart(2,'0')}  ${it.title}"}.toTypedArray()){_,i->if(enabled)service.seekTo((list[i].position*1000).toLong())}}
            .setNegativeButton("Close",null).show()
    }
    fun subtitles(context:Context):AlertDialog {
        val list=tracks.toList()
        return AlertDialog.Builder(context).setTitle("Subtitles")
            .apply {if(list.isEmpty())setMessage("No subtitle tracks available for this video.") else setSingleChoiceItems((listOf("Off")+list.map {it.second}).toTypedArray(),if(selected<0)0 else list.indexOfFirst {it.first==selected}+1){d,i->
                if(enabled){selected=if(i==0)-1 else list[i-1].first;text="";status=if(i==0)"Subtitles off" else "Loading subtitles…";service.request?.let {app.hdr.nativeExtrasCommand(it,"caption",JSONObject().put("index",selected))}}
                d.dismiss()
            }}.setNegativeButton("Close",null).show()
    }
    fun stop(){service.request?.let {app.hdr.nativeExtrasCommand(it,"stop",JSONObject().put("position",service.player.currentPosition/1000.0).put("revision",revision))};text=""}
    companion object {
        /** View-owned polling follows inline/fullscreen/PiP attachment without changing player ownership. */
        fun attach(view:PlayerView,app:HarmoApplication,chooseQuality:(()->Unit)?=null,chooseSpeed:(()->Unit)?=null){
            var last:String?=null
            var dialog:AlertDialog?=null
            val time=view.findViewById<LinearLayout>(androidx.media3.ui.R.id.exo_time)
            val bottom=view.findViewById<FrameLayout>(androidx.media3.ui.R.id.exo_bottom_bar)
            val basic=view.findViewById<LinearLayout>(androidx.media3.ui.R.id.exo_basic_controls)
            view.findViewById<View>(androidx.media3.ui.R.id.exo_settings)?.visibility=View.GONE
            val row=LinearLayout(view.context).apply {orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;visibility=View.GONE}
            fun control(label:String,description:String,open:(()->Unit)?)=TextView(view.context).apply {
                text=label;textSize=13f;setTextColor(Color.WHITE);gravity=Gravity.CENTER;contentDescription=description
                val dp=view.resources.displayMetrics.density
                minWidth=(48*dp).toInt();minHeight=(40*dp).toInt();setPadding((6*dp).toInt(),0,(6*dp).toInt(),0)
                visibility=if(open==null) View.GONE else View.VISIBLE;isClickable=true;isFocusable=true
                setSingleLine()
                setOnClickListener {
                    val service=app.nativePlaybackService
                    if(service!=null && view.player===service.player && view.useController) open?.invoke()
                }
            }
            val quality=control("Quality ▾","Video quality",chooseQuality)
            val speed=control("1× ▾","Playback speed",chooseSpeed)
            fun openExtra(open:(NativeExtras)->AlertDialog) {
                app.nativePlaybackService?.extras?.takeIf { it.enabled }?.let {
                    dialog?.dismiss()
                    dialog=open(it)
                }
            }
            val chapters=control("☷ ▾","Choose chapter"){openExtra { it.chapters(view.context) }}
            val subtitles=control("CC ▾","Choose subtitles"){openExtra { it.subtitles(view.context) }}
            listOf(quality,speed,chapters,subtitles).forEach { row.addView(it) }
            // Reserve Media3's time display and fullscreen button, even on the cover screen.
            val strip=HorizontalScrollView(view.context).apply {
                isHorizontalScrollBarEnabled=false
                addView(row)
            }
            if(bottom!=null && time!=null && basic!=null) {
                val params=FrameLayout.LayoutParams(0,FrameLayout.LayoutParams.MATCH_PARENT,Gravity.LEFT or Gravity.CENTER_VERTICAL)
                bottom.addView(strip,params)
                val fit=View.OnLayoutChangeListener { _,_,_,_,_,_,_,_,_ ->
                    val left=time.right
                    val width=(basic.left-left).coerceAtLeast(0)
                    if(params.leftMargin!=left || params.width!=width) {
                        params.leftMargin=left
                        params.width=width
                        strip.layoutParams=params
                    }
                }
                listOf(bottom,time,basic).forEach { it.addOnLayoutChangeListener(fit) }
            }

            val update=object:Runnable {override fun run(){
                if(!view.isAttachedToWindow)return
                val s=app.nativePlaybackService
                val show=s!=null && view.player===s.player && view.useController
                val extrasVisible=show && s?.extras?.enabled==true
                chapters.visibility=if(extrasVisible) View.VISIBLE else View.GONE
                subtitles.visibility=chapters.visibility
                if(show && s!=null) {
                    val qualityText=if(s.selectedHeight>0) "${s.selectedHeight}p ▾" else "Quality ▾"
                    val rate=s.player.playbackParameters.speed.toString().removeSuffix(".0")
                    val speedText="$rate× ▾"
                    if(quality.text!=qualityText) { quality.text=qualityText; quality.contentDescription="Video quality, $qualityText" }
                    if(speed.text!=speedText) speed.text=speedText
                    speed.contentDescription="Playback speed, $rate times"
                    quality.isEnabled=s.streams.isNotEmpty()
                }
                row.visibility=if(show)View.VISIBLE else View.GONE
                val label=if(view.width/view.resources.displayMetrics.density>=480)"Chapters ▾" else "☷ ▾"
                if(chapters.text.toString()!=label)chapters.text=label
                if(!extrasVisible){dialog?.dismiss();dialog=null}
                val text=if(s!=null && view.player===s.player && s.extras.enabled)s.extras.text else ""
                if(last!=text){last=text;view.subtitleView?.setCues(if(text.isEmpty())emptyList() else listOf(Cue.Builder().setText(text).build()))}
                view.postDelayed(this,200)
            }}
            view.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v:View){last=null;view.post(update)}
                override fun onViewDetachedFromWindow(v:View){view.removeCallbacks(update);dialog?.dismiss();dialog=null;view.subtitleView?.setCues(emptyList())}
            })
            if(view.isAttachedToWindow)view.post(update)
        }
    }
}
