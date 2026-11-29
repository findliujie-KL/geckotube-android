// HTG feed-first navigation: keep this document alive; watch in another internal session.
(() => {
  if (!['https://m.youtube.com','https://www.youtube.com'].includes(location.origin) || window.top!==window) return;
  let enabled=false,mobileFeed=false,suppressMedia=false,port=null,pending=null;
  function browsing(){
    const u=new URL(location.href),p=u.pathname;
    if(mobileFeed && u.origin!=='https://m.youtube.com')return false;
    return !u.searchParams.has('v') && (p==='/' || p==='/results' || p==='/playlist' || p.startsWith('/feed/') || p.startsWith('/@') || p.startsWith('/channel/'));
  }
  function finish(accepted){
    const request=pending;if(!request)return;
    pending=null;clearTimeout(request.timer);
    // A response from an old page must never navigate a new page or alter its media.
    if(location.href!==request.from)return;
    if(!accepted){
      if(request.retainHome){try{port?.postMessage({type:'feed-open-failed',from:request.from});}catch{}return;}
      location.assign(request.url);return;
    }
    // Stop feed previews only after the watch session has been accepted.
    document.querySelectorAll('video,audio').forEach(v=>v.pause());
  }
  window.addEventListener('pointerdown',e=>{
    if(!e.isTrusted || !mobileFeed || !enabled || suppressMedia || !browsing())return;
    const anchor=e.target?.closest?.('a[href*="/watch?"]');
    if(anchor){
      const region=globalThis.GeckoTubePoster?.describe(anchor);
      if(region)try{port?.postMessage({type:'prepare-poster',from:location.href,url:anchor.href,region});}catch{}
    }
  },true);
  // Window capture precedes YouTube's document/target SPA handlers, without changing history.
  window.addEventListener('click',e=>{
    if(!enabled || !port || pending || e.isTrusted!==true || e.defaultPrevented || e.button!==0 ||
       e.ctrlKey || e.metaKey || e.shiftKey || e.altKey || document.hidden || document.fullscreenElement || !browsing())return;
    const a=e.target?.closest?.('a[href]');
    if(!a || a.hasAttribute('download') || (a.target && a.target!=='_self'))return;
    let u;try{u=new URL(a.href,location.href);}catch{return;}
    if(u.origin!==location.origin || u.pathname!=='/watch' || u.hash || !/^[\w-]{11}$/.test(u.searchParams.get('v')||''))return;
    const token=String(Date.now())+'-'+String(Math.random()),from=location.href;
    const request={token,from,url:u.href,retainHome:mobileFeed,timer:null};pending=request;
    const region=mobileFeed && !suppressMedia ? globalThis.GeckoTubePoster?.describe(a) : null;
    try{port.postMessage({type:'feed-video',from,url:u.href,token,region});}catch{pending=null;if(mobileFeed){e.preventDefault();e.stopImmediatePropagation();}return;}
    e.preventDefault();e.stopImmediatePropagation();
    request.timer=setTimeout(()=>{if(pending===request)finish(false);},2000);
  },true);
  window.addEventListener('play',e=>{if(suppressMedia && browsing() && typeof e.target?.pause==='function')e.target.pause();},true);
  globalThis.HarmoFeedNavigation={
    configure(m,p){enabled=m.retainFeed===true;mobileFeed=m.retainMobileFeed===true;suppressMedia=m.suppressFeedMedia===true;port=p;if(suppressMedia && browsing())document.querySelectorAll('video,audio').forEach(v=>v.pause());},
    result(m){if(pending?.token===m.token)finish(m.accepted===true);},
    disconnect(){enabled=false;suppressMedia=false;port=null;finish(false);},
  };
})();
