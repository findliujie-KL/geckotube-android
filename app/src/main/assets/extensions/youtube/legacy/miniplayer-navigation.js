// Optional legacy floating-player navigation. Shared PiP presentation does not depend on this file.
(() => {
  if (!['https://m.youtube.com','https://www.youtube.com'].includes(location.origin) || window.top!==window) return;
  let browse=null,pending=null;
  const id=()=>new URL(location.href).searchParams.get('v') || location.pathname.match(/^\/live\/([\w-]{11})/)?.[1] || '';
  document.addEventListener('click',e=>{
    if(globalThis.HarmoBrowserPresentation?.occupied || pending || !browse || e.defaultPrevented || e.button!==0 || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey)return;
    const a=e.target?.closest?.('a[href]');if(!a || a.hasAttribute('download') || (a.target && a.target!=='_self'))return;
    let url;try{url=new URL(a.href,location.href);}catch{return;}
    if(url.origin!==location.origin || url.href===location.href || url.hash || url.searchParams.has('v') || /^\/(shorts|live)\//.test(url.pathname))return;
    const token=String(Date.now())+'-'+String(Math.random());
    if(!browse(url.href,token))return;
    e.preventDefault();e.stopImmediatePropagation();pending={token,url:url.href};
    setTimeout(()=>{if(pending?.token===token){const old=pending;pending=null;location.assign(old.url);}},1500);
  },true);
  globalThis.HarmoLegacyMiniNavigation={
    setBrowseHandler(fn){browse=fn;},
    result(m){
      if(m.id!==id())return;
      if(pending?.token===m.token){const old=pending;pending=null;if(!m.accepted)location.assign(old.url);}
    }
  };
})();
