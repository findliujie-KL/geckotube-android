import assert from 'node:assert/strict';
import vm from 'node:vm';
import {readFileSync} from 'node:fs';
const base=new URL('../app/src/main/assets/extensions/youtube/',import.meta.url);
const js=readFileSync(new URL('you-account-hide.js',base),'utf8');
const css=readFileSync(new URL('you-account-hide.css',base),'utf8');
function fixture(origin='https://m.youtube.com',subframe=false){
 const attrs=new Set(),events={},docEvents={};let tick;
 const root={setAttribute(k){attrs.add(k)},removeAttribute(k){attrs.delete(k)}};
 const location={origin,pathname:'/feed/library'};
 const window={addEventListener:(n,f)=>events[n]=f};window.top=subframe?{}:window;
 const document={documentElement:root,addEventListener:(n,f)=>docEvents[n]=f};
 vm.runInNewContext(js,{location,window,document,setInterval:f=>tick=f});
 return {attrs,location,events,docEvents,tick};
}
const f=fixture();assert.ok(f.attrs.has('data-htg-you-page'));
for(const route of ['/feed/you','/feed/you/','/feed/library/']){f.location.pathname=route;f.tick();assert.ok(f.attrs.has('data-htg-you-page'),route)}
for(const route of ['/','/watch','/feed/history','/feed/subscriptions','/feed/you-other']){f.location.pathname=route;f.tick();assert.equal(f.attrs.has('data-htg-you-page'),false,route)}
f.location.pathname='/feed/you';f.events.popstate();assert.ok(f.attrs.has('data-htg-you-page'));
f.location.pathname='/';f.docEvents['yt-navigate-finish']();assert.equal(f.attrs.size,0);
assert.equal(fixture('https://www.youtube.com').tick,undefined);assert.equal(fixture('https://evil.example').tick,undefined);assert.equal(fixture('https://m.youtube.com',true).tick,undefined);
assert.match(css,/html\[data-htg-you-page\] button-view-model:has\(> a\[href\^="https:\/\/myaccount\.google\.com\/"\]\)/);
assert.match(css,/display:\s*none\s*!important/);
console.log('You-page Google Account action: route scope, SPA navigation, trusted origin and targeted selector passed');

assert.match(css,/ytPageHeaderViewModelFlexibleActions/);
assert.match(css,/ytm-compact-link-renderer:not\(:has\(/);
assert.match(css,/href\^="\/channel\/"\]\[href\*="\/videos"/);
assert.match(css,/href\^="\/feed\/history"/);
assert.match(css,/href\^="\/feed\/playlists"/);
assert.match(css,/grid-auto-flow:\s*column/);
assert.match(css,/grid-template-rows:\s*repeat\(2,\s*max-content\)/);
assert.doesNotMatch(css,/overflow(?:-x)?:\s*(?:hidden|clip)/);
console.log('You-page actions and two-row horizontally scrollable shelf rules passed');
