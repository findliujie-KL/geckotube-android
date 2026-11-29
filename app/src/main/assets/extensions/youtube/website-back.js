// Let website search/composer UI consume Back before app browsing/PiP navigation.
(() => {
  if(!['https://m.youtube.com','https://www.youtube.com'].includes(location.origin) || window.top!==window)return;
  let lastEditor=null,lastRoute=location.href;
  const visible=e=>!!e && e.isConnected!==false && e.getBoundingClientRect().width>0 && e.getBoundingClientRect().height>0 && getComputedStyle(e).visibility!=='hidden' && getComputedStyle(e).display!=='none';
  const editable=e=>!!e && (e.isContentEditable || /^(TEXTAREA)$/.test(e.tagName) || (e.tagName==='INPUT' && !/^(button|submit|reset|checkbox|radio|range|file|hidden)$/i.test(e.type||'')));
  const commentScope=e=>e?.closest?.('ytm-commentbox, ytm-comment-simplebox-renderer, ytm-comment-dialog-renderer, ytm-comment-replies-renderer, .comment-dialog, .commentbox');
  function cancelButton(scope,search=false){
    const selectors=search?'button.mobile-topbar-back-arrow, button.ytSearchboxComponentBackButton, button.searchbox-back-button':'.commentbox-cancel-button, .comment-simplebox-cancel, button.cancel-button';
    const known=[...(scope?.querySelectorAll(selectors)||[])].find(visible);if(known)return known;
    return [...(scope?.querySelectorAll('button, [role="button"]')||[])].find(b=>visible(b) && /^(cancel|取消|取消回复|取消回覆)$/i.test((b.getAttribute('aria-label')||b.textContent||'').trim()));
  }
  function onScreen(e){
    if(!visible(e) || e.hidden || e.getAttribute('aria-hidden')==='true' || getComputedStyle(e).opacity==='0')return false;
    const r=e.getBoundingClientRect();return r.bottom>0 && r.right>0 && r.top<window.innerHeight && r.left<window.innerWidth;
  }
  function dismissOverlay(menu){
    const selector=menu?'bottom-sheet-container[role="dialog"], [role="dialog"], ytm-menu-popup-renderer, ytm-dialog-renderer, .ytp-settings-menu':'ytm-engagement-panel';
    const all=[...document.querySelectorAll(selector)].filter(onScreen);
    const overlay=all.filter(p=>!all.some(q=>q!==p && p.contains(q))).at(-1);if(!overlay)return false;
    const dialog=menu?overlay.closest('bottom-sheet-container[role="dialog"], [role="dialog"]'):null;
    const surface=onScreen(dialog)?dialog:overlay;
    const structural='.engagement-panel-section-list-header .close-button button, .engagement-panel-section-list-header button.icon-close, .engagement-panel-section-list-header-wrapper .close-button[role="button"], yt-video-title-header-view-model .ytVideoTitleHeaderViewModelHeaderButton button, .bottom-sheet-header .close-button button, .dialog-header .close-button button';
    let close=[...surface.querySelectorAll(structural)].find(b=>onScreen(b) && (!b.closest('yt-video-title-header-view-model') || /^(close|关闭|關閉)$/i.test(b.getAttribute('aria-label')||'')));
    if(!close)close=[...surface.querySelectorAll('button, [role="button"]')].find(b=>onScreen(b) && /^(close|cancel|dismiss|back|关闭|關閉|取消|返回)$/i.test((b.getAttribute('aria-label')||b.textContent||'').trim()));
    if(!close && menu)close=[...surface.querySelectorAll('ytw-scrim button.ytWebScrimHiddenButton')].find(b=>b.isConnected!==false);
    if(close)close.click();
    else if(menu && overlay.matches('.ytp-settings-menu')){
      const toggle=[...document.querySelectorAll('.ytp-settings-button[aria-expanded="true"]')].find(onScreen);if(toggle)toggle.click();
    }
    // Unknown visible overlays and discard confirmations must not fall through to app exit.
    return true;
  }
  function consume(){
    if(lastRoute!==location.href){lastRoute=location.href;lastEditor=null;}
    if(dismissOverlay(true))return true;
    const active=document.activeElement,header=document.querySelector('ytm-mobile-topbar-renderer');
    const searchInput=[...(header?.querySelectorAll('input:not([type="hidden"])')||[])].find(visible);
    const searchBack=cancelButton(header,true);
    if(searchInput && (searchBack || (editable(active)&&header.contains(active)))){
      if(searchBack)searchBack.click();else {active?.blur?.();searchInput.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',bubbles:true,cancelable:true}));}
      lastEditor=null;return true;
    }
    const candidate=editable(active)&&commentScope(active)?active:
      (visible(lastEditor)&&commentScope(lastEditor)?lastEditor:
       [...document.querySelectorAll('ytm-commentbox textarea, ytm-commentbox [contenteditable="true"], ytm-comment-simplebox-renderer textarea, ytm-comment-simplebox-renderer [contenteditable="true"], ytm-comment-dialog-renderer textarea, .comment-dialog textarea')].find(visible));
    if(candidate){
      lastEditor=candidate;const cancel=cancelButton(commentScope(candidate));
      if(cancel)cancel.click();candidate.blur?.();
      if(!cancel)candidate.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',bubbles:true,cancelable:true}));
      // Leave any website draft-discard confirmation to the user; never submit/clear a draft.
      return true;
    }
    if(editable(active)){active.blur?.();return true;}
    if(dismissOverlay(false))return true;
    return false;
  }
  document.addEventListener('focusin',e=>{if(editable(e.target)&&commentScope(e.target)){lastEditor=e.target;lastRoute=location.href;}},true);
  globalThis.HarmoWebsiteBack={command(m,port){
    if(m.from!==location.href || typeof m.token!=='string')return;
    let handled=true;try{handled=consume();}catch{}
    try{port.postMessage({type:'ui-back-result',token:m.token,from:m.from,handled});}catch{}
  },disconnect(){lastEditor=null;}};
})();
