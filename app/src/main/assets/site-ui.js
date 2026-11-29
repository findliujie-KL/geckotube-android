(() => {
  if (!['https://m.youtube.com','https://www.youtube.com'].includes(location.origin) || window.top !== window || window.HarmoSiteUI) return;
  window.HarmoSiteUI=true;
  const isAppLink = href => {
    try {
      const u=new URL(href,location.href);
      return ['intent:','vnd.youtube:','youtube:'].includes(u.protocol) ||
        (u.hostname==='play.google.com' && u.searchParams.get('id')==='com.google.android.youtube');
    } catch {return false;}
  };
  const hide = element => element.style.setProperty('display','none','important');
  let pending=false;
  const suppress = () => {
    pending=false;
    document.querySelectorAll('ytm-app-install-banner-renderer,ytm-app-promo-renderer,ytm-mobile-app-promo-renderer').forEach(hide);
    document.querySelectorAll('ytm-mobile-topbar-renderer ytm-button-renderer').forEach(button=>{
      const label=(button.textContent || '').replace(/\s+/g,' ').trim();
      if (/^(open app|open in app|use app|在應用程式中開啟|在应用中打开|打开应用|開啟應用程式)$/i.test(label) ||
          Array.from(button.querySelectorAll('a[href]')).some(a=>isAppLink(a.getAttribute('href')))) hide(button);
    });
  };
  new MutationObserver(()=>{if(!pending){pending=true;setTimeout(suppress,100);}}).observe(document,{childList:true,subtree:true});
  suppress();
})();
