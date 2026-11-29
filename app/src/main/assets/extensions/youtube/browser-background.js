/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 * Adapted from Mozilla bug 2060611: YouTube background video playback.
 * HTG additions: explicit opt-in for all account states, reversible getters,
 * disconnect fail-closed, no idle key simulation or autoplay recovery.
 */
(() => {
  if (window.top !== window || !['https://m.youtube.com','https://www.youtube.com'].includes(location.origin)) return;
  const page=window.wrappedJSObject;
  const pageDocument=document.wrappedJSObject;
  if (!page || !pageDocument || typeof exportFunction!=='function') return;
  let enabled=false,transferUntil=0,transferTimer=null;
  const originals=new Map();
  let installed=false;
  const active=()=>enabled || Date.now()<transferUntil;
  function restore(){
    if(!installed)return;
    for(const [key,descriptor] of originals){
      try {
        if(descriptor)Object.defineProperty(pageDocument,key,descriptor);
        else delete pageDocument[key];
      }catch{}
    }
    originals.clear();installed=false;
  }
  function install(){
    if(!active()){restore();return;}
    if(installed)return;
    for(const key of ['hidden','visibilityState']) originals.set(key,Object.getOwnPropertyDescriptor(pageDocument,key));
    try {
      Object.defineProperties(pageDocument,{
        hidden:{configurable:true,get:exportFunction(()=>active()?false:document.hidden,pageDocument)},
        visibilityState:{configurable:true,get:exportFunction(()=>active()?'visible':document.visibilityState,pageDocument)},
      });
      installed=true;
    }catch{
      installed=true;enabled=false;restore();
    }
  }
  window.addEventListener('visibilitychange',event=>{
    if(!active())return;
    event.stopImmediatePropagation();
    // Keep real visibility in the isolated world; explicit PiP close remains a stop.
    if(document.hidden && document.inAndroidPipMode)document.querySelectorAll('video').forEach(video=>video.pause());
  },true);
  function cancelTransfer(){transferUntil=0;if(transferTimer!==null)clearTimeout(transferTimer);transferTimer=null;if(!enabled)restore();}
  function configure(settings){
    enabled=settings.backgroundAudio===true && settings.signedOutBackground===true;
    cancelTransfer();install();
  }
  function transfer(){
    // A display move is still foreground viewing, not a background-play opt-in.
    transferUntil=Date.now()+1500;if(transferTimer!==null)clearTimeout(transferTimer);
    install();transferTimer=setTimeout(cancelTransfer,1500);
  }
  globalThis.HarmoBrowserBackground={configure,transfer,cancelTransfer};
})();
