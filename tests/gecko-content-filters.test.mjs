import assert from 'node:assert/strict';
import vm from 'node:vm';
import {readFileSync} from 'node:fs';
const read=p=>readFileSync(new URL('../'+p,import.meta.url),'utf8');
const source=read('app/src/main/assets/extensions/youtube/content-filters.js');
function fixture(origin='https://m.youtube.com',subframe=false){
 const attrs=new Set(),events={},sent=[];let tick;
 const location={origin,pathname:'/',href:origin+'/'};
 const document={visibilityState:'visible',documentElement:{toggleAttribute:(k,v)=>v?attrs.add(k):attrs.delete(k)},addEventListener:(k,f)=>events[k]=f};
 const window={addEventListener:(k,f)=>events[k]=f};window.top=subframe?{}:window;
 const ctx={location,document,window,URL,Date,setInterval:f=>tick=f};vm.runInNewContext(source,ctx);
 const api=ctx.HarmoContentFilters,port={postMessage:m=>sent.push(m)};
 return {attrs,events,sent,location,document,api,configure:m=>api.configure(m,port),tick:()=>tick(),route:path=>{location.pathname=path;location.href=origin+path;tick();}};
}
{
 const f=fixture();assert(f.attrs.has('data-htg-hide-shorts'));assert(f.attrs.has('data-htg-hide-home-posts'));
 f.configure({hideShorts:false,hideHomePosts:true});assert(!f.attrs.has('data-htg-hide-shorts'));assert(f.attrs.has('data-htg-hide-home-posts'));
 for(const path of ['/watch','/@channel/community','/feed/subscriptions','/feed/you']){f.route(path);assert(!f.attrs.has('data-htg-hide-home-posts'));}
 f.route('/');assert(f.attrs.has('data-htg-hide-home-posts'));
 f.configure({hideShorts:true,hideHomePosts:false});assert(f.attrs.has('data-htg-hide-shorts'));assert(!f.attrs.has('data-htg-hide-home-posts'));
 f.route('/shorts/abcdefghijk');assert.equal(f.sent.length,1);assert.equal(f.sent[0].type,'content-filter-home');f.tick();assert.equal(f.sent.length,1,'deduplicate route retries');
 assert.equal(f.location.pathname,'/shorts/abcdefghijk','never navigate the source document directly');
 f.api.disconnect();f.tick();assert.equal(f.sent.length,1);
}
{
 const f=fixture();f.configure({});f.document.visibilityState='hidden';f.route('/shorts/abcdefghijk');assert.equal(f.sent.length,0);
 f.document.visibilityState='visible';f.tick();assert.equal(f.sent.length,1);
}
for(const enabled of [true,false])for(const target of ['/shorts/abcdefghijk','/watch?v=abcdefghijk','https://evil.example/shorts/abcdefghijk']){
 const f=fixture();f.configure({hideShorts:enabled});let prevented=false;
 f.events.click({isTrusted:true,button:0,target:{closest:()=>({href:new URL(target,f.location.href).href,hasAttribute:()=>false})},preventDefault(){prevented=true},stopImmediatePropagation(){}});
 assert.equal(prevented,enabled&&target.startsWith('/shorts/'));assert.equal(f.sent.length,prevented?1:0);
}
for(const [origin,subframe] of [['https://evil.example',false],['https://www.youtube.com',false],['https://m.youtube.com',true]])assert.equal(fixture(origin,subframe).api,undefined);
const css=read('app/src/main/assets/extensions/youtube/content-filters.css');
assert(css.includes(':has(.pivot-shorts)'));assert(css.includes('ytm-backstage-post-thread-renderer'));assert(css.includes('ytm-rich-section-renderer:has('));
assert.doesNotMatch(source,/\.play\(|\.pause\(|location\.(?:replace|assign)\(/);
console.log('Content filters: default-on independent toggles, scoped routes, reversible markers, Shorts interception, hidden-session guard and retry dedup passed');
