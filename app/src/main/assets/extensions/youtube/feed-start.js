// A captured feed tap requests exactly one initial Play in its new watch document.
(() => {
  if (!['https://m.youtube.com','https://www.youtube.com'].includes(location.origin) || window.top!==window) return;
  let pending=null,lastToken='',port=null;
  const id=()=>new URL(location.href).searchParams.get('v') || '';
  function cancel(){
    const old=pending;pending=null;
    if(old)try{port?.postMessage({type:'feed-start-done',id:old.id,token:old.token});}catch{}
  }
  function tick(nativeOwned=false){
    const start=pending;if(!start)return;
    if(start.id!==id() || Date.now()>start.deadline || nativeOwned){cancel();return;}
    if(document.hidden)return;
    const v=document.querySelector('#movie_player video') || document.querySelector('video');
    if(!v)return;
    if(v.ended){cancel();return;}
    // play fires before playback/permission has necessarily completed. Wait for playing to release the grant.
    if(!v.paused){start.attempted=true;return;}
    if(start.attempted)return;
    const element=document.getElementById('movie_player'),p=element?.wrappedJSObject || element;
    try{
      let response=p?.getPlayerResponse?.();if(typeof response==='string')response=JSON.parse(response);
      if(response?.videoDetails?.videoId!==start.id || typeof p?.playVideo!=='function')return;
      const state=p.getPlayerState?.();
      if(v.readyState<1 && state!==2 && state!==5)return;
      // Consume before calling the site: synchronous play/HDR events cannot issue another start.
      start.attempted=true;p.playVideo();
    }catch{cancel();}
  }
  for(const event of ['pointerdown','keydown'])window.addEventListener(event,e=>{if(e.isTrusted)cancel();},true);
  window.addEventListener('pagehide',cancel,true);
  document.addEventListener('playing',e=>{if(e.target===(document.querySelector('#movie_player video') || document.querySelector('video')))cancel();},true);
  globalThis.HarmoFeedStart={
    configure(m,p){
      port=p;
      if(!m.feedStartToken || m.feedStartId!==id()){cancel();return;}
      if(m.feedStartToken===lastToken)return;
      cancel();lastToken=m.feedStartToken;
      pending={id:m.feedStartId,token:lastToken,deadline:Date.now()+30000,attempted:false};
    },tick,cancel,disconnect(){cancel();port=null;},
  };
})();
