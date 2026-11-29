// Carry only the selected card's small image across the internal tab switch.
(() => {
  if (window.top !== window || location.origin !== 'https://m.youtube.com') return;
  const card = 'yt-lockup-view-model,ytm-rich-item-renderer,ytm-video-with-context-renderer,ytm-compact-video-renderer';
  let ticket, timer, frameVideo, callback, lastBox;
  function describe(anchor) {
    const img = anchor.querySelector('img') || anchor.closest(card)?.querySelector('a[href*="/watch"] img');
    if (!img?.naturalWidth || !img.complete) return null;
    const b = img.getBoundingClientRect();
    return {x:b.x, y:b.y, width:b.width, height:b.height, viewportWidth:innerWidth, thumbnail:img.currentSrc};
  }
  function clear() {
    clearInterval(timer);
    frameVideo?.cancelVideoFrameCallback?.(callback);
    frameVideo = null; ticket = null; lastBox = '';
  }
  function configure(id, port, nativeOwner) {
    if (id && ticket === id) return;
    clear();
    if (!id || new URL(location.href).searchParams.get('v') !== id) return;
    ticket = id;
    function send(event, region) {
      try {port.postMessage(region ? {type:'watch-poster',id,event,region} : {type:'watch-poster',id,event});} catch {}
    }
    function end(event) { if (ticket === id) {send(event); clear();} }
    function check() {
      if (ticket !== id) return;
      if (document.hidden || new URL(location.href).searchParams.get('v') !== id) {end('cancel'); return;}
      const player = document.getElementById('movie_player');
      if (document.querySelector('ytm-player-error-message-renderer,.ytp-error-content')?.getBoundingClientRect().height > 0) {end('cancel'); return;}
      const rect = player?.getBoundingClientRect();
      if (rect?.width > 0 && rect.height > 0) {
        const region = {x:rect.x, y:rect.y, width:rect.width, height:rect.height, viewportWidth:innerWidth};
        const key = JSON.stringify(region);
        if (key !== lastBox) {lastBox = key; send('layout', region);}
      }
      const v = player?.querySelector('video');
      if (!v || nativeOwner()) return;
      if (v.error) {end('cancel'); return;}
      if (frameVideo === v) return;
      frameVideo?.cancelVideoFrameCallback?.(callback);
      frameVideo = v;
      if (v.videoWidth && v.readyState >= 2 && v.getVideoPlaybackQuality?.().totalVideoFrames > 0 && !v.paused) {end('frame'); return;}
      if (v.requestVideoFrameCallback) {
        callback = v.requestVideoFrameCallback(() => {
          frameVideo = null;
          if (ticket === id && !nativeOwner() && player.querySelector('video') === v) end('frame');
        });
      } else if (v.readyState >= 2 && v.videoWidth) end('frame');
      else frameVideo = null;
    }
    timer = setInterval(check, 100);
    check();
  }
  window.addEventListener('pagehide', clear);
  globalThis.GeckoTubePoster = {describe, configure, clear};
})();
