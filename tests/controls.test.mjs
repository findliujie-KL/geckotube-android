// Run with Node 24+: node tests/controls.test.mjs
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { stripTypeScriptTypes } from 'node:module';
import vm from 'node:vm';

async function service(name) {
  const source = await readFile(new URL('../shared/src/' + name + '.ts', import.meta.url), 'utf8');
  return import('data:text/javascript;base64,' + Buffer.from(stripTypeScriptTypes(source)).toString('base64'));
}
const { NATIVE_PAUSE_SCRIPT, RELEASE_NATIVE_MARKER_SCRIPT } = await service('BrowserPlaybackGuard');
let state = 3; // YouTube buffering while its underlying HTML media was suspended.
let pauses = 0;
const attributes = new Map();
const handlers = new Map();
const styles = new Map();
const media = { paused: false, pause() { this.paused = true; } };
const player = { setAttribute: (k, v) => attributes.set(k, v), removeAttribute: k => attributes.delete(k),
  getPlayerState: () => state, pauseVideo() { state = 2; pauses++; } };
const page = vm.createContext({ window: {}, document: {
  getElementById: id => id === 'movie_player' ? player : styles.get(id),
  querySelectorAll: selector => selector === 'video,audio' ? [media] : attributes.size ? [player] : [],
  addEventListener: (name, fn) => handlers.set(name, fn), createElement: () => ({}),
  head: { appendChild: element => styles.set(element.id, element) }
} });
vm.runInContext(NATIVE_PAUSE_SCRIPT, page);
assert.equal(state, 2, 'YouTube itself must be paused, not left buffering');
assert.equal(media.paused, true);
assert.equal(attributes.get('data-fold-native-playback'), 'true');
assert.match(styles.get('foldtube-native-playback-style').textContent, /\[data-fold-native-playback="true"\] \.ytp-spinner/,
  'spinner suppression is scoped to native ownership');
vm.runInContext(NATIVE_PAUSE_SCRIPT, page);
assert.equal(pauses, 1, 'repeated guard ticks do not re-pause an already paused website player');
assert.equal(handlers.size, 2);
state = 1; media.paused = false; handlers.get('play')();
assert.equal(state, 2, 'browser play attempts cannot produce a second soundtrack');
vm.runInContext(RELEASE_NATIVE_MARKER_SCRIPT, page);
assert.equal(attributes.size, 0, 'real browser buffering UI is restored on handoff');
state = 3; media.paused = false; handlers.get('playing')();
assert.equal(state, 3, 'native guard leaves real browser buffering untouched after release');
assert.equal(media.paused, false);
console.log('Browser player pause, scoped spinner suppression and handoff cleanup tests passed.');
