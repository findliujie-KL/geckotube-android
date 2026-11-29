import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import vm from 'node:vm';

const source = readFileSync(new URL('../app/src/main/assets/extensions/youtube/watch-landscape.js', import.meta.url), 'utf8');
const attrs = new Set(), properties = new Map(), events = new Map(), media = new Map();
const root = {
  toggleAttribute(key, on) { if (on) attrs.add(key); else attrs.delete(key); },
  setAttribute: key => attrs.add(key), removeAttribute: key => attrs.delete(key),
  hasAttribute: key => attrs.has(key), matches: () => false,
  style: {
    setProperty: (key, value) => properties.set(key, value),
    getPropertyValue: key => properties.get(key), removeProperty: key => properties.delete(key)
  }
};
let height = 399, queued;
const player = {getBoundingClientRect: () => ({height})};
const window = {scrollY: 0, addEventListener: (key, fn) => events.set(key, fn)};
window.top = window;
const document = {documentElement: root, getElementById: () => player, addEventListener: window.addEventListener};
const location = new URL('https://m.youtube.com/watch?v=video1');
class Observer { observe() {} disconnect() {} }
const api = {window, document, location, URL, ResizeObserver: Observer, MutationObserver: Observer,
  requestAnimationFrame(fn) { queued = fn; return 1; },
  matchMedia(query) {
    const m = {matches: query.includes('height < 600px'), addEventListener() {}};
    media.set(query, m); return m;
  }
};
vm.runInNewContext(source, api);
queued();
const visibleHeader = () => attrs.has('data-gt-show-masthead');
assert.ok(attrs.has('data-gt-short-watch'));
assert.equal(visibleHeader(), false);
assert.equal(properties.get('--gt-short-player-height'), '399px');
window.scrollY = 150; events.get('scroll')();
window.scrollY = 40; events.get('scroll')(); assert.equal(visibleHeader(), false);
window.scrollY = 0; events.get('scroll')(); assert.equal(visibleHeader(), true);
height = 325; events.get('resize')(); queued();
assert.equal(properties.get('--gt-short-player-height'), '325px');
location.search = '?v=video2'; events.get('yt-navigate-finish')(); queued(); assert.equal(visibleHeader(), false);
document.fullscreenElement = player; events.get('fullscreenchange')(); queued();
assert.equal(attrs.has('data-gt-short-watch'), false);
document.fullscreenElement = null; events.get('fullscreenchange')(); queued();
api.HarmoWatchSplit.setClone('video2'); queued();
assert.equal(attrs.has('data-gt-short-watch'), false);
api.HarmoWatchSplit.setClone(''); queued();
location.pathname = '/'; events.get('yt-navigate-finish')(); queued();
assert.equal(attrs.has('data-gt-short-watch'), false);
assert.equal(properties.has('--gt-short-player-height'), false);
console.log('Short landscape watch entry, header return, player resize, navigation, fullscreen and PiP exclusions passed.');
