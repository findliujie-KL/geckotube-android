// Display filters only. Navigation uses the host's retained Home action.
(() => {
  if(location.origin!=='https://m.youtube.com' || window.top!==window)return;
  let shorts=true,posts=true,port=null,lastRequest='',lastTime=0;
  function shortsUrl(value){try{const u=new URL(value,location.href);return u.origin===location.origin && /^\/shorts(?:\/|$)/.test(u.pathname);}catch{return false;}}
  function home(target){
    if(!port || document.visibilityState!=='visible')return;
    const key=location.href+'|'+target,now=Date.now();
    if(key===lastRequest && now-lastTime<1500)return;
    try{port.postMessage({type:'content-filter-home',from:location.href,target});lastRequest=key;lastTime=now;}catch{}
  }
  function refresh(){
    const root=document.documentElement;if(!root)return;
    root.toggleAttribute('data-htg-hide-shorts',shorts);
    root.toggleAttribute('data-htg-hide-home-posts',posts && location.pathname==='/');
    if(shorts && shortsUrl(location.href))home(location.href);
  }
  window.addEventListener('click',e=>{
    if(!shorts || e.isTrusted!==true || e.defaultPrevented || e.button!==0 || e.ctrlKey || e.metaKey || e.altKey || e.shiftKey)return;
    const link=e.target?.closest?.('a[href]');
    if(!link || link.hasAttribute('download') || !shortsUrl(link.href))return;
    e.preventDefault();e.stopImmediatePropagation();home(link.href);
  },true);
  document.addEventListener('DOMContentLoaded',refresh);
  document.addEventListener('yt-navigate-finish',refresh);
  document.addEventListener('visibilitychange',refresh);
  window.addEventListener('popstate',refresh);
  setInterval(refresh,250);
  globalThis.HarmoContentFilters={
    configure(m,p){shorts=m.hideShorts!==false;posts=m.hideHomePosts!==false;port=p;refresh();},
    disconnect(){port=null;lastRequest='';}
  };
  refresh();
})();
