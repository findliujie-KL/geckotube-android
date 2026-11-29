// Keep playback in YouTube's existing player. No copied video, credentials or media URLs cross the bridge.
export const INSTALL_BROWSER_MINIPLAYER: string = `(() => {
  if (location.origin!=='https://www.youtube.com' || window.__foldMini) return;
  const app=()=>document.querySelector('ytd-app');
  const active=()=>app()?.miniplayerIsActive===true ||
    document.getElementById('movie_player')?.classList.contains('ytp-player-minimized')===true;
  const eligible=()=>{
    const p=document.getElementById('movie_player'), r=p?.getPlayerResponse?.(), d=p?.getVideoData?.() || {};
    const id=new URL(location.href).searchParams.get('v');
    const v=document.querySelector('video.html5-main-video'), flex=document.querySelector('ytd-watch-flexy');
    return !window.__foldNative && !active() && location.pathname==='/watch' && id && r?.videoDetails?.videoId===id &&
      [1,3].includes(p?.getPlayerState?.()) && v && !v.paused && !v.ended && !p.classList.contains('ad-showing') &&
      ![d.isMfk,d.is_mfk,d.isMadeForKids,d.is_made_for_kids,r.videoDetails.isMfk,r.videoDetails.is_mfk,r.videoDetails.isMadeForKids,flex?.isMfk,flex?.isMfk_]
        .some(x=>x===true || x===1 || x==='1') && !flex?.hasAttribute('is-mfk') && !flex?.hasAttribute('is-mfk_');
  };
  const destination=value=>{
    try { const u=new URL(value,location.href);
      return u.origin===location.origin && u.pathname!=='/watch' && !u.pathname.startsWith('/shorts') &&
        !['logout','signin','account','paid_memberships','premium','redirect'].includes(u.pathname.split('/')[1]) && !u.hash ? u : null;
    } catch (_) { return null; }
  };
  let sequence=0, task={token:0,status:'unavailable'}, dispatching=false, transition=0;
  const cancel=()=>{sequence++;task={token:sequence,status:'cancelled'};};
  const valid=token=>token===sequence && !window.__foldNative;
  const endpointAllowed=ep=>!!(ep?.browseEndpoint || ep?.searchEndpoint) && typeof ep.commandMetadata?.webCommandMetadata?.url==='string' && !!destination(ep.commandMetadata.webCommandMetadata.url);
  const route=ep=>{
    dispatching=true;
    try { app().fire('yt-navigate',{endpoint:ep}); } finally { dispatching=false; }
  };
  const start=(value,kind='navigate',known)=>{
    cancel();
    if (window.__foldNative || typeof app()?.fire!=='function' || !eligible() && !active() || kind==='back' && active()) {
      return {token:0,status:'unavailable'};
    }
    const target=kind==='back' ? null : destination(value);
    if (kind!=='back' && !target) return {token:0,status:'unavailable'};
    const token=++sequence; task={token,status:'pending'};
    (async()=>{
      let ep=known;
      const p=document.getElementById('movie_player');
      try {
        if (target && !ep) {
          const abort=new AbortController(), timer=setTimeout(()=>abort.abort(),1800);
          try {
            const response=await fetch('/youtubei/v1/navigation/resolve_url?prettyPrint=false',{method:'POST',credentials:'same-origin',
              headers:{'Content-Type':'application/json'},signal:abort.signal,
              body:JSON.stringify({context:window.ytcfg?.get?.('INNERTUBE_CONTEXT'),url:target.href})});
            if (!response.ok) throw Error('navigation-unavailable');
            ep=(await response.json()).endpoint;
          } finally { clearTimeout(timer); }
          if (!endpointAllowed(ep)) throw Error('navigation-unavailable');
        }
        if (!valid(token)) return;
        if (!active()) {
          if (!eligible()) throw Error('playback-changed');
          transition=token; dispatching=true;
          try { app().fire('yt-action',{actionName:'yt-activate-miniplayer-from-watch-action',args:null,optionalAction:false,returnValue:[undefined]}); }
          finally { dispatching=false; }
          for (let i=0;i<20 && (!active() || app()?.hasPendingNavigation);i++) {
            if (!valid(token)) return;
            await new Promise(r=>setTimeout(r,100));
          }
        }
        if (!valid(token)) return;
        if (!active() || p!==document.getElementById('movie_player')) throw Error('miniplayer-unavailable');
        if (ep && target.pathname+target.search!==location.pathname+location.search) route(ep);
        if (valid(token)) task={token,status:'handled'};
      } catch (_) {
        if (valid(token)) task={token,status:'unavailable'};
      } finally { if (transition===token) transition=0; }
    })();
    return task;
  };
  window.__foldMini={active,eligible,destination,start,cancel,state:()=>task};
  document.addEventListener('click',e=>{
    if (dispatching || e.defaultPrevented || e.button!==0 || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey) return;
    const a=e.target.closest?.('a[href]');
    if (!a || a.target && a.target!=='_self' || a.hasAttribute('download')) return;
    const selected=new URL(a.href,location.href);
    if (!window.__foldNative && active() && selected.origin===location.origin && selected.pathname==='/watch' &&
        selected.searchParams.get('v') && selected.searchParams.get('v')!==document.getElementById('movie_player')?.getPlayerResponse?.()?.videoDetails?.videoId) {
      cancel(); e.preventDefault(); e.stopImmediatePropagation();
      // A new watch page keeps FoldTube's HDR/restricted-video routing observable.
      location.assign(selected.href); return;
    }
    const target=destination(a.href);
    if (!target) { cancel(); return; }
    if (!eligible() && !active() || window.__foldNative) return;
    e.preventDefault(); e.stopImmediatePropagation();
    const job=start(target.href);
    const fallback=()=>{
      const state=window.__foldMini.state();
      if (state.token!==job.token || state.status==='handled' || state.status==='cancelled' || window.__foldNative) return;
      if (state.status==='pending') { setTimeout(fallback,100); return; }
      location.assign(target.href);
    };
    setTimeout(fallback,100);
  },true);
  document.addEventListener('yt-navigate',e=>{
    if (dispatching || transition || e.defaultPrevented || window.__foldNative) return;
    const ep=e.detail?.endpoint;
    if (!endpointAllowed(ep) || !eligible()) return;
    e.preventDefault();e.stopImmediatePropagation();
    const job=start(ep.commandMetadata.webCommandMetadata.url,'navigate',ep);
    const fallback=()=>{
      if (task.token!==job.token || task.status==='handled' || task.status==='cancelled' || window.__foldNative) return;
      if (task.status==='pending') { setTimeout(fallback,100); return; }
      route(ep);
    };
    setTimeout(fallback,100);
  },true);
})()`;

export function browserMiniplayerScript(action: string, url: string = ''): string {
  return `(() => {
    if (!window.__foldMini || window.__foldNative) return JSON.stringify({token:0,status:'unavailable'});
    return JSON.stringify(${action === 'state' ? 'window.__foldMini.state()' :
      `window.__foldMini.start(${JSON.stringify(url)},${JSON.stringify(action)})`});
  })()`;
}
