// HTG adapter; MIT-licensed upstream modules are under anti-translate/.
(() => {
 if(!['https://m.youtube.com','https://www.youtube.com'].includes(location.origin) || window.top!==window)return;
 let enabled=false,loaded=false,loading=null,node=null;const injected=new Set();
 const settings=on=>({disabled:!on,untranslateTitle:on,untranslateDescription:on,untranslateChapters:on,
  untranslateChannelBranding:on,untranslateNotification:on,untranslateThumbnail:on,untranslateAudio:on,
  subtitlesEnabled:false,subtitlesLanguage:'original',youtubeDataApiKey:'',
  whiteListUntranslateTitle:[],whiteListUntranslateDescription:[],whiteListUntranslateChapters:[],
  whiteListUntranslateChannelBranding:[],whiteListUntranslateThumbnail:[],whiteListUntranslateAudio:[]});
 function script(name){if(injected.has(name))return Promise.resolve();return new Promise((resolve,reject)=>{
  const s=document.createElement('script');s.type='module';s.src=browser.runtime.getURL('anti-translate/'+name);
  s.onload=()=>{injected.add(name);resolve();};s.onerror=()=>{s.remove();reject(Error('Anti Translate module unavailable'));};
  if(name==='global.js'){node=s;s.dataset.ytantitranslatesettings=JSON.stringify(settings(enabled));}
  (document.head || document.documentElement).appendChild(s);
 });}
 async function load(){
  if(!document.body){await new Promise(r=>document.addEventListener('DOMContentLoaded',r,{once:true}));}
  await script('global.js');
  if(!enabled)return;
  await script('htg-player.js');
  for(const name of ['background.js','background_description.js','background_notifications.js','content_channelbranding.js']){if(!enabled)return;await script(name);}
  loaded=true;
 }
 globalThis.HarmoAntiTranslate={
  title(id){if(!enabled)return '';try{return (window.wrappedJSObject || window).YoutubeAntiTranslate?.harmoOriginalTitle?.(id) || '';}catch{return '';}},
  configure(m){
   enabled=m.antiTranslate===true;
   if(node)node.dataset.ytantitranslatesettings=JSON.stringify(settings(enabled));
   if(enabled && !loaded && !loading)loading=load().catch(()=>{}).finally(()=>{loading=null;});
  },
 };
})();
