// Presentation-only adapter: keep the authenticated watch document alive under native HDR.
(() => {
 if(location.origin!=='https://m.youtube.com' || window.top!==window)return;
 let owner='',port=null,frame=0,ratio=16/9,last='',seeking=false,browsing=false;
 const id=()=>new URL(location.href).searchParams.get('v')||'';
 const video=()=>document.querySelector('#movie_player video');
 const visible=e=>{if(!e || e.hidden || e.getAttribute('aria-hidden')==='true')return false;const r=e.getBoundingClientRect(),s=getComputedStyle(e);return r.width>0&&r.height>0&&r.bottom>0&&r.top<innerHeight&&s.visibility!=='hidden'&&s.display!=='none'&&s.opacity!=='0';};
 function send(m){try{port?.postMessage(m);}catch{}}
 function clear(){owner='';last='';browsing=false;document.documentElement?.removeAttribute('data-htg-native-browse');document.documentElement?.removeAttribute('data-htg-inline-native');if(frame)cancelAnimationFrame(frame);frame=0;}
 function layout(){
  frame=0;if(!owner)return;
  if(owner!==id() || location.pathname!=='/watch'){send({type:'native-inline-gone',id:owner});clear();return;}
  const container=document.getElementById('player-container-id'),player=document.getElementById('movie_player');
  if(!container || !player){queue();return;}
  if(!document.getElementById('htg-native-inline-style')){
   const style=document.createElement('style');style.id='htg-native-inline-style';style.textContent=`html[data-htg-inline-native] #player-container-id{position:fixed!important;left:0!important;right:0!important;top:var(--htg-native-top)!important;width:100%!important;height:var(--htg-native-height)!important;min-height:0!important;transform:none!important}html[data-htg-inline-native] #movie_player{visibility:hidden!important;pointer-events:none!important}html[data-htg-inline-native] #player-placeholder,html[data-htg-inline-native] .player-placeholder,html[data-htg-inline-native] .player-container-placeholder{height:var(--htg-native-height)!important;min-height:var(--htg-native-height)!important;box-sizing:border-box!important;padding:0!important}html[data-htg-native-browse] #player-container-id,html[data-htg-native-browse] #player-placeholder,html[data-htg-native-browse] .player-placeholder,html[data-htg-native-browse] .player-container-placeholder{height:0!important;min-height:0!important;max-height:0!important;padding:0!important;margin:0!important;overflow:hidden!important;visibility:hidden!important;pointer-events:none!important}html[data-htg-native-browse] ytm-related-chip-cloud-renderer,html[data-htg-native-browse] .related-chips-slot-wrapper{position:static!important;transform:none!important;top:auto!important}html[data-htg-native-browse] ytm-mobile-topbar-renderer,html[data-htg-native-browse] ytm-app > #header-bar,html[data-htg-native-browse] .mobile-topbar-header-background{display:none!important;visibility:hidden!important;height:0!important;min-height:0!important;pointer-events:none!important}html[data-htg-native-browse] ytm-app#app{padding-top:0!important}html[data-htg-native-browse] ytm-watch,html[data-htg-native-browse] ytm-watch-flexy{padding-top:0!important;margin-top:0!important}`;
   (document.head||document.body)?.appendChild(style);
  }
  const header=document.querySelector('ytm-mobile-topbar-renderer header');
  const top=header&&visible(header)?Math.max(0,Math.min(64,header.getBoundingClientRect().bottom)):0;
  const height=Math.max(60,Math.min(innerWidth/ratio,innerHeight*0.6));
  const root=document.documentElement;root.style.setProperty('--htg-native-top',top+'px');root.style.setProperty('--htg-native-height',height+'px');root.setAttribute('data-htg-inline-native','');if(browsing)root.setAttribute('data-htg-native-browse','');else root.removeAttribute('data-htg-native-browse');
  const r=container.getBoundingClientRect();
  const searchActive=header?.contains?.(document.activeElement) && /^(INPUT|TEXTAREA)$/.test(document.activeElement?.tagName||'');
  const occluded=!!searchActive || [...document.querySelectorAll('bottom-sheet-container[role="dialog"],[role="dialog"],ytm-menu-popup-renderer,ytm-dialog-renderer,ytm-engagement-panel')].some(p=>{if(!visible(p))return false;const b=p.getBoundingClientRect();return b.left<r.right&&b.right>r.left&&b.top<r.bottom-2&&b.bottom>r.top+2;});
  const rect={x:r.x,y:r.y,width:r.width,height:r.height,viewportWidth:innerWidth};const stamp=JSON.stringify({rect,occluded});
  if(stamp!==last){last=stamp;send({type:'native-inline-geometry',id:owner,rect,occluded});}
 }
 function queue(){if(owner&&!frame)frame=requestAnimationFrame(layout);}
 function enter(value){browsing=false;if(value!==id()||location.pathname!=='/watch')return;const r=document.getElementById('movie_player')?.getBoundingClientRect();if(r?.width>0&&r.height>0)ratio=r.width/r.height;owner=value;last='';queue();}
 function timestamp(value){if(!value)return null;if(/^\d+(?:\.\d+)?s?$/.test(value))return Number(value.replace(/s$/,''));const m=/^(?:(\d+)h)?(?:(\d+)m)?(?:(\d+(?:\.\d+)?)s)?$/.exec(value);return m&&m[0]?Number(m[1]||0)*3600+Number(m[2]||0)*60+Number(m[3]||0):null;}
 window.addEventListener('click',e=>{
  if(!owner || e.isTrusted!==true || e.defaultPrevented || e.button!==0 || e.ctrlKey||e.metaKey||e.shiftKey||e.altKey)return;
  const a=e.target?.closest?.('a[href]');if(!a||a.hasAttribute('download')||(a.target&&a.target!=='_self'))return;
  let u;try{u=new URL(a.href,location.href);}catch{return;}if(u.origin!==location.origin||u.pathname!=='/watch')return;
  const selected=u.searchParams.get('v');if(selected&&selected!==owner){send({type:'native-inline-gone',id:owner});clear();return;}
  const seconds=timestamp(u.searchParams.get('t')||u.searchParams.get('start'));
  if(selected===owner && seconds!==null && Number.isFinite(seconds)&&seconds>=0&&seconds<=604800){e.preventDefault();e.stopImmediatePropagation();send({type:'native-inline-seek',id:owner,seconds});}
 },true);
 document.addEventListener('seeking',e=>{if(owner&&e.target===video()&&!seeking){seeking=true;const seconds=e.target.currentTime;if(Number.isFinite(seconds)&&seconds>=0)send({type:'native-inline-seek',id:owner,seconds});queueMicrotask(()=>seeking=false);}},true);
 for(const event of ['scroll','resize'])window.addEventListener(event,queue,{passive:true});window.visualViewport?.addEventListener('resize',queue,{passive:true});
 new MutationObserver(queue).observe(document,{childList:true,subtree:true});setInterval(()=>{if(owner)layout();},250);
 globalThis.HarmoNativeInline={configure(m,p){port=p;if(m.inlineNativeId && m.inlineNativeId!==owner)enter(m.inlineNativeId);else if(!m.inlineNativeId && owner)clear();},command(m){if(m.action==='enter')enter(m.id);else if(m.action==='browse' && m.id===owner){browsing=true;queue();}else if(m.action==='leave')clear();},disconnect(){clear();port=null;}};
})();
