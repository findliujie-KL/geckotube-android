// Route only the mobile masthead logo through the app's existing Home action.
(() => {
  if(location.origin!=='https://m.youtube.com' || window.top!==window)return;
  let enabled=false,port=null;
  window.addEventListener('click',e=>{
    if(!enabled || !port || e.isTrusted!==true || e.defaultPrevented || e.button!==0 || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey)return;
    const logo=e.target?.closest?.('ytm-home-logo');
    if(!logo?.closest?.('ytm-mobile-topbar-renderer'))return;
    const link=e.target?.closest?.('a[href]');
    if(link && (link.hasAttribute('download') || (link.target && link.target!=='_self')))return;
    e.preventDefault();e.stopImmediatePropagation();
    try{port.postMessage({type:'website-home',from:location.href});}catch{}
  },true);
  globalThis.HarmoWebsiteHome={configure(m,p){enabled=m.websiteHome===true;port=p;},disconnect(){enabled=false;port=null;}};
})();
