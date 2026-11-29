// Apply You-page layout only on mobile You; restore the site layout on navigation.
(() => {
  if (location.origin !== 'https://m.youtube.com' || window.top !== window) return;
  function refresh() {
    const root = document.documentElement;
    if (!root) return;
    const path = location.pathname.replace(/\/+$/, '');
    const onYou = path === '/feed/you' || path === '/feed/library';
    if (onYou) root.setAttribute('data-htg-you-page', '');
    else root.removeAttribute('data-htg-you-page');
  }
  refresh();
  document.addEventListener('DOMContentLoaded', refresh);
  window.addEventListener('popstate', refresh);
  document.addEventListener('yt-navigate-finish', refresh);
  setInterval(refresh, 250);
})();
