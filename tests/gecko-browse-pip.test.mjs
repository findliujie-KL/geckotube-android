import assert from 'node:assert/strict';
import vm from 'node:vm';
import {readFileSync} from 'node:fs';
const source=readFileSync(new URL('../app/src/main/assets/extensions/youtube/browser-browse-pip.js',import.meta.url),'utf8');
function fixture({origin='https://m.youtube.com',subframe=false}={}){
 const events={},timers=[],sent=[],ids=new Map();let observer,now=0;
 function node(selector,parent=null,position='static'){
  const attrs=new Map();return {selector,parentElement:parent,position,attrs,matches:s=>s.split(',').includes(selector),querySelector:()=>null,setAttribute:(k,v)=>attrs.set(k,v),removeAttribute:k=>attrs.delete(k)};
 }
 const root=node('html'),body=node('body',root),watch=node('ytm-watch',body),player=node('#player-container-id',watch,'fixed'),pin=node('.chip-bar-container',watch,'sticky'),chips=node('ytm-chip-cloud-renderer',pin);
 const wrapper=node('.related-chips-slot-wrapper',watch);
 const v={parentElement:player,playbackRate:1.5,paused:false,ended:false,playCalls:0,pauseCalls:0,getBoundingClientRect:()=>({left:0,right:432,top:0,bottom:243})};let current=v;
 const rates=[],p={setPlaybackRate:r=>{rates.push(r);v.playbackRate=r}};
 const document={documentElement:root,body,head:{appendChild:e=>ids.set(e.id,e)},createElement:()=>({}),getElementById:id=>id==='movie_player'?p:ids.get(id),querySelector:()=>current,querySelectorAll:s=>s.includes('.related-chips-slot-wrapper')?[chips,wrapper]:[chips]};
 const location={origin,pathname:'/watch',href:origin+'/watch?v=abcdefghijk'};
 const window={addEventListener:(n,f)=>events[n]=f};window.top=subframe?{}:window;
 const context={window,document,location,URL,Number,MutationObserver:class{constructor(f){observer=this;this.run=f}observe(){}disconnect(){this.stopped=true}},getComputedStyle:n=>({position:n.position}),Date:{now:()=>now},setTimeout:(f,delay=0)=>timers.push({f,at:now+delay,done:false})};
 vm.runInNewContext(source,context);const api=context.HarmoBrowsePip;api?.setSender(m=>sent.push(m));
 function command(action,id='abcdefghijk',token='drag-one'){api.command({action,id,token})}
 function advance(ms){const until=now+ms;for(;;){const next=timers.filter(t=>!t.done&&t.at<=until).sort((a,b)=>a.at-b.at)[0];if(!next)break;now=next.at;next.done=true;next.f();}now=until;}
 function pointer(extra={}){events.pointerdown?.({type:'pointerdown',isTrusted:true,clientX:20,clientY:20,...extra});}
 function click(url,extra={},anchor={}){let prevented=false;events.click?.({isTrusted:true,button:0,target:{closest:()=>({href:url,target:'',hasAttribute:()=>false,...anchor})},preventDefault(){prevented=true},...extra});return prevented;}
 return {api,command,click,events,timers,sent,location,root,watch,player,pin,chips,wrapper,v,rates,advance,pointer,replaceVideo:n=>current=n,observer:()=>observer};
}
{
 const f=fixture();f.command('enter');assert.equal(f.api.active,true);assert.ok(f.root.attrs.has('data-htg-browse-pip'));
 assert.ok(f.player.attrs.has('data-htg-pip-player'));assert.equal(f.watch.attrs.has('data-htg-pip-player'),false,'feed container never collapses');
 assert.ok(f.chips.attrs.has('data-htg-pip-unpin'));assert.ok(f.pin.attrs.has('data-htg-pip-unpin'));assert.ok(f.wrapper.attrs.has('data-htg-pip-unpin'),'remove the metadata wrapper negative translation during PiP');
 f.observer().run();f.command('leave');assert.equal(f.api.active,false);assert.equal(f.root.attrs.has('data-htg-browse-pip'),false);assert.equal(f.root.attrs.size,0,'ordinary watch layout fully restored after PiP');for(const n of [f.player,f.chips,f.pin,f.wrapper])assert.equal(n.attrs.size,0,'restore own layout markers');assert.ok(f.observer().stopped);
 assert.equal(f.v.playCalls+f.v.pauseCalls,0,'layout is not a playback command');
}
{
 const f=fixture();f.command('enter');assert.equal(f.click('https://m.youtube.com/watch?v=abcdefghijk&t=50'),false);assert.equal(f.sent.length,0,'same-video seek keeps PiP');assert.equal(f.api.active,true);
 assert.equal(f.click('https://m.youtube.com/watch?v=xxxxxxxxxxx'),false,'website retains selected-video navigation');
 assert.equal(f.sent[0].type,'browse-pip-selection');assert.equal(f.sent[0].selectedId,'xxxxxxxxxxx');assert.equal(f.api.active,false,'close requested at click, before waiting for replacement play');
}
for(const options of [{ctrlKey:true},{isTrusted:false},{button:1}]){const f=fixture();f.command('enter');f.click('https://m.youtube.com/watch?v=xxxxxxxxxxx',options);assert.equal(f.sent.length,0);}
for(const url of ['https://evil.example/watch?v=xxxxxxxxxxx','https://m.youtube.com/feed/subscriptions']){const f=fixture();f.command('enter');f.click(url);assert.equal(f.sent.length,0);}
{
 const f=fixture();f.command('drag-arm');f.pointer();f.v.playbackRate=2;f.command('drag-cancel');assert.equal(f.v.playbackRate,1.5,'cancel restores pre-site touch speed');
 f.advance(600);f.v.playbackRate=2;f.events.ratechange({target:f.v});assert.equal(f.v.playbackRate,1.5,'guard lasts through finger hold beyond old180ms');
 f.command('drag-finish');assert.equal(f.sent.length,0,'ack waits until release cancellation settles');f.advance(60);assert.equal(f.sent[0].ready,true);
 f.advance(350);f.v.playbackRate=2;f.events.ratechange({target:f.v});assert.equal(f.v.playbackRate,1.5,'late hold timer after release is corrected');
 f.advance(500);f.v.playbackRate=1.25;f.events.ratechange({target:f.v});assert.equal(f.v.playbackRate,1.25,'bounded guard releases normal speed changes');
 assert.equal(f.v.playCalls+f.v.pauseCalls,0,'handoff never starts or pauses media');
}
{
 const f=fixture();f.pointer();f.command('drag-arm');f.v.playbackRate=2;f.command('drag-cancel');f.command('drag-finish');f.advance(60);assert.equal(f.v.playbackRate,1.5,'DOM down snapshot survives native command arriving later');
 f.command('enter');f.command('leave');f.v.playbackRate=1;f.advance(1000);assert.equal(f.v.playbackRate,1,'closure invalidates old corrections');
}
{
 const f=fixture();f.v.playbackRate=2;f.command('drag-arm');f.pointer();f.command('drag-cancel');f.command('drag-finish');f.advance(60);assert.equal(f.v.playbackRate,2,'intentional user2x is preserved');
 f.pointer();f.v.playbackRate=1.25;f.advance(1000);assert.equal(f.v.playbackRate,1.25,'new trusted input ends the old guard');
}
for(const mode of ['missing-down','paused','replaced','cancel-missing','wrong-token','navigation']){
 const f=fixture();f.command('drag-arm');if(mode!=='missing-down')f.pointer();if(mode!=='cancel-missing')f.command('drag-cancel');
 if(mode==='paused')f.v.paused=true;if(mode==='replaced')f.replaceVideo({...f.v});if(mode==='navigation')f.location.href='https://m.youtube.com/watch?v=xxxxxxxxxxx';
 f.command('drag-finish','abcdefghijk',mode==='wrong-token'?'stale':'drag-one');f.advance(100);
 assert.ok(!f.sent.some(m=>m.type==='browse-pip-drag-ready'&&m.ready),mode+' cannot admit a clone');
}
{
 const f=fixture();f.command('drag-arm');f.pointer();f.command('drag-cancel');f.command('drag-abort');f.v.playbackRate=2;f.events.ratechange({target:f.v});assert.equal(f.v.playbackRate,1.5,'cancelled partial drag restores its speed');f.advance(500);f.v.playbackRate=1.25;f.events.ratechange({target:f.v});assert.equal(f.v.playbackRate,1.25);
 f.command('enter');f.location.href='https://m.youtube.com/watch?v=xxxxxxxxxxx';f.api.layout();assert.equal(f.api.active,false);assert.equal(f.sent.length,1,'SPA source change closes as fallback');
}
for(const options of [{origin:'https://www.youtube.com'},{subframe:true}])assert.equal(fixture(options).api,undefined);
console.log('Browse PiP: reversible player collapse/topic unpin, immediate new-video request, same-video seeking, rate preservation and cleanup passed');

