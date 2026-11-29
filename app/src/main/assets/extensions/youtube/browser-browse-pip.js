// Mobile watch-feed layout while its existing video is cloned into a separate system PiP window.
(() => {
  if(location.origin!=='https://m.youtube.com' || window.top!==window)return;
  let owner='',send=null,serial=0,observer=null,down=null,arm=null,guard=null;
  const marked=new Set(),unpinned=new Set();
  const id=()=>new URL(location.href).searchParams.get('v') || '';
  const video=()=>document.querySelector('#movie_player video') || document.querySelector('video');
  function clear(){
    restoreRate();owner='';down=null;arm=null;guard=null;serial++;observer?.disconnect();observer=null;
    document.documentElement?.removeAttribute('data-htg-browse-pip');
    marked.forEach(n=>n.removeAttribute('data-htg-pip-player'));marked.clear();
    unpinned.forEach(n=>n.removeAttribute('data-htg-pip-unpin'));unpinned.clear();
  }
  function layout(){
    if(!owner)return;
    if(owner!==id() || location.pathname!=='/watch'){send?.({type:'browse-pip-selection',id:owner,selectedId:id()});clear();return;}
    if(!document.getElementById('htg-browse-pip-style')){
      const style=document.createElement('style');style.id='htg-browse-pip-style';
      style.textContent=`html[data-htg-browse-pip] ytm-mobile-topbar-renderer,html[data-htg-browse-pip] ytm-app > #header-bar,html[data-htg-browse-pip] .mobile-topbar-header-background{display:none!important;visibility:hidden!important;height:0!important;min-height:0!important;pointer-events:none!important}html[data-htg-browse-pip] #player-container-id{top:0!important}html[data-htg-browse-pip] ytm-app#app{padding-top:0!important}html[data-htg-browse-pip] [data-htg-pip-player]{height:0!important;min-height:0!important;max-height:0!important;position:relative!important;top:auto!important;bottom:auto!important;overflow:hidden!important;visibility:hidden!important;pointer-events:none!important;margin-top:0!important;margin-bottom:0!important;padding-top:0!important;padding-bottom:0!important;aspect-ratio:auto!important;transform:none!important}html[data-htg-browse-pip] [data-htg-pip-unpin]{position:static!important;top:auto!important;bottom:auto!important;transform:none!important;z-index:auto!important}html[data-htg-browse-pip] ytm-watch,html[data-htg-browse-pip] ytm-watch-flexy{padding-top:0!important;margin-top:0!important}html[data-htg-browse-pip] #player-placeholder,html[data-htg-browse-pip] .player-placeholder,html[data-htg-browse-pip] .player-container-placeholder{height:0!important;min-height:0!important;padding:0!important;margin:0!important}`;
      (document.head||document.body)?.appendChild(style);
    }
    for(let n=video()?.parentElement;n&&n!==document.body;n=n.parentElement){
      if(n.matches('ytm-app,ytm-watch,ytm-watch-flexy'))break;
      const pos=getComputedStyle(n).position;
      if(n.matches('#player-container-id,#player,ytm-player,ytm-player-container,.player-container') ||
         (pos==='fixed'||pos==='sticky')&&!n.querySelector('ytm-item-section-renderer,ytm-slim-video-metadata-renderer')){
        n.setAttribute('data-htg-pip-player','');marked.add(n);
      }
    }
    document.querySelectorAll('ytm-feed-filter-chip-bar-renderer,ytm-chip-cloud-renderer,.chip-bar,.chip-bar-container,.filter-chip-bar-container,.related-chips-slot-wrapper').forEach(chips=>{
      for(let n=chips;n&&n!==document.body;n=n.parentElement){
        if(n.matches('ytm-app,ytm-watch,ytm-watch-flexy'))break;
        const pos=getComputedStyle(n).position;
        if(n===chips||pos==='fixed'||pos==='sticky'){n.setAttribute('data-htg-pip-unpin','');unpinned.add(n);}
      }
    });
    document.documentElement?.setAttribute('data-htg-browse-pip','');
  }
  const same=s=>!!s&&s.serial===serial&&s.id===id()&&s.v===video();
  function restoreRate(){
    const s=guard;if(!same(s)||Date.now()>s.until)return;
    if(Math.abs(s.v.playbackRate-s.rate)<0.00001)return;
    const e=document.getElementById('movie_player'),p=e?.wrappedJSObject||e;
    try{if(typeof p?.setPlaybackRate==='function')p.setPlaybackRate(s.rate);}catch{}
    // A site setter may throw or ignore a change during hold teardown.
    try{if(Math.abs(s.v.playbackRate-s.rate)>0.00001)s.v.playbackRate=s.rate;}catch{}
  }
  function protect(s,ms){
    if(!same(s))return;
    s.until=Date.now()+ms;guard=s;restoreRate();
    for(const delay of [0,120,360,680])if(delay<ms)setTimeout(()=>{if(guard===s)restoreRate();},delay);
    setTimeout(()=>{if(guard===s&&Date.now()>=s.until)guard=null;},ms+20);
  }
  function captureDown(e){
    if(e.isTrusted!==true)return;
    const v=video(),point=e.touches?.[0]||e;
    if(e.type==='touchstart'&&down?.down&&down.v===v&&Date.now()-down.at<100)return;
    guard=null;serial++;down=null;
    if(arm?.finished)arm=null;
    const r=v?.getBoundingClientRect?.();
    if(!v||!r||!(point.clientX>=r.left&&point.clientX<=r.right&&point.clientY>=r.top&&point.clientY<=r.bottom)||!Number.isFinite(v.playbackRate)||v.playbackRate<=0){arm=null;return;}
    // This capture listener runs before YouTube's target/document hold handlers.
    down={v,rate:v.playbackRate,id:id(),serial,at:Date.now(),down:true,token:null};
    if(arm){down.token=arm.token;arm.snapshot=down;}
  }
  for(const type of ['pointerdown','touchstart'])window.addEventListener(type,captureDown,true);
  for(const type of ['pointerup','pointercancel','touchend','touchcancel'])window.addEventListener(type,()=>{if(down)down.down=false;},true);
  window.addEventListener('keydown',e=>{if(e.isTrusted){guard=null;arm=null;down=null;serial++;}},true);
  window.addEventListener('ratechange',e=>{if(e.target===guard?.v)restoreRate();},true);
  function command(m){
    if(m.action==='leave'){clear();return;}
    if(m.id!==id())return;
    if(m.action==='drag-arm'){
      if(typeof m.token!=='string'||!m.token||m.token.length>100)return;
      guard=null;arm={token:m.token,snapshot:null,cancelled:false,finished:false};
      if(same(down)&&(down.down||down.token===null)&&Date.now()-down.at<1000){down.token=m.token;arm.snapshot=down;}
    }else if(m.action==='drag-cancel'){
      if(arm?.token!==m.token)return;
      arm.cancelled=true;protect(arm.snapshot,15000);
    }else if(m.action==='drag-finish'){
      const a=arm,s=a?.snapshot;
      if(!a||a.token!==m.token)return;
      a.finished=true;if(down)down.down=false;
      if(a.cancelled)protect(s,700);
      // Finish the native pointer stream before the clone request; no frame/draw admission gate.
      setTimeout(()=>{
        restoreRate();
        const ready=arm===a&&a.cancelled&&same(s)&&!s.v.paused&&!s.v.ended&&Math.abs(s.v.playbackRate-s.rate)<0.00001;
        send?.({type:'browse-pip-drag-ready',id:m.id,token:m.token,ready:!!ready});
      },60);
    }else if(m.action==='drag-abort'){
      if(arm?.token!==m.token)return;
      if(arm.cancelled)protect(arm.snapshot,400);
      if(down)down.down=false;arm=null;
    }else if(m.action==='enter'){
      owner=m.id;layout();
      if(!observer && document.documentElement){observer=new MutationObserver(layout);observer.observe(document.documentElement,{subtree:true,childList:true});}
    }
  }
  // Send cleanup before YouTube's SPA handlers, without preventing its selected-video navigation.
  window.addEventListener('click',e=>{
    if(!owner||!send||e.isTrusted!==true||e.defaultPrevented||e.button!==0||e.ctrlKey||e.metaKey||e.shiftKey||e.altKey)return;
    const a=e.target?.closest?.('a[href]');if(!a||a.hasAttribute('download')||(a.target&&a.target!=='_self'))return;
    let u;try{u=new URL(a.href,location.href);}catch{return;}
    if(u.protocol!=='https:'||!['m.youtube.com','www.youtube.com'].includes(u.hostname))return;
    const selected=u.searchParams.get('v') || u.pathname.match(/^\/(?:shorts|live)\/([\w-]{11})/)?.[1] || '';
    if(!/^[\w-]{11}$/.test(selected)||selected===owner)return;
    send({type:'browse-pip-selection',id:owner,selectedId:selected});clear();
  },true);
  function disconnect(){clear();}
  window.addEventListener('pagehide',disconnect,true);
  globalThis.HarmoBrowsePip={command,layout,setSender(fn){send=fn;},disconnect(){disconnect();send=null;},get active(){return !!owner&&owner===id();}};
})();
