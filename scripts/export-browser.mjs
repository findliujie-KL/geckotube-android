import { readFile, mkdir, writeFile } from 'node:fs/promises';
import { stripTypeScriptTypes } from 'node:module';
const load = async name => import('data:text/javascript;base64,' + Buffer.from(stripTypeScriptTypes(await readFile(new URL('../shared/src/' + name + '.ts', import.meta.url), 'utf8'))).toString('base64'));
const policy = await load('PlaybackPolicy');
const guard = await load('BrowserPlaybackGuard');
const mini = await load('BrowserMiniplayer');
const exports = {
  pauseNative: JSON.stringify(guard.NATIVE_PAUSE_SCRIPT),
  releaseNative: JSON.stringify(guard.RELEASE_NATIVE_MARKER_SCRIPT),
  installMiniplayer: JSON.stringify(mini.INSTALL_BROWSER_MINIPLAYER),
  snapshotScript: policy.browserSnapshotScript.toString(),
  resumeIntentScript: guard.resumeIntentScript.toString(),
  miniplayerScript: mini.browserMiniplayerScript.toString()
};
const content = '// Generated from shared/src; load only into an approved YouTube WebView origin.\n' +
  'globalThis.HarmoTubeBrowser = Object.freeze({\n' + Object.entries(exports).map(([key, value]) => key + ': ' + value).join(',\n') + '\n});\n';
const dir = new URL('../generated/browser/', import.meta.url);
await mkdir(dir, { recursive: true });
await writeFile(new URL('harmotube-browser.js', dir), content);
console.log('Exported generated/browser/harmotube-browser.js; no network access or account data used.');
