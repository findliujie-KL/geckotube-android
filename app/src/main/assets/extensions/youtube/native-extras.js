(() => {
  if (!['https://m.youtube.com','https://www.youtube.com'].includes(location.origin) || window.top!==window) return;
  let history=false,extras=false,token='',owner='',send=()=>{},tracks=[],cues=[],selected=-1,serial=0,abort=null;
  let previous=null,ranges=[],sent=0,started=false,watched=0,cpn='',busy=false,historyAbort=null,epoch=0,lastCue=null,lastRevision=-1;
  const page=()=>window.wrappedJSObject || window;
  const response=()=>{try {const p=document.getElementById('movie_player');let r=(p?.wrappedJSObject || p)?.getPlayerResponse?.() || page().ytInitialPlayerResponse;return typeof r==='string'?JSON.parse(r):r;}catch{return null;}};
  const current=()=>new URL(location.href).searchParams.get('v');
  const valid=()=>owner && current()===owner && response()?.videoDetails?.videoId===owner;
  const account=()=>{try{return page().ytcfg?.get('LOGGED_IN')?String(page().ytcfg.get('SESSION_INDEX') || 0):null;}catch{return null;}};
  let accountId=null,catalogAt=0,catalogAttempts=0;
  function emit(type,data={}){send(JSON.parse(JSON.stringify({type,id:owner,token,...data})));}
  function clearHistory(){epoch++;historyAbort?.abort();historyAbort=null;previous=null;ranges=[];sent=0;started=false;watched=0;busy=false;accountId=null;cpn='';}
  function clearCaptions(){serial++;abort?.abort();abort=null;cues=[];tracks=[];selected=-1;lastCue=null;emit('native-extra-cue',{text:''});}
  function configure(m){
    if(history!==!!m.nativeHistory){history=!!m.nativeHistory;clearHistory();}
    if(extras!==!!m.nativeExtras){extras=!!m.nativeExtras;clearCaptions();if(extras&&valid())catalog();}
  }
  function catalog(){
    if(!extras||!valid())return;
    try { catalogData(); } catch { emit('native-extra-diagnostic',{stage:'catalog-failed'}); }
  }
  function catalogData(){
    // Copy page-owned arrays into the extension realm before calling map/iterators.
    const r=JSON.parse(JSON.stringify(response()));tracks=Array.from(r.captions?.playerCaptionsTracklistRenderer?.captionTracks || []).filter(t=>t.kind!=='asr').slice(0,100);
    const names=tracks.map((t,i)=>({index:i,label:String(t.name?.simpleText || t.name?.runs?.map(x=>x.text).join('') || t.languageCode || 'Subtitles').slice(0,150)+(t.kind==='asr'&&!/auto-generated/i.test(t.name?.simpleText || t.name?.runs?.map(x=>x.text).join('') || '')?' (auto-generated)':'')}));
    const chapters=[];let budget=12000;
    function visit(value,depth=0){
      if(!value||typeof value!=='object'||depth>20||--budget<0)return;
      const c=value.chapterRenderer;
      if(c && Number.isFinite(c.timeRangeStartMillis) && c.timeRangeStartMillis>=0)chapters.push({position:c.timeRangeStartMillis/1000,title:String(c.title?.simpleText || c.title?.runs?.map(x=>x.text).join('') || 'Chapter').slice(0,200)});
      for(const child of Object.values(value))visit(child,depth+1);
    }
    visit(r);const initial=page().ytInitialData;if(initial?.currentVideoEndpoint?.watchEndpoint?.videoId===owner)visit(JSON.parse(JSON.stringify(initial.playerOverlays || {})));
    if(!chapters.length){
      const description=r.videoDetails?.shortDescription || '';
      for(const line of description.split('\n')){
        const m=line.match(/^\s*(\d{1,2}:)?(\d{1,2}):(\d{2})\s+(.+)$/);
        if(m && +m[3]<60 && (!m[1] || +m[2]<60))chapters.push({position:(m[1]?parseInt(m[1])*3600:0)+ +m[2]*60+ +m[3],title:m[4].slice(0,200)});
      }
    }
    const unique=[...new Map(chapters.filter(c=>c.position<=604800).map(c=>[c.position,c])).values()].sort((a,b)=>a.position-b.position).slice(0,500);
    emit('native-extra-catalog',{tracks:names,chapters:unique});
  }
  async function captions(index){
    clearCaptions();if(!extras||!valid())return;
    catalog();if(index<0){emit('native-extra-status',{status:'Subtitles off',selected:-1});return;}
    const track=tracks[index],generation=serial;
    selected=index;cues=[];
    try{
      const url=new URL(track?.baseUrl,location.origin);
      if(url.protocol!=='https:' || !['www.youtube.com','m.youtube.com'].includes(url.hostname) || url.pathname!=='/api/timedtext' || url.username || url.password || (url.port&&url.port!=='443'))throw Error();
      // Let YouTube supply its current proof token; never export that URL to native.
      const element=document.getElementById('movie_player'),p=element?.wrappedJSObject || element;
      const old=p?.getOption?.('captions','track'),wasOn=p?.isSubtitlesOn?.();
      let generated=null;
      const began=performance.now();
      try {
        p?.loadModule?.('captions');
        const raw=Array.from(response()?.captions?.playerCaptionsTracklistRenderer?.captionTracks || []).find(t=>t.kind!=='asr' && t.vssId===track.vssId && t.languageCode===track.languageCode);
        if(!raw)throw Error();p.setOption('captions','track',raw);
        for(let n=0;n<40;n++){
          if(generation!==serial||!extras||!valid())throw Error();
          const entries=performance.getEntriesByType('resource');
          for(const entry of entries.slice().reverse()){
            let candidate;try{candidate=new URL(entry.name);}catch{continue;}
            if(candidate.origin===location.origin && candidate.pathname==='/api/timedtext' && candidate.searchParams.get('v')===owner && candidate.searchParams.get('lang')===track.languageCode && candidate.searchParams.get('name')===url.searchParams.get('name') && !candidate.searchParams.has('kind') && !candidate.searchParams.has('tlang') && candidate.searchParams.has('pot')){generated=candidate;break;}
          }
          if(generated)break;await new Promise(resolve=>setTimeout(resolve,200));
        }
      } finally {
        if(generation===serial&&valid()){try{if(old)p?.setOption?.('captions','track',old);if(wasOn===false)p?.unloadModule?.('captions');}catch{}}
      }
      if(!generated)throw Error();
      url.href=generated.href;url.searchParams.set('fmt','json3');abort=new AbortController();const controller=abort;const timer=setTimeout(()=>controller.abort(),12000);
      let data;try {const res=await fetch(new URL(url.pathname+url.search,location.origin),{credentials:'same-origin',redirect:'error',signal:controller.signal});if(!res.ok)throw Error();const text=await res.text();if(text.length>2000000)throw Error();data=JSON.parse(text);}finally{clearTimeout(timer);}
      if(generation!==serial||!extras||!valid())return;
      cues=(data.events || []).filter(e=>Number.isFinite(e.tStartMs)&&Number.isFinite(e.dDurationMs)&&e.dDurationMs>0&&e.segs).slice(0,20000).map(e=>({start:e.tStartMs/1000,end:(e.tStartMs+e.dDurationMs)/1000,text:e.segs.map(s=>s.utf8 || '').join('').slice(0,2000)}));
      if(!cues.length)throw Error();
      emit('native-extra-status',{status:'Subtitles on',selected:index});
    }catch{if(generation===serial){cues=[];selected=-1;emit('native-extra-status',{status:'Subtitles unavailable. Try another track.',selected:-1});}}
  }
  async function flush(position){
    if(!history||!valid()||busy||!ranges.length)return;
    const who=account();if(who===null)return;
    if(accountId!==null&&accountId!==who){clearHistory();return;}accountId=who;
    const tracking=response()?.playbackTracking;
    if(!tracking?.videostatsPlaybackUrl?.baseUrl||!tracking?.videostatsWatchtimeUrl?.baseUrl)return;
    const batch=ranges.splice(0,24),generation=epoch;busy=true;sent=performance.now();
    if(!cpn)cpn=Array.from(crypto.getRandomValues(new Uint8Array(16)),v=>'abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_'[v&63]).join('');
    const controller=new AbortController();historyAbort=controller;const timer=setTimeout(()=>controller.abort(),8000);
    function address(base,watch){
      const u=new URL(base);
      if(u.protocol!=='https:'||!['youtube.com','www.youtube.com','m.youtube.com','s.youtube.com'].includes(u.hostname)||u.username||u.password||(u.port&&u.port!=='443')||u.pathname!==(watch?'/api/stats/watchtime':'/api/stats/playback'))throw Error();
      const local=new URL(u.pathname+u.search,location.origin);
      Object.entries({ver:'2',cpn,cmt:position.toFixed(3),el:'detailpage',authuser:who}).forEach(([k,v])=>local.searchParams.set(k,v));
      if(watch){local.searchParams.set('st',batch.map(r=>r.start.toFixed(3)).join(','));local.searchParams.set('et',batch.map(r=>r.end.toFixed(3)).join(','));local.searchParams.set('rt',String(watched+batch.reduce((n,r)=>n+r.end-r.start,0)));}return local;
    }
    try{
      async function request(u){if(!history||!valid()||generation!==epoch||account()!==who)throw Error();const r=await fetch(u,{credentials:'same-origin',cache:'no-store',redirect:'error',signal:controller.signal});if(!r.ok)throw Error();}
      if(!started){await request(address(tracking.videostatsPlaybackUrl.baseUrl,false));if(generation!==epoch)return;started=true;}
      await request(address(tracking.videostatsWatchtimeUrl.baseUrl,true));
      if(generation===epoch){watched+=batch.reduce((n,r)=>n+r.end-r.start,0);emit('native-history-status',{status:'sent'});}
    }catch{if(generation===epoch)emit('native-history-status',{status:'unavailable'});}
    finally{clearTimeout(timer);if(generation===epoch)busy=false;}
  }
  function sample(m){
    if(!valid()||!Number.isFinite(m.position)||m.position<0||m.position>604800)return;
    if(m.revision!==lastRevision){lastRevision=m.revision;lastCue=null;}
    if(extras){const text=cues.filter(c=>m.position>=c.start&&m.position<c.end).map(c=>c.text).join('\n').slice(0,4000);if(text!==lastCue){lastCue=text;emit('native-extra-cue',{text});}}
    if(!history)return;
    const who=account();
    if(who===null){previous=null;ranges=[];return;}
    if(accountId!==null&&accountId!==who)clearHistory();accountId=who;
    const now=performance.now(),delta=m.position-(previous?.position ?? m.position),elapsed=(now-(previous?.at??now))/1000;
    if(previous?.playing&&m.playing&&previous.revision===m.revision&&delta>0&&delta<=Math.max(1,elapsed*Math.max(1,m.speed||1)*1.5)){
      const last=ranges.at(-1);if(last&&Math.abs(last.end-previous.position)<.05)last.end=m.position;else if(ranges.length<24)ranges.push({start:previous.position,end:m.position});
    }
    if(!sent)sent=now;
    if((previous?.playing&&!m.playing)||now-sent>=(started?15000:3000))flush(m.position);
    previous={position:m.position,playing:m.playing,revision:m.revision,at:now};
  }
  globalThis.HarmoNativeExtras={configure,command(m,sender){send=sender;
    if(m.action==='start'){
      clearHistory();clearCaptions();owner=m.id;token=m.token;cpn='';catalogAt=performance.now();catalogAttempts=0;if(extras)catalog();return;
    }
    if(m.id!==owner||m.token!==token)return;
    if(m.action==='sample'){if(extras&&catalogAttempts<3&&performance.now()-catalogAt>3000){catalogAt=performance.now();catalogAttempts++;catalog();}sample(m);}
    if(m.action==='catalog')catalog();
    if(m.action==='caption')captions(m.index);
    if(m.action==='stop'){clearCaptions();const generation=epoch;flush(m.position).finally(()=>{if(generation===epoch){owner='';token='';clearHistory();}});}
  },disconnect(){clearHistory();clearCaptions();owner='';token='';}};
})();
