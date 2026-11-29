// Adapt YouTube's watch panels; its close, replies and Back actions stay site-owned.
(() => {
  if (location.origin !== 'https://m.youtube.com' || window.top !== window) return;
  const comments = 'ytm-engagement-panel:has(.engagement-panel-comments-section)';
  const description = 'ytm-engagement-panel:has(.video-description-ep-identifier)';
  const portrait = matchMedia('(orientation: portrait)');
  const wide = matchMedia('(orientation: landscape) and (min-width: 760px) and (min-height: 600px)');
  let videoId = '', saved = 0, restoring = false, open = false, frame = 0;
  let player, rail, dockedPanel;
  const resize = new ResizeObserver(queue);
  function remember() {
    if (!open && !restoring && rail?.clientHeight && rail.scrollHeight > rail.clientHeight)
      saved = rail.scrollTop;
  }
  function update() {
    frame = 0;
    const root = document.documentElement;
    if (!root) return;
    const id = location.pathname === '/watch' ? new URL(location.href).searchParams.get('v') : '';
    if (id !== videoId) {
      videoId = id; saved = 0; open = false; restoring = false;
    }
    const active = !!id && root.hasAttribute('data-htg-unfolded-watch') &&
      !document.fullscreenElement && !root.matches('[data-htg-browse-pip],[data-htg-native-browse],.harmotube-miniplayer');
    const currentRail = active && wide.matches ? document.querySelector('[data-htg-watch-rail]') : null;
    if (rail !== currentRail) {
      rail?.removeEventListener('scroll', remember);
      rail = currentRail;
      rail?.addEventListener('scroll', remember, {passive:true});
    }
    const adaptDescription = portrait.matches || (wide.matches && root.hasAttribute('data-htg-watch-split'));
    const panelSelector = adaptDescription ? comments + ',' + description : comments;
    const panel = active && [...document.querySelectorAll(panelSelector)].find(el =>
      !el.hidden && el.getAttribute('aria-hidden') !== 'true' &&
      getComputedStyle(el).visibility === 'visible' && el.getClientRects().length);
    const nextPlayer = panel ? document.getElementById('player-container-id') : null;
    if (player !== nextPlayer) {
      resize.disconnect(); player = nextPlayer;
      if (player) resize.observe(player);
    }
    const shown = !!(panel && player);
    if (shown && !open) remember();
    if (open && !shown) restoring = active && wide.matches;
    open = shown;
    const nextPanel = shown ? panel : null;
    if (dockedPanel !== nextPanel) {
      dockedPanel?.removeAttribute('data-gt-docked-panel');
      dockedPanel = nextPanel;
      dockedPanel?.setAttribute('data-gt-docked-panel', '');
    }
    const portraitDetails = shown && portrait.matches && panel.matches(description);
    root.toggleAttribute('data-gt-portrait-details', portraitDetails);
    root.toggleAttribute('data-gt-watch-panel', shown && !portraitDetails);
    if (shown) {
      // The mobile site may expose no theme tokens. Use its rendered surface
      // so the sticky header stays opaque and matches the site's text color.
      const pageBackground = [root, document.body].filter(Boolean)
        .map(el => getComputedStyle(el).backgroundColor)
        .find(color => color !== 'transparent' && color !== 'rgba(0, 0, 0, 0)');
      if (pageBackground) root.style.setProperty('--gt-panel-background', pageBackground);
      else root.style.removeProperty('--gt-panel-background');
      const top = wide.matches ? player.getBoundingClientRect().top : player.getBoundingClientRect().bottom;
      root.style.setProperty('--gt-panel-top', Math.max(0, top) + 'px');
    } else {
      root.style.removeProperty('--gt-panel-top');
      root.style.removeProperty('--gt-panel-background');
      if (!active || !wide.matches) restoring = false;
      if (restoring && rail?.clientHeight && rail.scrollHeight - rail.clientHeight >= saved - 1) {
        rail.scrollTop = saved;
        restoring = false;
      }
    }
  }
  function queue() { if (!frame) frame = requestAnimationFrame(update); }
  const changes = new MutationObserver(records => {
    if (!videoId && location.pathname !== '/watch') return;
    if (records.some(r => r.type === 'childList' || r.target === document.documentElement ||
        r.target.matches('ytm-engagement-panel,panel-container,[data-htg-watch-rail]'))) queue();
  });
  changes.observe(document, {subtree:true, childList:true, attributes:true,
    attributeFilter:['hidden','aria-hidden','class','dark','darker-dark-theme','data-theme','visibility','data-htg-unfolded-watch','data-htg-watch-split','data-htg-watch-rail','data-htg-browse-pip','data-htg-native-browse']});
  for (const event of ['resize','pageshow','popstate']) window.addEventListener(event, queue);
  for (const event of ['yt-navigate-finish','fullscreenchange']) document.addEventListener(event, queue);
  matchMedia('(prefers-color-scheme: dark)').addEventListener('change', queue);
  queue();
})();
