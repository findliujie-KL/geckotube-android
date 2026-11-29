// Keep the watch document alive when opening a channel in the retained browsing session.
(() => {
  if(location.origin!=='https://m.youtube.com' || window.top!==window)return;
  let enabled=false,port=null,pending=null;
  const video=()=>{const u=new URL(location.href);return u.pathname==='/watch' && /^[\w-]{11}$/.test(u.searchParams.get('v')||'')?u.searchParams.get('v'):'';};
  function finish(accepted){
    const request=pending;if(!request)return;
    pending=null;clearTimeout(request.timer);
    if(!accepted && location.href===request.from){try{port?.postMessage({type:'channel-open-failed',from:request.from});}catch{}}
    // Never navigate or pause this source, including rejection, timeout and disconnect.
  }
  window.addEventListener('click',e=>{
    if(!enabled || !port || e.isTrusted!==true || e.defaultPrevented || e.button!==0 || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey || document.hidden || document.fullscreenElement)return;
    const id=video();if(!id)return;
    const a=e.target?.closest?.('a[href]');if(!a || a.hasAttribute('download') || (a.target && a.target!=='_self'))return;
    let u;try{u=new URL(a.href,location.href);}catch{return;}
    if(u.origin!==location.origin || u.username || u.password || u.hash || u.searchParams.has('v') || !/^\/(?:@[^/]+|channel\/[^/]+)(?:\/(?:featured|videos|shorts|streams|playlists|community|about))?\/?$/.test(u.pathname))return;
    e.preventDefault();e.stopImmediatePropagation();
    if(pending)return;
    const request={from:location.href,token:String(Date.now())+'-'+String(Math.random()),timer:null};pending=request;
    try{port.postMessage({type:'channel-open',id,from:request.from,url:u.href,token:request.token});}catch{finish(false);return;}
    request.timer=setTimeout(()=>{if(pending===request)finish(false);},2000);
  },true);
  globalThis.HarmoChannelNavigation={
    configure(m,p){enabled=m.channelBrowse===true;port=p;},
    result(m){if(pending?.token===m.token)finish(m.accepted===true);},
    disconnect(){enabled=false;port=null;finish(false);},
  };
})();
