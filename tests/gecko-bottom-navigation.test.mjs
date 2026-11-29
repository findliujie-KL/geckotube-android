import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import vm from 'node:vm';
const source=readFileSync(new URL('../app/src/main/assets/extensions/youtube/bottom-navigation.js',import.meta.url),'utf8');
function fixture({origin='https://m.youtube.com',subframe=false,path='/',disabled=false,managed=false}={}){
 let time=1000,refresh,observer,nextFrame=0;const frames=new Map();
 const events={},docEvents={},rootClasses=new Set(),root={scrollTop:0,classList:{contains:x=>rootClasses.has(x)}};
 const makeBar=()=>{const classes=new Set(),attrs=new Map();return {classes,attrs,inert:false,isConnected:true,classList:{contains:x=>classes.has(x),add(...xs){xs.forEach(x=>classes.add(x))},remove(...xs){xs.forEach(x=>classes.delete(x))},toggle(x,on){if(on)classes.add(x);else classes.delete(x)}},getAttribute:x=>attrs.get(x)??null,setAttribute:(x,v)=>attrs.set(x,v),removeAttribute:x=>attrs.delete(x)}};
 let bar=makeBar();if(disabled){bar.inert=true;bar.attrs.set('aria-hidden','true');}if(managed)bar.classes.add('harmotube-bottom-nav');const location={origin,pathname:path,search:''};
 const document={scrollingElement:root,documentElement:root,hidden:false,fullscreenElement:null,activeElement:null,querySelector:()=>bar,addEventListener:(k,f)=>docEvents[k]=f};
 const window={innerWidth:432,innerHeight:840,visualViewport:{width:432,height:840,addEventListener:(k,f)=>events["viewport-"+k]=f},addEventListener:(k,f)=>events[k]=f};window.top=subframe?{}:window;
 const context={window,document,location,Date:{now:()=>time},Number,Math,MutationObserver:class{constructor(f){observer=f}observe(){}},requestAnimationFrame:f=>{frames.set(++nextFrame,f);return nextFrame;},cancelAnimationFrame:n=>frames.delete(n),setTimeout:f=>f(),setInterval:f=>refresh=f};vm.runInNewContext(source,context);
 return {api:context.HarmoBottomNavigation,window,frames,frame(){time+=16;const work=[...frames.values()];frames.clear();work.forEach(f=>f());},get bar(){return bar},document,location,rootClasses,events,docEvents,refresh:()=>refresh?.(),advance:n=>time+=n,input:()=>events.touchstart?.(),scroll:y=>{root.scrollTop=y;events.scroll?.()},resize:y=>{root.scrollTop=y;events.resize?.()},replace(){const old=bar;old.isConnected=false;bar=makeBar();observer();return old;}};
}
const hidden=f=>f.bar.classes.has('harmotube-bottom-nav-hidden');
{
 const f=fixture();f.input();f.scroll(23);assert.equal(hidden(f),false);
 f.scroll(24);assert.equal(hidden(f),true);assert.equal(f.bar.inert,true);assert.equal(f.bar.attrs.get('aria-hidden'),'true');
 f.scroll(25);f.scroll(24);assert.equal(hidden(f),true,'tiny reversals must not jitter the bar');
 f.scroll(12);assert.equal(hidden(f),true,'a short upward reversal stays hidden');
 f.scroll(0);assert.equal(hidden(f),false,'the top of the feed always restores navigation');assert.equal(f.bar.inert,false);assert.equal(f.bar.attrs.has('aria-hidden'),false);
}
{
 const f=fixture();f.input();f.scroll(500);assert.ok(hidden(f));
 f.resize(520);f.scroll(460);assert.ok(hidden(f),'viewport animation scroll cannot reveal navigation');
 f.advance(200);f.input();f.scroll(440);assert.ok(hidden(f));
 f.scroll(261);assert.ok(hidden(f),'199px of upward content travel is still below the reveal threshold');
 f.scroll(260);assert.equal(hidden(f),false,'200px of accumulated upward content travel reveals navigation');
 f.advance(2000);f.scroll(500);assert.equal(hidden(f),false,'programmatic reflow without user input cannot hide navigation');
 f.scroll(0);assert.equal(hidden(f),false);
}
{
 const f=fixture();f.input();f.scroll(100);assert.ok(hidden(f));
 f.location.pathname='/feed/subscriptions';f.refresh();assert.equal(hidden(f),false,'new feed starts with accessible navigation');
 f.input();f.scroll(150);const old=f.replace();assert.equal(old.classes.size,0);assert.ok(hidden(f),'a replaced bar inherits current motion state');
 f.document.activeElement={tagName:'INPUT'};f.refresh();assert.equal(f.bar.classes.size,0,'keyboard/search uses original site behavior');
 f.document.activeElement=null;f.refresh();
 f.rootClasses.add('harmotube-miniplayer');f.refresh();assert.equal(f.bar.classes.size,0,'accepted mini presentation stays untouched');
 f.rootClasses.clear();f.refresh();f.document.fullscreenElement={};f.docEvents.fullscreenchange();assert.equal(f.bar.classes.size,0);
}
{
 const f=fixture();f.input();f.scroll(600);assert.ok(hidden(f));
 f.scroll(540);assert.ok(hidden(f));
 f.scroll(560);f.scroll(500);assert.ok(hidden(f),'downward reversal resets accumulated upward travel');
 f.scroll(360);assert.equal(hidden(f),false,'a fresh sustained upward scroll reveals the bar');
}
for(const path of ['/watch','/shorts/abcdefghijk','/live/abcdefghijk'])assert.equal(fixture({path}).bar.classes.size,0);
for(const options of [{origin:'https://www.youtube.com'},{origin:'https://accounts.google.com'},{subframe:true}])assert.equal(fixture(options).bar.classes.size,0);
console.log('Bottom navigation: directional thresholds, resize/reflow isolation, SPA replacement, accessibility and playback scope passed');

