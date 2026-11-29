(() => {
  if (!['https://m.youtube.com','https://www.youtube.com'].includes(location.origin) || window.top !== window) return;
  if (window.HarmoMobile) return;
  const state = window.HarmoMobile = {owner:false, ownerId:'', preferNative:true, bypass:''};
  const id = () => new URL(location.href).searchParams.get('v') || location.pathname.match(/^\/(?:shorts|live)\/([\w-]{11})/)?.[1] || '';
  const player = () => document.getElementById('movie_player') || document.querySelector('.html5-video-player');
  const video = () => document.querySelector('video');
  const response = () => {
    let r=player()?.getPlayerResponse?.() || window.ytInitialPlayerResponse;
    if (typeof r==='string') {try {r=JSON.parse(r);}catch {r=null;}}
    return r?.videoDetails?.videoId===id() ? r : null;
  };
  const pause = () => { document.querySelectorAll('video,audio').forEach(v=>{v.pause();}); };
  state.snapshot = () => {
    const r=response(), d=r?.videoDetails || {}, p=player(), v=video();
    const formats=[...(r?.streamingData?.adaptiveFormats || []),...(r?.streamingData?.formats || [])];
    return {id:id(), position:Number(v?.currentTime || 0), audioId:p?.getAudioTrack?.()?.id || '',
      restricted:[d.isMfk,d.is_mfk,d.isMadeForKids,d.isMembersOnly].some(x=>x===true) || /members.only|join this channel.*(?:watch|access)/i.test(r?.playabilityStatus?.reason || ''),
      hdr:formats.some(f=>/HDR/i.test(f.qualityLabel || '') || /SMPTE(?:ST)?2084|HLG/.test(f.colorInfo?.transferCharacteristics || ''))};
  };
  state.release = (position, resume) => {
    state.owner=false; state.ownerId=''; state.bypass=id();
    const v=video(); if(v) { if(Number.isFinite(position)) v.currentTime=position; if(resume) v.play().catch(()=>{}); }
  };
  const intercept = e => {
    if (!(e.target instanceof HTMLVideoElement)) return;
    const s=state.snapshot();
    if (state.owner && (state.ownerId===s.id || !/^[\w-]{11}$/.test(s.id))) {pause();return;}
    if (!/^[\w-]{11}$/.test(s.id)) return;
    if (player()?.classList.contains('ad-showing')) return;
    if (!window.HarmoBridge) return;
    const browser=s.restricted || state.bypass===s.id || (!state.preferNative && !s.hdr);
    if (browser && !state.owner) return;
    state.owner=true; state.ownerId=s.id; pause();
    window.HarmoBridge.postMessage(JSON.stringify({...s,action:browser?'browser':'native'}));
  };
  document.addEventListener('play', intercept, true);
  setInterval(()=>{if(state.owner && (state.ownerId===id() || !id())) pause();},250);
  // onPageFinished fallback: a mobile SPA may already be playing before injection.
  const v=video(); if(v && !v.paused) intercept({target:v});
})();