{
 const f=fixture();f.api.layout();for(const n of [f.root,f.player,f.pin,f.chips,f.wrapper])assert.equal(n.attrs.size,0,'normal playback leaves site layout untouched');
 f.command('enter');assert.ok(f.root.attrs.has('data-htg-browse-pip'));f.command('leave');f.api.layout();for(const n of [f.root,f.player,f.pin,f.chips,f.wrapper])assert.equal(n.attrs.size,0,'return restores normal layout and future polls cannot reapply PiP');
 f.command('enter');f.location.pathname='/';f.location.href='https://m.youtube.com/';f.api.layout();assert.equal(f.root.attrs.size,0,'navigation restores original site bars');
 f.location.pathname='/watch';f.location.href='https://m.youtube.com/watch?v=abcdefghijk';f.command('enter');f.api.disconnect();for(const n of [f.root,f.player,f.pin,f.chips,f.wrapper])assert.equal(n.attrs.size,0,'disconnect restores all owned layout state');
}
const lifecycle=readFileSync(new URL('../app/src/main/java/com/harmotube/android/GeckoClonePip.kt',import.meta.url),'utf8');
assert.doesNotMatch(lifecycle,/setActive\([^\n]*pause/,'paused visible source must remain active for page rendering and navigation');
assert.ok(lifecycle.indexOf('it.sessionPictureInPicture.exit()')<lifecycle.indexOf('target?.cloneClosed()'),'source exits PiP before clone display/session teardown');
assert.ok(lifecycle.indexOf('gate.close()')<lifecycle.indexOf('it.sessionPictureInPicture.exit()'),'invalidate reentrant exit callbacks first');

assert.match(source,/ytm-mobile-topbar-renderer[^`]*display:none!important/,'hide whole masthead rather than just its controls');
assert.match(source,/#player-container-id\{top:0!important\}/,'remove empty header offset above the inline player');
assert.match(lifecycle,/gate\.takeMode\(\)\?\.let/,'native PiP mode notification goes through the drawn-compositor gate');

assert.doesNotMatch(source,/data-htg-watch-header/,'no watch-wide header override remains');
const rules=source.match(/style\.textContent=`([^`]+)`/)[1].split('}').filter(Boolean);
for(const rule of rules)for(const selector of rule.slice(0,rule.indexOf('{')).split(','))assert.ok(selector.trim().startsWith('html[data-htg-browse-pip]'),'every layout override requires active browsing PiP');
assert.match(source,/data-htg-pip-unpin\][^{]*\{[^}]*transform:none!important/,'metadata title wrapper loses its negative transform only while PiP is active');
