// Shared browser video presentation for legacy floating view and non-clone system PiP.
(() => {
  if (!['https://m.youtube.com','https://www.youtube.com'].includes(location.origin) || window.top!==window) return;
  let owner='',cloneOwner='',resumeOnAttach=false,normalWidth=0;
  const page=window.wrappedJSObject || window;
  const windowDescriptors=new Map();let outer=null,restoreTimer=null;
  function restoreWindow(){
    if(restoreTimer!==null)clearTimeout(restoreTimer);restoreTimer=null;
    for(const [key,descriptor] of windowDescriptors){try{if(descriptor)Object.defineProperty(page,key,descriptor);else delete page[key];}catch{}}
    windowDescriptors.clear();outer=null;
  }
  function windowMetrics(m){
    if(restoreTimer!==null)clearTimeout(restoreTimer);restoreTimer=null;
    const ratio=Number(window.devicePixelRatio)||1;
    const w=Number(m.windowWidthPx)/ratio,h=Number(m.windowHeightPx)/ratio;
    const width=Number.isFinite(w) && w>0?w:(outer?.width || Number(page.outerWidth));
    const height=Number.isFinite(h) && h>0?h:(outer?.height || Number(page.outerHeight));
    if(!(width>0 && height>0))return;
    const changed=!outer || outer.width!==width || outer.height!==height;
    outer={width,height};
    if(!windowDescriptors.size){
      try{
        for(const key of ['outerWidth','outerHeight'])windowDescriptors.set(key,Object.getOwnPropertyDescriptor(page,key));
        const getter=fn=>typeof exportFunction==='function'?exportFunction(fn,page):fn;
        Object.defineProperties(page,{
          outerWidth:{configurable:true,get:getter(()=>outer.width)},
          outerHeight:{configurable:true,get:getter(()=>outer.height)},
        });
      }catch{restoreWindow();return;}
    }
    // The outer browser window is full size; only this view's inner viewport is small.
    if(changed){try{page.dispatchEvent(new page.Event('resize'));}catch{}}
  }
  const id=()=>new URL(location.href).searchParams.get('v') || location.pathname.match(/^\/live\/([\w-]{11})/)?.[1] || '';
  const video=()=>document.querySelector('#movie_player video') || document.querySelector('video');
  function control(method,...args){
    const element=document.getElementById('movie_player');
    const p=element?.wrappedJSObject || element;
    try{if(typeof p?.[method]!=='function')return false;p[method](...args);return true;}catch{return false;}
  }
  function clear(transition=false){owner='';resumeOnAttach=false;if(cloneOwner){}else if(transition){if(restoreTimer!==null)clearTimeout(restoreTimer);restoreTimer=setTimeout(restoreWindow,1500);}else restoreWindow();document.documentElement?.classList.remove('harmotube-miniplayer');document.querySelectorAll('.harmotube-mini-ancestor').forEach(e=>e.classList.remove('harmotube-mini-ancestor'));}
  function command(m){
    if(m.id!==id())return;
    const v=video();
    if(m.action==='expanded'){
      if(owner)return;
      // Gecko's display has moved back to its normal viewport. Recompute site-owned sizes.
      const fit=()=>{
        if(owner || m.id!==id())return;
        // Do not restore outer metrics or fit against a stale compact Gecko viewport.
        if(window.innerWidth<Math.min(normalWidth,outer?.width || normalWidth)*0.8)return;
        restoreWindow();
        try{page.dispatchEvent(new page.Event('resize'));}catch{}
        const element=document.getElementById('movie_player');
        const p=element?.wrappedJSObject || element;
        const host=element?.parentElement;
        const width=Math.max(host?.getBoundingClientRect().width || 0,window.innerWidth);
        const ratio=v?.videoWidth>0 && v?.videoHeight>0?v.videoWidth/v.videoHeight:16/9;
        if(width>0 && typeof p?.setSize==='function')try{p.setSize(width,width/ratio);}catch{}
      };
      // The first callback can precede Gecko's viewport update; the bounded second pass handles it.
      fit();setTimeout(fit,250);setTimeout(fit,700);
      return;
    }
    if(m.action==='enter'){
      if(!v || location.pathname.startsWith('/shorts/'))return;
      if(owner!==m.id)normalWidth=window.innerWidth;
      windowMetrics(m);
      if(owner!==m.id)resumeOnAttach=(m.resume===true || !v.paused) && !v.ended;
      globalThis.HarmoBrowserBackground?.transfer();
      owner=m.id;document.documentElement?.classList.add('harmotube-miniplayer');
      for(let e=document.getElementById('movie_player')?.parentElement;e && e!==document.documentElement;e=e.parentElement)e.classList.add('harmotube-mini-ancestor');
    }else if(m.action==='leave'){globalThis.HarmoBrowserBackground?.transfer();clear(true);}
    else if(m.action==='close'){if(!control('pauseVideo'))v?.pause();clear();}
    else if(owner===m.id && v){
      if(m.action==='window-metrics')windowMetrics(m);
      if(m.action==='attached'){
        const resume=resumeOnAttach;resumeOnAttach=false;
        if(resume && v.paused)control('playVideo');
      }
      if(m.action==='cancel-resume')resumeOnAttach=false;
      if(m.action==='toggle'){resumeOnAttach=false;control(v.paused?'playVideo':'pauseVideo');}
      if(m.action==='seek' && Number.isFinite(m.position) && Number.isFinite(v.duration) && v.duration>0){resumeOnAttach=false;const paused=v.paused;control('seekTo',Math.min(v.duration,Math.max(0,m.position)),true);if(paused)control('pauseVideo');}
    }
  }
  function updateWindow(m){
    const next=typeof m.clonePipVideoId==='string' && m.clonePipVideoId===id()?m.clonePipVideoId:'';
    const leaving=!!cloneOwner && !next;
    cloneOwner=next;
    if(owner || cloneOwner)windowMetrics(m);
    else if(leaving){
      // Keep normal outer bounds during the existing display-return transition only.
      if(restoreTimer!==null)clearTimeout(restoreTimer);
      restoreTimer=setTimeout(restoreWindow,1500);
    }
  }
  function disconnect(){cloneOwner='';restoreWindow();}
  window.addEventListener?.('pagehide',disconnect,true);
  function status(){
    if(cloneOwner && cloneOwner!==id()){cloneOwner='';if(!owner)restoreWindow();}
    if(owner && owner!==id()){clear();return null;}
    const v=video();if(!owner || !v)return null;
    return {type:'mini-state',id:owner,paused:v.paused,ended:v.ended,position:Number(v.currentTime)||0,
      duration:Number.isFinite(v.duration)?v.duration:0,width:v.videoWidth||0,height:v.videoHeight||0};
  }
  globalThis.HarmoBrowserPresentation={command,status,disconnect,updateWindow,get occupied(){return !!owner;},get active(){return !!owner && owner===id();}};
})();
