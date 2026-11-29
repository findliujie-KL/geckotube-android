import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import vm from 'node:vm';
import { YouTubeResolver } from '../shared/src/YouTubeResolver.ts';
const id = 'testVideo01';
const calls = [];
const video = { itag:248, height:1080, mimeType:'video/webm; codecs="vp9"', url:'https://fixture.googlevideo.com/video' };
const audio = { itag:140, mimeType:'audio/mp4', url:'https://fixture.googlevideo.com/audio' };
const transport = { async request(url, options) {
  calls.push({ url, options });
  return calls.length === 1 ? { responseCode:200, result:'{"VISITOR_DATA":"fixture","STS":123}', header:{'set-cookie':['ANON=fixture; Secure']} } :
    { responseCode:200, header:{}, result:JSON.stringify({playabilityStatus:{status:'OK'},videoDetails:{videoId:id,title:'Fixture'},streamingData:{adaptiveFormats:[video,audio]}}) };
} };
await assert.rejects(new YouTubeResolver().resolve(id,1080),/on-device HTTP transport/);
const result = await new YouTubeResolver(transport).resolve(id,1080);
assert.equal(result.video.itag,248); assert.equal(result.audio.itag,140);
assert.equal(calls.length,2); assert.equal(calls[0].options.method,'GET'); assert.equal(calls[1].options.method,'POST');
assert.equal(JSON.parse(calls[1].options.extraData).videoId,id);
assert.ok(calls[1].options.header.Cookie.includes('ANON=fixture'),'anonymous response cookies are passed by the injected transport path');
assert.equal(Object.hasOwn(calls[1].options.header,'Authorization'),false,'resolver never receives signed-in browser credentials');
await assert.rejects(new YouTubeResolver({request:async()=>({responseCode:403,result:'private-response',header:{}})}).resolve(id,1080),/^Error: YouTube returned HTTP 403\.$/);
const root = fileURLToPath(new URL('../',import.meta.url));
execFileSync(process.execPath,['scripts/export-browser.mjs'],{cwd:root,stdio:'pipe'});
const bundle = await readFile(new URL('../generated/browser/harmotube-browser.js',import.meta.url),'utf8');
const page = vm.createContext({}); vm.runInContext(bundle,page);
assert.equal(typeof page.HarmoTubeBrowser.snapshotScript,'function');
assert.equal(typeof page.HarmoTubeBrowser.resumeIntentScript,'function');
for(const script of [page.HarmoTubeBrowser.pauseNative,page.HarmoTubeBrowser.releaseNative,page.HarmoTubeBrowser.installMiniplayer,
 page.HarmoTubeBrowser.snapshotScript(id),page.HarmoTubeBrowser.resumeIntentScript(id),page.HarmoTubeBrowser.miniplayerScript('navigate','https://www.youtube.com/')]) {
  new vm.Script(script);
}
console.log('Portable contracts passed: injected HTTP, no default network dependency, sanitized errors and Android-packagable browser-script syntax. No device or live network used.');
