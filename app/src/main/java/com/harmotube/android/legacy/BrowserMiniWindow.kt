package com.harmotube.android.legacy

import com.harmotube.android.*

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.*
import android.widget.*
import kotlin.math.abs

/** Touch-only presentation; session ownership and pause intent remain in BrowserMiniPlayer. */
class BrowserMiniWindow(
    context:Context,private val host:FrameLayout,engine:View,
    private val onExpand:()->Unit,private val onToggle:()->Unit,private val onClose:()->Unit,
    private val onDock:()->Unit,private val onRestore:()->Unit,
):FrameLayout(context) {
    private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    private var systemPip=false
    private var savedX=0f;private var savedY=0f
    private var savedHostArea=0L
    private var restorePending=false
    val allowsPip get()=docking==0 && !externalHidden
    private var aspect=16.0/9
    private var wanted=dp(208)
    private var placed=false
    private var docking=0
    private var externalHidden=false
    private var dragged=false
    private var pinched=false
    private var downX=0f;private var downY=0f;private var originX=0f;private var originY=0f
    private var touchTarget:View?=null
    private var velocity:VelocityTracker?=null
    private val play=control("Ⅱ","Pause miniplayer",onToggle)
    private val close=control("×","Close miniplayer",onClose)
    private val progress=ProgressBar(context,null,android.R.attr.progressBarStyleHorizontal).apply {
        max=1000;progressTintList=android.content.res.ColorStateList.valueOf(Color.rgb(255,30,40))
        progressBackgroundTintList=android.content.res.ColorStateList.valueOf(Color.argb(100,255,255,255));importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val handle=control("‹","Show miniplayer"){restore()}
    private val gesture=GestureDetector(context,object:GestureDetector.SimpleOnGestureListener(){
        override fun onDown(e:MotionEvent)=true
        override fun onSingleTapConfirmed(e:MotionEvent):Boolean {if(!dragged && !pinched)touchTarget?.performClick();return true}
        override fun onDoubleTap(e:MotionEvent):Boolean {if(!dragged){val max=dimensions(dp(400)).width;resize(if(width<max-dp(16))max else dp(160),true)};return true}
    })
    private val scale=ScaleGestureDetector(context,object:ScaleGestureDetector.SimpleOnScaleGestureListener(){
        override fun onScaleBegin(detector:ScaleGestureDetector):Boolean {pinched=true;return true}
        override fun onScale(detector:ScaleGestureDetector):Boolean {resize((wanted*detector.scaleFactor).toInt(),true);return true}
    })
    private val hostLayout=OnLayoutChangeListener {_,_,_,_,_,_,_,_,_ ->if(systemPip){fillPip()}else if(restorePending){restorePosition()}else if(placed){resize(wanted,false);clamp();positionHandle()}}
    init {
        setBackgroundColor(Color.BLACK);clipToOutline=true;elevation=dp(12).toFloat()
        background=GradientDrawable().apply {setColor(Color.BLACK);cornerRadius=dp(10).toFloat();setStroke(dp(1),Color.rgb(62,62,70))}
        addView(engine,LayoutParams(-1,-1))
        val touch=View(context).apply {
            contentDescription="Video: tap to expand, double-tap or pinch to resize, drag to move"
            isFocusable=true;isClickable=true;setOnClickListener {onExpand()}
        }
        touchTarget=touch
        val resizeAction=View.generateViewId();val hideAction=View.generateViewId()
        touch.accessibilityDelegate=object:AccessibilityDelegate(){
            override fun onInitializeAccessibilityNodeInfo(host:View,info:android.view.accessibility.AccessibilityNodeInfo){
                super.onInitializeAccessibilityNodeInfo(host,info)
                info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(resizeAction,"Resize miniplayer"))
                info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(hideAction,"Hide miniplayer at edge"))
            }
            override fun performAccessibilityAction(host:View,action:Int,args:android.os.Bundle?):Boolean=when(action){
                resizeAction->{resize(if(width<dimensions(dp(400)).width-dp(16))dp(400) else dp(160),true);true}
                hideAction->{dock(if(x+width/2<this@BrowserMiniWindow.host.width/2)-1 else 1);true}
                else->super.performAccessibilityAction(host,action,args)
            }
        }
        touch.setOnTouchListener {_,e ->
            scale.onTouchEvent(e);gesture.onTouchEvent(e)
            when(e.actionMasked){
                MotionEvent.ACTION_DOWN->{dragged=false;pinched=false;downX=e.rawX;downY=e.rawY;originX=x;originY=y;velocity?.recycle();velocity=VelocityTracker.obtain();velocity?.addMovement(e)}
                MotionEvent.ACTION_MOVE->{
                    velocity?.addMovement(e)
                    if(e.pointerCount==1 && !pinched){
                        val dx=e.rawX-downX;val dy=e.rawY-downY
                        if(abs(dx)>dp(8) || abs(dy)>dp(8))dragged=true
                        if(dragged){x=(originX+dx).coerceIn((-width+dp(40)).toFloat(),(host.width-dp(40)).coerceAtLeast(0).toFloat());y=(originY+dy).coerceIn(0f,(host.height-height).coerceAtLeast(0).toFloat())}
                    }
                }
                MotionEvent.ACTION_UP->{
                    velocity?.addMovement(e);velocity?.computeCurrentVelocity(1000)
                    if(dragged && !pinched){
                        val side=MiniWindowPolicy.dock(x,width,host.width,velocity?.xVelocity ?: 0f,dp(900).toFloat())
                        if(side!=0)dock(side) else {clamp();x=if(x+width/2<host.width/2)dp(8).toFloat() else (host.width-width-dp(8)).coerceAtLeast(0).toFloat()}
                    }
                    velocity?.recycle();velocity=null
                }
                MotionEvent.ACTION_CANCEL->{velocity?.recycle();velocity=null;clamp()}
            }
            true
        }
        addView(touch,LayoutParams(-1,-1))
        addView(play,LayoutParams(dp(48),dp(48),Gravity.TOP or Gravity.LEFT))
        addView(close,LayoutParams(dp(48),dp(48),Gravity.TOP or Gravity.RIGHT))
        addView(progress,LayoutParams(-1,dp(3),Gravity.BOTTOM))
        host.addView(this,LayoutParams(dp(208),dp(117)))
        host.addView(handle,LayoutParams(dp(48),dp(64)));handle.visibility=GONE
        host.addOnLayoutChangeListener(hostLayout)
        post {if(systemPip){fillPip()}else if(!placed){resize(wanted,false);x=(host.width-width-dp(8)).coerceAtLeast(0).toFloat();y=(host.height-height-dp(8)).coerceAtLeast(0).toFloat();placed=true}}
        var hx=0f
        handle.setOnTouchListener {_,e ->when(e.actionMasked){
            MotionEvent.ACTION_DOWN->{hx=e.rawX;true}
            MotionEvent.ACTION_MOVE->{if(abs(e.rawX-hx)>dp(24))restore();true}
            MotionEvent.ACTION_UP->{if(docking!=0)handle.performClick();true}
            else->true
        }}
    }
    private fun control(icon:String,label:String,action:()->Unit)=Button(context).apply {
        text=icon;contentDescription=label;textSize=22f;setTextColor(Color.WHITE)
        minWidth=0;minimumWidth=0;minHeight=0;minimumHeight=0;setPadding(0,0,0,0)
        background=android.graphics.drawable.InsetDrawable(GradientDrawable().apply {setColor(Color.argb(145,20,20,24));cornerRadius=dp(24).toFloat()},dp(5))
        setOnClickListener {action()}
    }
    private fun dimensions(request:Int)=MiniWindowPolicy.size(request,host.width,host.height,dp(8),dp(160),dp(400),aspect)
    private fun resize(request:Int,center:Boolean){
        if(systemPip){fillPip();return}
        if(host.width<=0 || host.height<=0)return
        val size=dimensions(request);val cx=x+width/2f;val cy=y+height/2f
        wanted=size.width
        if(layoutParams.width!=size.width || layoutParams.height!=size.height){layoutParams=layoutParams.apply {width=size.width;height=size.height}}
        if(center){x=cx-size.width/2f;y=cy-size.height/2f};clamp(size.width,size.height)
    }
    private fun clamp(w:Int=layoutParams.width,h:Int=layoutParams.height){x=x.coerceIn(0f,(host.width-w).coerceAtLeast(0).toFloat());y=y.coerceIn(0f,(host.height-h).coerceAtLeast(0).toFloat())}
    private fun dock(side:Int){docking=side;onDock();visibility=INVISIBLE;keepScreenOn=false;handle.text=if(side<0)"›" else "‹";positionHandle();handle.visibility=if(externalHidden)INVISIBLE else VISIBLE}
    private fun positionHandle(){handle.x=if(docking<0)0f else (host.width-dp(48)).coerceAtLeast(0).toFloat();handle.y=y.coerceIn(0f,(host.height-dp(64)).coerceAtLeast(0).toFloat())}
    private fun restore(){if(docking==0)return;val side=docking;docking=0;handle.visibility=GONE;visibility=if(externalHidden)INVISIBLE else VISIBLE;x=if(side<0)dp(8).toFloat() else (host.width-layoutParams.width-dp(8)).coerceAtLeast(0).toFloat();clamp();post {onRestore()}}
    fun update(paused:Boolean,fraction:Int,videoWidth:Int,videoHeight:Int){
        play.text=if(paused)"▶" else "Ⅱ";play.contentDescription=if(paused)"Play miniplayer" else "Pause miniplayer"
        progress.progress=fraction;keepScreenOn=!paused && docking==0 && !externalHidden
        if(videoWidth>0 && videoHeight>0){val next=videoWidth.toDouble()/videoHeight;if(abs(next-aspect)>0.001){aspect=next;resize(wanted,false)}}
    }
    private fun fillPip(){
        x=0f;y=0f
        if(layoutParams.width!=LayoutParams.MATCH_PARENT || layoutParams.height!=LayoutParams.MATCH_PARENT)layoutParams=layoutParams.apply {width=LayoutParams.MATCH_PARENT;height=LayoutParams.MATCH_PARENT}
    }
    private fun restorePosition(){
        // The exit callback can arrive while the host still has PiP dimensions.
        if(host.width.toLong()*host.height<savedHostArea*0.7)return
        restorePending=false;resize(wanted,false);x=savedX;y=savedY;clamp();positionHandle()
    }
    fun systemPip(on:Boolean){
        if(systemPip==on)return
        if(on){savedX=x;savedY=y;savedHostArea=host.width.toLong()*host.height;restorePending=false}
        systemPip=on
        play.visibility=if(on)GONE else VISIBLE;close.visibility=if(on)GONE else VISIBLE
        progress.visibility=if(on)GONE else VISIBLE;touchTarget?.visibility=if(on)GONE else VISIBLE
        handle.visibility=GONE
        if(on){visibility=VISIBLE;fillPip()}else {restorePending=true;restorePosition();hideWindow(externalHidden)}
    }
    fun hideWindow(hide:Boolean){externalHidden=hide;visibility=if(hide || docking!=0)INVISIBLE else VISIBLE;handle.visibility=if(docking==0)GONE else if(hide)INVISIBLE else VISIBLE}
    fun dispose(){host.removeOnLayoutChangeListener(hostLayout);velocity?.recycle();velocity=null;keepScreenOn=false;host.removeView(handle);host.removeView(this)}
}
