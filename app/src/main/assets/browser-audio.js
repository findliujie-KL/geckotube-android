(() => {
  if (!['https://m.youtube.com','https://www.youtube.com'].includes(location.origin) || window.top!==window || window.HarmoBrowserAudio) return;
  const api=window.HarmoBrowserAudio={};
  const video=()=>document.querySelector('video');
  let previous='', lastPosition=-1;
  api.report=()=>{
    const v=video();
    const state={playing:!!v && !v.paused && !v.ended,ended:!v || v.ended,position:Number.isFinite(v?.currentTime)?v.currentTime:0,
      duration:Number.isFinite(v?.duration)?v.duration:0,buffering:!!v && !v.paused && v.readyState<3,title:document.title.replace(/ - YouTube$/,'').slice(0,200)};
    const key=JSON.stringify({...state,position:0});
    if(key!==previous || Math.abs(state.position-lastPosition)>=1) {
      previous=key;lastPosition=state.position;window.HarmoAudio?.postMessage(JSON.stringify(state));
    }
  };
  api.command=(command,value=0)=>{
    const v=video();if(!v)return;
    if(command==='play') v.play().catch(()=>api.report());
    else if(command==='pause') v.pause();
    else if(command==='seekTo' || command==='seekBy') {
      const target=command==='seekTo'?value/1000:v.currentTime+value/1000;
      if(Number.isFinite(target)) v.currentTime=Math.max(0,Number.isFinite(v.duration)?Math.min(v.duration,target):target);
    }
    previous='';api.report();
  };
  ['play','pause','playing','waiting','ended','seeked','durationchange','timeupdate','emptied'].forEach(name=>document.addEventListener(name,api.report,true));
  setInterval(()=>{previous='';api.report();},5000);
  api.report();
})();
