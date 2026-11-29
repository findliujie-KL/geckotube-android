/* Extend the site's own automatic Home continuation into the read-ahead zone.
   Its spinner, document height and the retained feed's scroll position stay in place. */
(() => {
  if (window.top !== window || !['https://m.youtube.com', 'https://www.youtube.com'].includes(location.origin)) return;
  const attribute = 'data-geckotube-home-ahead';
  let sheet, selected = false, network = 'normal', scheduled = false;
  globalThis.GeckoTubeHomeAhead = {select(value, policy = 'normal') {
    if (value !== selected || policy !== network) {selected = value; network = policy; update();}
  }};
  const imageSelector = 'a[href*="/watch"] img';
  function loadArtwork(img) {
    if (img.currentSrc || img.hasAttribute('src') || img.hasAttribute('srcset') || !img.closest('ytm-rich-grid-renderer')) return;
    const host = img.closest('yt-lockup-view-model');
    const data = (host?.wrappedJSObject || host)?.data;
    const sources = data?.contentImage?.thumbnailViewModel?.image?.sources;
    if (!Array.isArray(sources)) return;
    const width = img.getBoundingClientRect().width * devicePixelRatio;
    let source = sources[sources.length-1];
    for (let i = 0; i < sources.length; i++) if (sources[i].width >= width) {source = sources[i]; break;}
    try {
      const url = new URL(source.url);
      if (url.protocol !== 'https:' || !/^(?:[a-z0-9-]+\.)*ytimg\.com$/.test(url.hostname)) return;
      img.src = url.href;
    } catch {}
  }
  // Find the visible row by hit testing, then walk forward a bounded number of siblings.
  // A retained feed can contain thousands of old cards; none need a layout read here.
  function warmRows(budget) {
    if (!selected || network === 'save' || document.hidden || navigator.connection?.saveData || location.pathname !== '/') return;
    const grid = document.querySelector('ytm-browse .rich-grid-renderer-contents');
    if (!grid) return;
    let item;
    for (const y of [0.2, 0.5, 0.8]) {
      const hit = document.elementFromPoint(innerWidth / 2, innerHeight * y)?.closest('ytm-rich-item-renderer');
      if (hit?.parentElement === grid) {item = hit; break;}
    }
    if (!item && scrollY < innerHeight) item = grid.firstElementChild;
    const limit = innerHeight * (budget === 'normal' ? 3.4 : 2);
    for (let i = 0; item && i < 36; i++, item = item.nextElementSibling) {
      const b = item.getBoundingClientRect();
      if (b.top > limit) break;
      if (b.width && b.bottom > 0) {
        const img = item.querySelector(imageSelector);
        if (img) loadArtwork(img);
      }
    }
  }
  function scrollWarm() {
    if (scheduled || !document.documentElement?.hasAttribute(attribute)) return;
    scheduled = true;
    requestAnimationFrame(() => {scheduled = false; warmRows(document.documentElement.getAttribute(attribute));});
  }
  function update() {
    const root = document.documentElement;
    const visible = selected && network !== 'save' && document.visibilityState === 'visible' && !navigator.connection?.saveData;
    const home = visible && location.origin === 'https://m.youtube.com' && location.pathname === '/' &&
      !new URLSearchParams(location.search).has('v') && !document.querySelector('input[type="search"]:focus');
    if (root && home) {
      if (!sheet) {
        sheet = document.createElement('style');
        sheet.textContent = `
          html[${attribute}] ytm-browse .rich-grid-renderer-contents > ytm-continuation-item-renderer:has(> .spinner:only-child) {
            box-sizing: content-box !important;
            margin-top: calc(-1 * var(--geckotube-ahead)) !important;
            padding-top: var(--geckotube-ahead) !important;
            pointer-events: none;
          }
          html[${attribute}="normal"] { --geckotube-ahead: 240vh; }
          html[${attribute}="limited"] { --geckotube-ahead: 100vh; }`;
        root.appendChild(sheet);
      }
      const limited = network === 'metered' || navigator.connection?.type === 'cellular' || /(^|-)2g$|^3g$/.test(navigator.connection?.effectiveType || '');
      const budget = limited ? 'limited' : 'normal';
      if (root.getAttribute(attribute) !== budget) root.setAttribute(attribute, budget);
      warmRows(budget);
    } else root?.removeAttribute(attribute);
    if (!visible) return;
    const screens = home && root?.getAttribute(attribute) === 'normal' ? 3.4 : 2;
    let remaining = 12;
    for (const img of document.querySelectorAll('img[loading="lazy"]')) {
      const box = img.getBoundingClientRect();
      if (box.width <= 0 || box.height <= 0 || box.bottom < 0 || box.top > innerHeight * screens || box.right < 0 || box.left > innerWidth) continue;
      img.loading = 'eager';
      if (--remaining === 0) break;
    }
  }
  document.addEventListener('visibilitychange', update);
  document.addEventListener('yt-navigate-finish', update);
  window.addEventListener('pageshow', update);
  window.addEventListener('scroll', scrollWarm, {passive:true});
  setInterval(update, 1000);
})();
