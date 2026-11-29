// A Home-only entry to GeckoTube settings; leave YouTube's existing header controls intact.
(() => {
  if(location.origin!=='https://m.youtube.com' || window.top!==window)return;
  let enabled=false,port=null,button=null;
  const home=()=>{const u=new URL(location.href);return u.pathname==='/' && !u.searchParams.has('v');};
  function remove(){button?.remove();button=null;}
  function align(search){const r=search.getBoundingClientRect();Object.assign(button.style,{width:r.width+'px',minWidth:r.width+'px',height:r.height+'px'});}
  function refresh(){
    if(!enabled || !home() || document.hidden || document.fullscreenElement){remove();return;}
    const header=document.querySelector('ytm-mobile-topbar-renderer header');
    const search=[...(header?.querySelectorAll('button.topbar-button-search-button, button.ytSearchboxComponentSearchButton')||[])].find(b=>{const r=b.getBoundingClientRect();return r.width>0 && r.height>0;});
    if(!search){remove();return;}
    if(button?.isConnected && button.previousElementSibling===search){align(search);return;}
    remove();button=document.createElement('button');button.id='htg-home-settings';button.type='button';
    button.title='GeckoTube settings';button.setAttribute('aria-label','GeckoTube settings');
    Object.assign(button.style,{display:'inline-flex',alignItems:'center',justifyContent:'center',padding:'0',boxSizing:'border-box',verticalAlign:'middle',margin:'0',border:'0',borderRadius:'50%',background:'transparent',color:'inherit',flexShrink:'0',cursor:'pointer',touchAction:'manipulation'});
    const ns='http://www.w3.org/2000/svg',svg=document.createElementNS(ns,'svg');
    for(const [k,v] of Object.entries({viewBox:'0 0 26 26',width:'24',height:'24',fill:'none',stroke:'currentColor','stroke-width':'1.6','stroke-linejoin':'round','aria-hidden':'true',focusable:'false'}))svg.setAttribute(k,v);
    Object.assign(svg.style,{display:'block',flexShrink:'0'});
    const path=document.createElementNS(ns,'path');path.setAttribute('d','M14 3.5 C16 2.4 18.3 2.7 20 4 L16.5 7.5 L17 10 L19.5 10.5 L23 7 C23.8 9.5 22.7 12.2 20.5 13.5 C19.2 14.3 17.5 14.5 16 14 L7 23 C5.8 24.2 3.8 24.2 2.6 23 C1.4 21.8 1.4 19.8 2.6 18.6 L11.5 9.7 C10.8 7.3 11.8 4.8 14 3.5 Z');svg.appendChild(path);
    button.appendChild(svg);align(search);search.after(button);
  }
  window.addEventListener('click',e=>{
    if(!enabled || !port || !home() || !button?.isConnected || e.isTrusted!==true || e.defaultPrevented || e.button!==0 || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey || e.target?.closest?.('#htg-home-settings')!==button)return;
    e.preventDefault();e.stopImmediatePropagation();
    try{port.postMessage({type:'website-settings',from:location.href});}catch{}
  },true);
  new MutationObserver(refresh).observe(document,{childList:true,subtree:true});
  document.addEventListener('visibilitychange',refresh);document.addEventListener('fullscreenchange',refresh);
  window.addEventListener('resize',refresh,{passive:true});setInterval(refresh,250);
  globalThis.HarmoHomeSettings={configure(m,p){enabled=m.websiteSettings===true;port=p;refresh();},disconnect(){enabled=false;port=null;remove();}};
})();
