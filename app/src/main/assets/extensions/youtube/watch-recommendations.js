// Keep the first populated batch of mobile watch recommendations.
(() => {
  if (location.origin !== 'https://m.youtube.com' || window.top !== window) return;
  const marker = 'ytm-continuation-item-renderer';
  const section = 'ytm-item-section-renderer';
  const cards = 'ytm-video-with-context-renderer, ytm-compact-video-renderer, yt-lockup-view-model';
  const excluded = 'ytm-engagement-panel-section-list-renderer, ytm-comments-section-renderer, ytm-comment-section-renderer, ytm-playlist-panel-renderer, [role="dialog"]';

  function limit(list) {
    if (!list || list.closest(excluded)) return;
    const belongs = node => node.closest(section) === list && !node.closest(excluded);
    const markers = Array.from(list.querySelectorAll(marker)).filter(belongs);
    // An empty section may use a continuation to fetch its first batch.
    if (markers.length && Array.from(list.querySelectorAll(cards)).some(belongs)) {
      for (const next of markers) next.remove();
    }
  }

  function scan() {
    if (location.pathname !== '/watch') return;
    for (const next of document.querySelectorAll(marker)) limit(next.closest(section));
  }

  // Mutation callbacks precede viewport intersection notifications. Remove the
  // pagination trigger while preserving the site's cards and scroll container.
  new MutationObserver(records => {
    if (location.pathname !== '/watch') return;
    const lists = new Set();
    for (const record of records) {
      for (const node of record.addedNodes) {
        if (node.nodeType !== 1) continue;
        if (node.matches(marker + ',' + cards) || node.querySelector(cards)) {
          lists.add(node.closest(section));
        }
        for (const next of node.querySelectorAll(marker)) lists.add(next.closest(section));
      }
    }
    for (const list of lists) limit(list);
  }).observe(document, {childList: true, subtree: true});
  document.addEventListener('yt-navigate-finish', scan);
  window.addEventListener('pageshow', scan);
  scan();
})();
