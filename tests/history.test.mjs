// Run with Node 24+: node tests/history.test.mjs
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { stripTypeScriptTypes } from 'node:module';
import vm from 'node:vm';

const source = await readFile(new URL('../shared/src/YouTubeHistory.ts', import.meta.url), 'utf8');
const code = stripTypeScriptTypes(source.replace(/^import .*webview.*\r?\n/m, ''));
const { YouTubeHistory } = await import('data:text/javascript;base64,' + Buffer.from(code).toString('base64'));
let now = 0;
const realNow = Date.now;
Date.now = () => now;
let token = 0;
let response = 'accepted';
const batches = [];
const messages = [];
const controller = {
  async runJavaScript(script) {
    const match = /const ranges = (\[.*\]);/.exec(script);
    if (match) {
      token = Number(/token:(\d+)/.exec(script)[1]);
      batches.push(JSON.parse(match[1]));
    }
    return JSON.stringify(JSON.stringify({ token, done: true, status: response }));
  }
};
const settle = () => new Promise(resolve => setImmediate(resolve));
const tick = (history, time, position, active = true, id = 'testVideo01') => {
  now = time;
  history.sample(id, position, active);
};
try {
  const history = new YouTubeHistory(controller, message => messages.push(message));
  history.setEnabled(true);
  tick(history, 0, 10);
  tick(history, 1000, 11);
  tick(history, 2000, 12);
  tick(history, 3000, 100); // seek: 12..100 must never count as watched
  await settle();
  assert.deepEqual(batches.shift(), [{ start: 10, end: 12 }]);
  tick(history, 4000, 101);
  tick(history, 5000, 102);
  tick(history, 6000, 102, false); // pause flushes the final measured segment
  await settle();
  assert.deepEqual(batches.shift(), [{ start: 100, end: 102 }]);
  tick(history, 10000, 102, false);
  assert.equal(batches.length, 0, 'paused time is not reported');
  history.setEnabled(false);
  tick(history, 11000, 103);
  tick(history, 15000, 107);
  history.stop();
  await settle();
  assert.equal(batches.length, 0, 'disabled history sends no reports');

  history.setEnabled(true);
  response = 'page-not-ready';
  tick(history, 20000, 20);
  tick(history, 21000, 21);
  tick(history, 23000, 23);
  await settle();
  assert.deepEqual(batches.shift(), [{ start: 20, end: 23 }]);
  response = 'accepted';
  tick(history, 26000, 26);
  await settle();
  assert.deepEqual(batches.shift(), [{ start: 20, end: 26 }],
    'reports retry after page metadata becomes ready');
  assert(messages.some(message => message.includes('sent to YouTube')));
  console.log('History tests passed: watched intervals, seek gaps, pause, disabled setting, retry.');
} finally { Date.now = realNow; }

// Execute the real page bridge after SPA navigation, rather than mocking its result.
const requests = [];
let account = '0';
const tracking = { videostatsPlaybackUrl: { baseUrl: 'https://www.youtube.com/api/stats/playback?test=1' },
  videostatsWatchtimeUrl: { baseUrl: 'https://www.youtube.com/api/stats/watchtime?test=1' } };
let pageResponse = { videoDetails: { videoId: 'testVideo01' }, playbackTracking: tracking };
const page = vm.createContext({ URL, AbortController, Uint8Array, crypto: globalThis.crypto, setTimeout, clearTimeout, Date,
  location: new URL('https://www.youtube.com/watch?v=testVideo01'),
  document: { getElementById: () => ({ getPlayerResponse: () => pageResponse }) },
  window: { ytcfg: { get: key => key === 'LOGGED_IN' ? true : account } },
  fetch: async url => { requests.push(new URL(url)); return { ok: true }; } });
const live = new YouTubeHistory({ async runJavaScript(script) { return vm.runInContext(script, page); } }, () => {});
live.setEnabled(true);
await live.rememberForPiP('testVideo01');
page.location = new URL('https://www.youtube.com/');
pageResponse = undefined;
await live.send('testVideo01', 14, [{ start: 10, end: 14 }]);
assert.equal(requests.length, 2, 'PiP reports continue using page-local metadata after SPA navigation');
assert.equal(requests[1].searchParams.get('st'), '10.000');
assert.equal(requests[1].searchParams.get('et'), '14.000');
account = '1';
await live.send('testVideo01', 15, [{ start: 14, end: 15 }]);
assert.equal(requests.length, 2, 'cached history metadata cannot cross YouTube account selection');
account = '0';
page.window.__foldPiPHistory.at = Date.now() - 7200001;
await live.send('testVideo01', 15, [{ start: 14, end: 15 }]);
assert.equal(requests.length, 2, 'expired history metadata is rejected');
live.setEnabled(false);
assert.equal(page.window.__foldPiPHistory, null);
console.log('PiP history bridge tests passed: SPA navigation, exact intervals, account isolation, expiry and disable cleanup.');
