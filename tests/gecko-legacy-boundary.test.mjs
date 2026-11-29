import assert from 'node:assert/strict';
import {readFileSync,readdirSync} from 'node:fs';
const root=new URL('../app/src/main/java/com/harmotube/android/',import.meta.url);
const read=name=>readFileSync(new URL(name,root),'utf8');
for(const name of readdirSync(root).filter(n=>n.endsWith('.kt') && n!=='LegacyMiniIntegration.kt')) {
 const source=read(name);
 assert.doesNotMatch(source,/com\.harmotube\.android\.legacy\./,`${name} must use the optional contract, not the legacy implementation`);
 assert.doesNotMatch(source,/BrowserMiniPolicy|MiniWindowPolicy/,`${name} must use shared policies`);
}
for(const name of ['BrowserPlaybackPolicy.kt','VideoSwipePolicy.kt','RetainedHomeTabs.kt'])
 assert.doesNotMatch(read(name),/LegacyMini|legacy\./,`${name} survives legacy deletion`);
assert.match(read('LegacyMiniIntegration.kt'),/fun create[\s\S]*LegacyMiniPlayer\.Disabled/);
assert.match(read('MainActivity.kt'),/mini:LegacyMiniPlayer/);
assert.match(read('HdrBridge.kt'),/onPresentationState\?\.invoke/,'fallback PiP status remains shared');
const presentation=readFileSync(new URL('../app/src/main/assets/extensions/youtube/browser-video-presentation.js',import.meta.url),'utf8');
assert.doesNotMatch(presentation,/HarmoLegacy|setBrowseHandler|mini-browse|browse-result|addEventListener\('click'/);
console.log('Legacy boundary: single construction point, shared policies and independent fallback presentation passed');
