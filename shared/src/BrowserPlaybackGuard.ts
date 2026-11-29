// The website owns its player state; suspending only HTML media can leave YouTube buffering forever.
export const NATIVE_PAUSE_SCRIPT: string = `(() => {
  window.__foldNative = true;
  const pause = () => {
    const p=document.getElementById('movie_player');
    if (p) {
      p.setAttribute('data-fold-native-playback','true');
      try { if (p.getPlayerState?.() !== 2) p.pauseVideo?.(); } catch (_) {}
    }
    document.querySelectorAll('video,audio').forEach(v => { if (!v.paused) v.pause(); });
  };
  window.__foldPauseNativeMedia = pause;
  if (!window.__foldPauseGuard) {
    window.__foldPauseGuard = () => { if (window.__foldNative) window.__foldPauseNativeMedia?.(); };
    document.addEventListener('play',window.__foldPauseGuard,true);
    document.addEventListener('playing',window.__foldPauseGuard,true);
  }
  if (!document.getElementById('foldtube-native-playback-style')) {
    const style=document.createElement('style');
    style.id='foldtube-native-playback-style';
    style.textContent='.html5-video-player[data-fold-native-playback="true"] .ytp-spinner {display:none!important;}';
    (document.head || document.documentElement).appendChild(style);
  }
  pause();
})()`;

export const RELEASE_NATIVE_MARKER_SCRIPT: string = `(() => {
  window.__foldNative = false;
  document.querySelectorAll('[data-fold-native-playback]').forEach(p => p.removeAttribute('data-fold-native-playback'));
})()`;

// Arming a future Play action must never pause, seek, mute or start the current video.
export function resumeIntentScript(id: string): string {
  return `(() => {
    window.__foldResumeId = '${id}';
    window.__foldNativeResumeRequest = null;
    if (window.__foldResumeGuard) return;
    window.__foldResumeGuard = e => {
      const video=document.querySelector('video.html5-main-video'), p=document.getElementById('movie_player');
      const pageId=new URL(location.href).searchParams.get('v');
      if (!video || window.__foldNative || !window.__foldResumeId || pageId!==window.__foldResumeId ||
          p?.getPlayerResponse?.()?.videoDetails?.videoId!==pageId || e.target!==video || p.classList.contains('ad-showing')) return;
      const position=!video.ended && Number.isFinite(video.currentTime) ? video.currentTime : 0;
      window.__foldNative=true;
      video.pause();
      window.__foldNativeResumeRequest={id:pageId,position};
    };
    document.addEventListener('play',window.__foldResumeGuard,true);
    window.__foldResumeIntentGuard = e => {
      const target=e.target;
      const keyboard=e.type==='keydown' && (e.key==='k' || e.key===' ') && !target.closest('input,textarea,[contenteditable="true"]');
      const button=e.type==='click' && target.closest('.ytp-large-play-button,.ytp-play-button,video.html5-main-video');
      const p=document.getElementById('movie_player');
      if ((!keyboard && !button) || !p || ![2,5,0].includes(p.getPlayerState?.()) || !window.__foldResumeId) return;
      const before=window.__foldNativeResumeRequest;
      window.__foldResumeGuard({target:document.querySelector('video.html5-main-video')});
      if (window.__foldNativeResumeRequest!==before) { e.preventDefault(); e.stopImmediatePropagation(); }
    };
    document.addEventListener('click',window.__foldResumeIntentGuard,true);
    document.addEventListener('keydown',window.__foldResumeIntentGuard,true);
  })()`;
}
