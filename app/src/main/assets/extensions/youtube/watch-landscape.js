// Mark the existing watch sections in place so YouTube retains navigation and playback ownership.
(() => {
  if (location.origin !== 'https://m.youtube.com' || window.top !== window) return;
  const wide = matchMedia('(orientation: landscape) and (min-width: 760px) and (min-height: 600px)');
  const unfolded = matchMedia('(min-width: 600px) and (min-height: 600px)');
  const railAttr = 'data-htg-watch-rail', mainAttr = 'data-htg-watch-main';
  const splitAttr = 'data-htg-watch-split';
  const cardSelector = 'ytm-video-with-context-renderer, ytm-compact-video-renderer, yt-lockup-view-model';
  const excluded = 'ytm-playlist-panel-renderer, ytm-engagement-panel-section-list-renderer, ytm-horizontal-card-list-renderer, [role="dialog"]';
  let rail, main, frame = 0, cloneId = '';
  const shortLandscape = matchMedia('(orientation: landscape) and (height < 600px)');
  let shortVideo = '', scrolledAway = false, shortPlayer = null;
  const playerResize = new ResizeObserver(queue);

  function updateShortHeader() {
    if (!shortVideo) return;
    const root = document.documentElement;
    if (window.scrollY > 8) {
      scrolledAway = true;
      root.removeAttribute('data-gt-show-masthead');
    } else if (scrolledAway && window.scrollY <= 1) {
      scrolledAway = false;
      root.setAttribute('data-gt-show-masthead', '');
    }
  }

  function updateShortWatch(root, id) {
    const activeId = shortLandscape.matches && location.pathname === '/watch' &&
      id !== cloneId && !document.fullscreenElement &&
      !root.matches('[data-htg-browse-pip],[data-htg-native-browse],.harmotube-miniplayer') ? id || '' : '';
    if (shortVideo !== activeId) {
      shortVideo = activeId;
      scrolledAway = false;
      root.removeAttribute('data-gt-show-masthead');
    }
    const player = shortVideo ? document.getElementById('player-container-id') : null;
    if (shortPlayer !== player) {
      playerResize.disconnect();
      shortPlayer = player;
      if (player) playerResize.observe(player);
    }
    const height = player?.getBoundingClientRect().height;
    root.toggleAttribute('data-gt-short-watch', !!shortVideo && height > 0);
    if (height > 0) {
      const value = height + 'px';
      if (root.style.getPropertyValue('--gt-short-player-height') !== value)
        root.style.setProperty('--gt-short-player-height', value);
    } else root.style.removeProperty('--gt-short-player-height');
    updateShortHeader();
  }

  function clear() {
    rail?.removeAttribute(railAttr);
    rail?.style.removeProperty('--htg-rail-top');
    main?.removeAttribute(mainAttr);
    document.documentElement?.removeAttribute(splitAttr);
    rail = main = null;
  }
  function layout() {
    frame = 0;
    const root = document.documentElement;
    const id = new URL(location.href).searchParams.get('v');
    if (root) updateShortWatch(root, id);
    root?.toggleAttribute('data-htg-unfolded-watch', unfolded.matches && location.pathname === '/watch' && !!id && id !== cloneId);
    if (!root || !wide.matches || location.pathname !== '/watch' || !id || id === cloneId ||
        screen.orientation?.type.startsWith('portrait') || document.fullscreenElement ||
        root.matches('[data-htg-browse-pip], [data-htg-native-browse], .harmotube-miniplayer')) {
      clear(); return;
    }
    const metadata = document.querySelector('ytm-slim-video-metadata-section-renderer');
    const player = document.getElementById('player-container-id');
    if (!metadata || !player) { clear(); return; }
    const card = Array.from(document.querySelectorAll(cardSelector)).find(node =>
      !node.closest(excluded) && (metadata.compareDocumentPosition(node) & Node.DOCUMENT_POSITION_FOLLOWING));
    const list = card?.closest('ytm-item-section-renderer');
    if (!list || list.contains(metadata)) { clear(); return; }
    let left = metadata.parentElement;
    while (left && !left.contains(list)) left = left.parentElement;
    if (!left || left.matches('html, body, ytm-app')) { clear(); return; }
    if (list !== rail || left !== main) {
      clear(); rail = list; main = left;
      rail.setAttribute(railAttr, ''); main.setAttribute(mainAttr, '');
    }
    root.setAttribute(splitAttr, '');
    const top = Math.max(0, Math.min(80, player.getBoundingClientRect().top));
    const offset = top + 'px';
    if (rail.style.getPropertyValue('--htg-rail-top') !== offset) rail.style.setProperty('--htg-rail-top', offset);
  }
  function queue() { if (!frame) frame = requestAnimationFrame(layout); }
  function onTreeChange() { if (rail || shortVideo || ((wide.matches || shortLandscape.matches) && location.pathname === '/watch') ||
      (document.documentElement?.hasAttribute('data-htg-unfolded-watch') && location.pathname !== '/watch')) queue(); }
  new MutationObserver(onTreeChange).observe(document, {childList:true, subtree:true});
  function observeRoot() {
    if (!document.documentElement) return;
    new MutationObserver(queue).observe(document.documentElement, {attributes:true,
      attributeFilter:['data-htg-browse-pip','data-htg-native-browse','class']});
  }
  if (document.documentElement) observeRoot();
  else document.addEventListener('DOMContentLoaded', observeRoot, {once:true});
  window.addEventListener('scroll', updateShortHeader, {passive:true});
  shortLandscape.addEventListener('change', queue);
  unfolded.addEventListener('change', queue);
  wide.addEventListener('change', queue);
  for (const event of ['yt-navigate-finish','fullscreenchange']) document.addEventListener(event, queue);
  for (const event of ['resize','popstate','pageshow']) window.addEventListener(event, queue);
  globalThis.HarmoWatchSplit = { setClone(id) { if (cloneId !== id) { cloneId = id; queue(); } } };
  queue();
})();
