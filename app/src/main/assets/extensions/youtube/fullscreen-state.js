// Top-level document truth for recovery from missed engine fullscreen transitions.
(() => {
  if(window.top!==window || !['https://m.youtube.com','https://www.youtube.com'].includes(location.origin))return;
  let send=null;
  function report(){
    if(!send)return;
    try{send({type:'browser-fullscreen-state',from:location.href,
      fullscreen:!!document.fullscreenElement,visible:document.visibilityState==='visible'});}catch{}
  }
  document.addEventListener('fullscreenchange',report,true);
  document.addEventListener('visibilitychange',report,true);
  window.addEventListener('pageshow',report,true);
  globalThis.HarmoFullscreenState={report,setSender(fn){send=fn;report();}};
})();
