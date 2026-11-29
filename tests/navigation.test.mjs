// Run with Node 24+: node tests/navigation.test.mjs
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { stripTypeScriptTypes } from 'node:module';

const source = await readFile(new URL('../shared/src/PlaybackNavigation.ts', import.meta.url), 'utf8');
const code = stripTypeScriptTypes(source);
const { backAction } = await import('data:text/javascript;base64,' + Buffer.from(code).toString('base64'));
const base = { settings: false, details: false, fullscreen: false, native: false, browsingPiP: false, canBack: false, videoPage: false };
const actions = [];
const state = { ...base, native: true, fullscreen: true, videoPage: true };
actions.push(backAction(state));
state.fullscreen = false;
actions.push(backAction(state));
state.browsingPiP = true;
actions.push(backAction(state));
assert.deepEqual(actions, ['fullscreen', 'browse', 'stay'], 'repeated Back must never minimize ongoing native playback');
assert.equal(backAction({ ...state, canBack: true }), 'history', 'browser history remains available during PiP');
assert.equal(backAction({ ...state, settings: true }), 'settings', 'Back dismisses settings before changing playback');
assert.equal(backAction({ ...state, details: true, fullscreen: true }), 'details', 'Back dismisses details before full-screen exit');
assert.equal(backAction({ ...base, videoPage: true }), 'stay', 'a browser video at the history root stays in the app');
assert.equal(backAction({ ...base, canBack: true }), 'history');
assert.equal(backAction(base), 'default', 'ordinary root browsing retains normal system behavior');
console.log('Back navigation scenarios passed: sheets, full screen, native/PiP, browser history and video root.');
