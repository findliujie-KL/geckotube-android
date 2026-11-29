(() => {
  if (!['https://m.youtube.com','https://www.youtube.com'].includes(location.origin) || window.top !== window) return;
  let miniEnabled=false,sdrEnabled=false;
  let port=null, enabled=false, owner='', bypass='', pending=false, deadline=0, lastId='', manual='';
  const id=()=>new URL(location.href).searchParams.get('v') || location.pathname.match(/^\/(?:shorts|live)\/([\w-]{11})/)?.[1] || '';
  const video=()=>document.querySelector('video');
  const player=()=>document.getElementById('movie_player');
  const pause=()=>document.querySelectorAll('video,audio').forEach(v=>v.pause());
  // The player may expose an itag/encoded transport ID instead of audioTrack.id.
  // Read the descriptor of that exact selection; never infer language/default/original.
  function selectedAudioId(track, tracks) {
    const raw=typeof track?.id==='string'?track.id:'';
    if(!/^\d+;/.test(raw))return raw;
    const selected=[track,...(Array.isArray(tracks)?tracks.filter(t=>t?.id===raw):[])];
    const ids=new Set();
    for(const item of selected)for(const value of Object.values(item || {})) {
      if(!value || typeof value!=='object' || Array.isArray(value))continue;
      if(typeof value.name!=='string' || typeof value.isDefault!=='boolean' || typeof value.isAutoDubbed!=='boolean')continue;
      if(typeof value.id==='string' && /^[a-z]{2,3}(?:-[a-z0-9]{2,8})*\.\d+$/i.test(value.id))ids.add(value.id);
    }
    return ids.size===1?[...ids][0]:raw;
  }
  function snapshot() {
    const p=player()?.wrappedJSObject || player();
    const page=window.wrappedJSObject || window;
    let r;
    try {r=p?.getPlayerResponse?.() || page.ytInitialPlayerResponse;if(typeof r==='string')r=JSON.parse(r);}catch{return null;}
    if(r?.videoDetails?.videoId!==id())return null;
    const d=r.videoDetails, formats=[...(r.streamingData?.adaptiveFormats || []),...(r.streamingData?.formats || [])];
    let audioId='';try{
      const track=p?.getAudioTrack?.();
      audioId=typeof track?.id==='string'?track.id:'';
      let tracks;try{tracks=p?.getAvailableAudioTracks?.();}catch{}
      audioId=selectedAudioId(track,tracks);
      // YouTube uses und when no selectable audio tracks exist, not a real track ID.
      if(audioId==='und' && Array.isArray(tracks) && tracks.length===0)audioId='';
    }catch{}
    return {id:id(),title:String(globalThis.HarmoAntiTranslate?.title(id()) || d.title || '').trim().slice(0,300),position:Number(video()?.currentTime || 0),audioId:String(audioId).slice(0,100),
      kids:[d.isMfk,d.is_mfk,d.isMadeForKids].some(x=>x===true),
      restricted:[d.isMfk,d.is_mfk,d.isMadeForKids,d.isMembersOnly].some(x=>x===true) || /members.only|join this channel.*(?:watch|access)/i.test(r.playabilityStatus?.reason || ''),
      hdr:formats.some(f=>/HDR/i.test(f.qualityLabel || '') || /SMPTE(?:ST)?2084|HLG/i.test(f.colorInfo?.transferCharacteristics || ''))};
  }
  function levelOverlayVisible(rect) {
    if (!rect || !document.elementFromPoint || owner || pending || location.pathname!=='/watch') return false;
    const overlay=document.querySelector('#player-controls .player-controls-content, #player-controls, .player-controls-content');
    const transport=overlay?.querySelector('.player-control-play-pause-icon, .player-control-play-pause-icon-container, button[aria-label], [role="button"]') ||
      player()?.querySelector?.('.ytp-play-button');
    if (!transport) return false;
    const b=transport.getBoundingClientRect();
    if (!b.width || !b.height) return false;
    for(let n=transport;n;n=n.parentElement) {
      const s=getComputedStyle(n);
      if(n.hidden || n.getAttribute('aria-hidden')==='true' || s.visibility!=='visible' || Number(s.opacity)<0.3) return false;
    }
    const hit=document.elementFromPoint(b.left+b.width/2,b.top+b.height/2);
    const button=transport.closest('button,[role="button"]') || transport;
    return !!hit && button.contains(hit);
  }
  function reportTitle() {
    if(!port || document.hidden)return;
    const s=snapshot();
    if(!s?.title || !/^[\w-]{11}$/.test(s.id))return;
    const rect=player()?.getBoundingClientRect?.();
    const playerRect=rect?{x:rect.x,y:rect.y,width:rect.width,height:rect.height,viewportWidth:window.innerWidth}:null;
    const v=video();
    const presented=!owner && v?.readyState>=2 && v.videoWidth>0 && !v.paused && v.getVideoPlaybackQuality?.().totalVideoFrames>0;
    try{port.postMessage({type:'title',presented:!!presented,id:s.id,title:s.title,hdr:s.hdr,restricted:s.restricted,kids:s.kids,levelOverlay:levelOverlayVisible(rect),playerRect,videoWidth:video()?.videoWidth || 0,videoHeight:video()?.videoHeight || 0});}catch{}
  }
  function release(m) {
    if(m.id!==owner)return;
    const same=id()===owner;owner='';pending=false;globalThis.HarmoNativeInline?.command({action:'leave',id:m.id});
    if(!same)return;
    bypass=m.bypass===false?'':m.id;
    if(bypass && manual){try{port?.postMessage({type:'manual-cancel',id:m.id});}catch{}manual='';}
    const v=video();if(!v)return;
    if(Number.isFinite(m.position) && m.position>=0) {try{v.currentTime=m.position;}catch{}}
    if(m.resume)v.play().catch(()=>{});
  }
  function intercept() {
    if(lastId!==id()){lastId=id();bypass='';manual='';}
    if(owner && owner!==id()){owner='';pending=false;}
    // The host admitted Miniplayer only while native had no ownership.
    if(globalThis.HarmoBrowserPresentation?.active || globalThis.HarmoBrowsePip?.active)return;
    if(owner){if(!pending)pause();return;}
    const v=video();
    if((!enabled && !sdrEnabled && manual!==id()) || !port || !v || v.paused || v.ended || bypass===id() || document.hidden || player()?.classList.contains('ad-showing'))return;
    const s=snapshot();if(!s || !/^[\w-]{11}$/.test(s.id) || ((s.hdr?!enabled:(!sdrEnabled || location.pathname!=='/watch')) && manual!==s.id) || s.restricted)return;
    owner=s.id;pending=true;deadline=Date.now()+5000;pause();
    try{port.postMessage({...s,type:manual===s.id?'native':s.hdr?'hdr':'sdr'});}catch{release({id:s.id,position:s.position,resume:true});}
  }
  function playNative(m) {
    if(m.id!==id() || owner || document.hidden)return;
    lastId=id();bypass='';
    const s=snapshot();
    if(!s || s.restricted || !video() || player()?.classList.contains('ad-showing')) {
      manual='';port.postMessage({type:'manual-unavailable',id:m.id,restricted:!!s?.restricted});return;
    }
    manual=s.id;owner=s.id;pending=true;deadline=Date.now()+5000;
    // An explicit menu action also requests play from a paused browser position.
    try{port.postMessage({...s,type:'native'});}catch{release({id:s.id,position:s.position,resume:true});}
  }
  function connect() {
    try {
      port=browser.runtime.connectNative('harmotube_hdr');
      const connected=port;
      let configured=false;
      // The first document after an extension update can precede host registration.
      for(const delay of [250,1000,2500])setTimeout(()=>{
        if(!configured && connected===port)try{port.postMessage({type:'request-settings'});}catch{}
      },delay);
      globalThis.HarmoFullscreenState?.setSender(m=>port?.postMessage(m));
      globalThis.HarmoBrowsePip?.setSender(m=>{try{port?.postMessage(m);}catch{}});
      globalThis.HarmoLegacyMiniNavigation?.setBrowseHandler((url,token)=>{
        const s=snapshot(),v=video();
        if(!miniEnabled || !s || s.kids || !v || v.paused || v.ended || owner || document.fullscreenElement || player()?.classList.contains('ad-showing'))return false;
        try{port.postMessage({type:'mini-browse',id:s.id,url,token});return true;}catch{return false;}
      });
      port.onMessage.addListener(m=>{
        if(m.type==='native-extras'){globalThis.HarmoNativeExtras?.command(m,s=>port?.postMessage(s));}
        else if(m.type==='native-inline'){globalThis.HarmoNativeInline?.command(m);}
        else if(m.type==='ui-back'){globalThis.HarmoWebsiteBack?.command(m,port);}
        else if(m.type==='navigation-resize'){globalThis.HarmoBottomNavigation?.command(m);}
        else if(m.type==='channel-result'){globalThis.HarmoChannelNavigation?.result(m);}
        else if(m.type==='feed-result'){globalThis.HarmoFeedNavigation?.result(m);}
        else if(m.type==='settings'){configured=true;globalThis.GeckoTubeHomeAhead?.select(m.selectedForReadAhead===true,m.readAheadNetwork);globalThis.GeckoTubePoster?.configure(m.watchPosterId,port,()=>!!owner);globalThis.HarmoWatchSplit?.setClone(m.clonePipVideoId || '');globalThis.HarmoMenuSettings?.configure(m,port);globalThis.HarmoContentFilters?.configure(m,port);globalThis.HarmoNativeExtras?.configure(m);globalThis.HarmoBrowserCodec?.configure(m);globalThis.HarmoFeedStart?.configure(m,port);globalThis.HarmoFeedNavigation?.configure(m,port);globalThis.HarmoChannelNavigation?.configure(m,port);globalThis.HarmoWebsiteHome?.configure(m,port);globalThis.HarmoHomeSettings?.configure(m,port);globalThis.HarmoNativeInline?.configure(m,port);globalThis.HarmoBottomNavigation?.configure(m);globalThis.HarmoAntiTranslate?.configure(m);miniEnabled=m.miniAvailable===true;globalThis.HarmoBrowserPresentation?.updateWindow(m);globalThis.HarmoBrowserBackground?.configure(m);enabled=m.enabled===true;sdrEnabled=m.nativeSdrTest===true;lastId=id();manual=m.manualId===id()?id():'';intercept();}
        else if(m.type==='browse-pip'){globalThis.HarmoBrowsePip?.command(m);}
        else if(m.type==='mini'){
          if(m.action==='browse-result')globalThis.HarmoLegacyMiniNavigation?.result(m);
          else globalThis.HarmoBrowserPresentation?.command(m);
          if(m.token && m.id===id() && ['enter','leave'].includes(m.action))port.postMessage({type:'mini-ready',id:id(),token:m.token,ready:!!globalThis.HarmoBrowserPresentation && globalThis.HarmoBrowserPresentation.active===(m.action==='enter')});
        }
        else if(m.type==='play-native')playNative(m);
        else if(m.type==='use-browser' && m.id===id() && !owner){manual='';bypass=id();}
        else if(m.type==='claim' && m.id===owner){pending=false;pause();}
        else if(m.type==='release')release(m);
      });
      port.onDisconnect.addListener(()=>{globalThis.GeckoTubePoster?.clear();globalThis.HarmoFullscreenState?.setSender(null);globalThis.HarmoWatchSplit?.setClone('');globalThis.HarmoMenuSettings?.disconnect();globalThis.HarmoContentFilters?.disconnect();globalThis.HarmoNativeExtras?.disconnect();globalThis.HarmoBrowsePip?.disconnect();globalThis.HarmoFeedStart?.disconnect();globalThis.HarmoFeedNavigation?.disconnect();globalThis.HarmoChannelNavigation?.disconnect();globalThis.HarmoWebsiteHome?.disconnect();globalThis.HarmoHomeSettings?.disconnect();globalThis.HarmoWebsiteBack?.disconnect();globalThis.HarmoNativeInline?.disconnect();globalThis.HarmoBottomNavigation?.disconnect();port=null;enabled=false;sdrEnabled=false;miniEnabled=false;globalThis.HarmoAntiTranslate?.configure({antiTranslate:false});globalThis.HarmoLegacyMiniNavigation?.setBrowseHandler(null);globalThis.HarmoBrowserPresentation?.disconnect();globalThis.HarmoBrowserBackground?.configure({});if(pending)release({id:owner,resume:true});setTimeout(connect,1000);});
    }catch{setTimeout(connect,1000);}
  }
  document.addEventListener('click',e=>{
    if(e.isTrusted && e.target?.closest?.('#player-container-id,#player-controls,#movie_player'))
      setTimeout(reportTitle,100);
  },true);
  document.addEventListener('play',()=>{try{if(globalThis.HarmoBrowserPresentation)port?.postMessage({type:'browser-playing',id:id()});}catch{}intercept();},true);
  document.addEventListener('loadedmetadata',()=>{globalThis.HarmoFeedStart?.tick(!!owner);intercept();},true);
  setInterval(()=>{
    if(pending && Date.now()>deadline)release({id:owner,resume:true});
    globalThis.HarmoFeedStart?.tick(!!owner || !!globalThis.HarmoBrowserPresentation?.active);
    globalThis.HarmoBrowsePip?.layout();
    reportTitle();
    globalThis.HarmoFullscreenState?.report();
    const mini=globalThis.HarmoBrowserPresentation?.status();if(mini){try{port?.postMessage(mini);}catch{}}
    intercept();
  },500);
  connect();
})();
