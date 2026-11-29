// Simplify only the header bottom sheet, retaining YouTube styling and settings navigation.
(() => {
  if(location.origin!=='https://m.youtube.com' || window.top!==window)return;
  let enabled=false,port=null;
  const replaced=new Map(),renamed=new Map(),hidden=new Map();
  function tidy(menu){
    const settings=menu.querySelector('a[href="/select_site"]');
    if(settings && settings.textContent!=='YouTube Settings'){
      if(!renamed.has(settings))renamed.set(settings,settings.textContent);
      settings.textContent='YouTube Settings';
    }
    for(const item of menu.querySelectorAll('ytm-menu-item')){
      const link=item.querySelector('a[href]'),button=item.querySelector('button.menu-item-button');
      let remove=false;
      if(link)try{
        const u=new URL(link.getAttribute('href'),location.href);
        remove=(u.hostname==='myaccount.google.com' && u.pathname==='/yourdata/youtube') || (u.hostname==='support.google.com' && u.pathname.startsWith('/youtube/'));
      }catch{}
      if(button && /^(feedback|send feedback|提供意見|发送反馈|傳送意見回饋)$/i.test(button.textContent.trim()))remove=true;
      if(remove){
        if(!hidden.has(item))hidden.set(item,[item.style.getPropertyValue('display'),item.style.getPropertyPriority('display')]);
        item.style.setProperty('display','none','important');
      }else if(hidden.has(item))restoreHidden(item);
    }
  }
  function restoreHidden(item){
    const [value,priority]=hidden.get(item);if(value)item.style.setProperty('display',value,priority);else item.style.removeProperty('display');hidden.delete(item);
  }
  const label='GeckoTube settings';
  function restore(button,original){
    if(button.textContent===label)button.textContent=original;
    button.removeAttribute('data-htg-menu-settings');replaced.delete(button);
  }
  function refresh(){
    for(const [b,original] of replaced)if(!enabled || !b.isConnected || b.textContent!==label)restore(b,original);
    for(const [b,original] of renamed)if(!enabled || !b.isConnected){if(b.textContent==='YouTube Settings')b.textContent=original;renamed.delete(b);}
    for(const item of hidden.keys())if(!enabled || !item.isConnected)restoreHidden(item);
    if(!enabled)return;
    for(const menu of document.querySelectorAll('bottom-sheet-container .bottom-sheet-menu-item')){
      if(!menu.querySelector('a[href="/select_site"]'))continue;
      tidy(menu);
      for(const b of menu.querySelectorAll('ytm-menu-item > button.menu-item-button')){
        if(replaced.has(b))continue;
        if(!/^(open app|open in app|在應用程式中開啟|在应用中打开|打开应用|開啟應用程式)$/i.test(b.textContent.trim()))continue;
        replaced.set(b,b.textContent);b.setAttribute('data-htg-menu-settings','');b.textContent=label;
      }
    }
  }
  window.addEventListener('click',e=>{
    const b=e.target?.closest?.('[data-htg-menu-settings]');
    if(!enabled || !port || !b?.isConnected || !replaced.has(b) || e.isTrusted!==true || e.defaultPrevented || e.button!==0 || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey)return;
    e.preventDefault();e.stopImmediatePropagation();
    try{
      port.postMessage({type:'menu-settings',from:location.href});
      b.closest('bottom-sheet-container')?.querySelector('ytw-scrim button.ytWebScrimHiddenButton')?.click();
    }catch{}
  },true);
  new MutationObserver(refresh).observe(document,{childList:true,subtree:true});
  globalThis.HarmoMenuSettings={configure(m,p){enabled=m.websiteSettings===true;port=p;refresh();},disconnect(){enabled=false;port=null;refresh();}};
})();
