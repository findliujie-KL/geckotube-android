// HarmoTube-authored integration and original-track policy. No excluded upstream mobile-audio code.
const api=window.YoutubeAntiTranslate;
api.currentLogLevel=0; // Do not put account-specific metadata or request errors into app logs.
const getSettings=api.getSettings.bind(api);
const settings=()=>{try{return JSON.parse(api.settingsElement?.dataset.ytantitranslatesettings || '{"disabled":true}');}catch{return {disabled:true};}};
// Prime the module's settings element before swapping in the synchronous preferences helper.
await getSettings();
api.getSettings=async ()=>settings();
const request=api.cachedRequest.bind(api),pending=new Map(),failed=new Map(),titles=new Map();
api.harmoOriginalTitle=id=>titles.get(id)||'';
let active=0;const queue=[];
function pump(){while(active<2 && queue.length){active++;queue.shift()();}}
api.cachedRequest=function(url,...args){
 if(settings().disabled)return Promise.resolve(null);
 // Request identity excludes rotating auth headers; credentials remain only in the actual page request.
 const key=JSON.stringify([url,args[0]??null,args[2]??false,args[3]??null]);
 if(pending.has(key))return pending.get(key);
 if(queue.length>=128)return Promise.resolve(null);
 if((failed.get(key)||0)>Date.now())return Promise.resolve(null);
 const promise=new Promise(resolve=>{queue.push(async ()=>{
  try{
   const result=settings().disabled?null:await request(url,...args);
   if(!result?.data && !result?.cachedWithDotNotation)failed.set(key,Date.now()+30000);
   const title=result?.data?.title || result?.data?.videoDetails?.title || result?.cachedWithDotNotation?.title;
   if(title){try{
    const outer=new URL(url,location.href);const target=outer.searchParams.get('url');
    const id=target?api.extractVideoIdFromUrl(target):JSON.parse(args[0]||'{}').videoId;
    if(/^[\w-]{11}$/.test(id)){titles.set(id,title);if(titles.size>200)titles.delete(titles.keys().next().value);}
   }catch{}}
   resolve(result);
  }catch{failed.set(key,Date.now()+30000);resolve(null);}
  finally{active--;pending.delete(key);if(failed.size>256)failed.clear();setTimeout(pump,100);}
 });});
 pending.set(key,promise);pump();return promise;
};
function original(track){
 if(track?.audioIsOriginal===true || track?.isOriginal===true || /(?:^|[.;])original(?:$|[.;])/i.test(track?.id||''))return true;
 try{if(atob((track?.id||'').split(';')[1]||'').includes('original'))return true;}catch{}
 return Object.values(track || {}).some(v=>v && typeof v==='object' && /original|оригинал|オリジナル|原始|原創|원본|gốc|asli|מקורי|أصلي|मूल/i.test(v.name||''));
}
let videoId='',audioDone=false,captionsDone=false,attempts=0;
function selectOriginal(){
 if(settings().disabled || document.hidden)return;
 const direct=document.getElementById('movie_player');
 const p=typeof direct?.getPlayerResponse==='function'?direct:api.getCachedPlayer?.();if(!p || typeof p.getPlayerResponse!=='function')return;
 const media=document.querySelector('video');if(!media || media.paused || media.ended)return;
 let response;try{response=p.getPlayerResponse();}catch{return;}
 const id=response?.videoDetails?.videoId;
 const currentId=api.extractVideoIdFromUrl(location.href);
 if(!id || id!==currentId || p.classList?.contains('ad-showing'))return;
 if(id!==videoId){videoId=id;audioDone=false;captionsDone=false;attempts=0;}
 if(!audioDone && attempts++<20){
  try{
   const tracks=p.getAvailableAudioTracks?.();const track=tracks?.find(original);
   if(track){const current=p.getAudioTrack?.();if(current?.id===track.id)audioDone=true;else if(typeof p.setAudioTrack==='function'){p.setAudioTrack(track);audioDone=true;}}
   else if(tracks?.length===1)audioDone=true;
  }catch{}
 }
 // Preserve captions on/off and later manual selections; only remove an initial automatic translation.
 if(!captionsDone && p.isSubtitlesOn?.()===true){try{
  const current=p.getOption?.('captions','track');
  if(current?.languageCode){
   const originalLanguage=response.captions?.playerCaptionsTracklistRenderer?.captionTracks?.find(t=>t.kind==='asr')?.languageCode;
   const translated=!!current.translationLanguage || !!current.translationLanguageCode;
   if(translated && originalLanguage){const tracks=response.captions.playerCaptionsTracklistRenderer.captionTracks;
    const track=tracks.find(t=>t.languageCode===originalLanguage && t.kind!=='asr') || tracks.find(t=>t.languageCode===originalLanguage);
    if(track)p.setOption?.('captions','track',track);
   }
   captionsDone=true;
  }
 }catch{}}
}
setInterval(selectOriginal,250);selectOriginal();