{
 const f=fixture();f.input();f.scroll(0);f.resize(0);f.advance(160);f.scroll(48);
 assert.equal(hidden(f),false,'late resize reflow cannot reuse old input and hide the top bar');
 f.scroll(0);assert.equal(hidden(f),false);
 f.input();f.scroll(24);assert.equal(hidden(f),true,'fresh user scroll still hides after normal threshold');
}
{
 const f=fixture();f.input();f.scroll(500);f.scroll(0);
 f.api.command({token:1,active:true,atTop:true});
 f.resize(0);f.advance(160);f.scroll(48);assert.equal(hidden(f),false,'native resize pins top navigation visible');
 f.events.touchend?.();f.scroll(96);assert.equal(hidden(f),false,'ending the old gesture cannot rearm scrolling');
 f.api.command({token:1,active:false,atTop:true});
 f.window.innerHeight=792;f.window.visualViewport.height=792;f.frame();f.frame();
 f.scroll(110);assert.equal(hidden(f),false,'geometry movement restarts stable sampling');
 f.frame();f.frame();f.frame();assert.equal(f.frames.size,0,'settling stops after stable samples');
 f.scroll(150);assert.equal(hidden(f),false,'post-settle layout cannot count as user scroll');
 f.input();f.scroll(174);assert.equal(hidden(f),true,'fresh input restores ordinary hiding');
 f.scroll(373);f.scroll(174);assert.equal(hidden(f),true,'199px upward still insufficient');
 f.scroll(173);assert.equal(hidden(f),false,'200px upward threshold unchanged after transition');
}
{
 const f=fixture();f.input();f.scroll(500);assert.ok(hidden(f));
 f.api.command({token:2,active:true,atTop:false});f.scroll(250);assert.ok(hidden(f),'mid-feed resize preserves hidden intent');
 f.api.command({token:1,active:false,atTop:true});f.frame();f.frame();f.frame();assert.ok(f.frames.size,'stale end cannot release newer transition');
 f.api.command({token:2,active:false,atTop:false});f.frame();f.frame();f.frame();
 assert.equal(f.frames.size,0);assert.ok(hidden(f));
 f.input();f.scroll(51);assert.ok(hidden(f));f.scroll(50);assert.equal(hidden(f),false);
}
{
 const f=fixture();f.api.configure({navigationResizeToken:3,navigationResizing:true,navigationAtTop:true});
 f.advance(1100);f.frame();assert.equal(f.frames.size,0,'missing native end cannot leave perpetual lock');
 f.api.command({token:4,active:true,atTop:true});assert.ok(f.frames.size);
 f.api.disconnect();assert.equal(f.frames.size,0,'disconnect cancels presentation callbacks');
 f.input();f.scroll(24);assert.ok(hidden(f));
}
for(const path of ['/watch','/shorts/abcdefghijk','/live/abcdefghijk']){
 const f=fixture({path});f.api.command({token:1,active:true,atTop:true});f.frame();assert.equal(f.bar.classes.size,0,'toolbar coordination does not modify video layout');
}
console.log('Navigation resize: late reflow, scoped native begin/end, stale end, stable viewport, watchdog/disconnect and unchanged 200px reveal passed');

const main=readFileSync(new URL('../app/src/main/java/com/harmotube/android/MainActivity.kt',import.meta.url),'utf8');
assert.doesNotMatch(main,/ValueAnimator|beginNavigationResize\(/,'retired tab UI does not change viewport');
const bridge=readFileSync(new URL('../app/src/main/java/com/harmotube/android/HdrBridge.kt',import.meta.url),'utf8');
assert.match(bridge,/token!=navigationResizeToken \|\| !navigationResizing/,'late native end cannot release a replacement');
assert.match(bridge,/put\("navigationResizeToken",navigationResizeToken\)/,'new/reconnected page receives transition state');

assert.match(bridge,/navigationResizing && engine===selected/,'native transition affects selected session only');
assert.match(bridge,/navigationAtTop && engine===selected/,'hidden retained feeds cannot inherit another page top');

{
 const f=fixture({disabled:true});
 assert.equal(f.bar.inert,false,'visible bar cannot inherit inert from old managed/site state');
 assert.equal(f.bar.attrs.has('aria-hidden'),false,'visible navigation remains accessible');
 f.input();f.scroll(100);assert.equal(f.bar.inert,true);assert.equal(f.bar.attrs.get('aria-hidden'),'true');
 f.scroll(0);f.refresh();assert.equal(f.bar.inert,false);assert.equal(f.bar.attrs.has('aria-hidden'),false);
 f.bar.inert=true;f.bar.attrs.set('aria-hidden','true');f.refresh();
 assert.equal(f.bar.inert,false,'refresh reasserts current visible state rather than stale baseline');
 f.document.fullscreenElement={};f.docEvents.fullscreenchange();assert.equal(f.bar.inert,true,'release still restores pre-management site state');
}
console.log('Bottom navigation: inherited disabled state cannot strand visible buttons; video-only toolbar route updates covered');

{
 const f=fixture({disabled:true,managed:true});assert.equal(f.bar.inert,false);
 f.document.fullscreenElement={};f.docEvents.fullscreenchange();
 assert.equal(f.bar.inert,false,'copied HTG disabled state must not be restored as original site state');
 assert.equal(f.bar.attrs.has('aria-hidden'),false);
}
