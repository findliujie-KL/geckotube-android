import assert from 'node:assert/strict';
import vm from 'node:vm';
import {readFileSync} from 'node:fs';
const read=p=>readFileSync(new URL('../'+p,import.meta.url),'utf8');
const source=read('app/src/main/assets/extensions/youtube/channel-navigation.js');
function fixture({origin='https://m.youtube.com',path='/watch?v=abcdefghijk',subframe=false}={}){
 const sent=[],timers=[],events={};let throws=false;
 const location={origin,href:origin+path};
 const window={addEventListener:(n,f,c)=>{assert.equal(c,true);events[n]=f}};window.top=subframe?{}:window;
 // Any accidental source mutation fails this harness: no navigation or playback APIs supplied.
 const document={hidden:false,fullscreenElement:null};
 const context={window,document,location,URL,Date,Math,String,setTimeout:f=>(timers.push(f),timers.length),clearTimeout:n=>{if(n)timers[n-1]=()=>{}}};
 vm.runInNewContext(source,context);const api=context.HarmoChannelNavigation;
 const port={postMessage:m=>{if(throws)throw Error('closed');sent.push(m)}};
 function click(url='https://m.youtube.com/@example',extra={},anchor={}){
  let prevented=false,stopped=false;
  events.click?.({isTrusted:true,button:0,target:{closest:()=>({href:url,target:'',hasAttribute:()=>false,...anchor})},preventDefault(){prevented=true},stopImmediatePropagation(){stopped=true},...extra});
  return {prevented,stopped};
 }
 return {api,location,document,sent,timers,events,click,configure:on=>api?.configure({channelBrowse:on},port),throwSend:()=>throws=true};
}
for(const dest of ['/@example','/@example/videos','/channel/UCexample','/channel/UCexample/streams?view=0']){
 const f=fixture();f.configure(true);const from=f.location.href;
 assert.deepEqual(f.click('https://m.youtube.com'+dest),{prevented:true,stopped:true});
 assert.equal(f.sent[0].type,'channel-open');assert.equal(f.sent[0].id,'abcdefghijk');assert.equal(f.sent[0].from,from);
 f.api.result({token:f.sent[0].token,accepted:true});f.timers.forEach(fn=>fn());assert.equal(f.location.href,from);assert.equal(f.sent.length,1,'success leaves source and media untouched');
}
for(const mode of ['reject','timeout','disconnect','throw']){
 const f=fixture();f.configure(true);if(mode==='throw')f.throwSend();const from=f.location.href;
 assert.equal(f.click().prevented,true);
 if(mode==='reject')f.api.result({token:f.sent[0].token,accepted:false});
 if(mode==='timeout')f.timers.forEach(fn=>fn());if(mode==='disconnect')f.api.disconnect();
 assert.equal(f.location.href,from,'failure cannot navigate the watch source');
 if(['reject','timeout'].includes(mode))assert.equal(f.sent.at(-1).type,'channel-open-failed');
}
{
 const f=fixture();f.configure(true);f.click();assert.equal(f.click().prevented,true,'duplicate request cannot leak into website navigation');assert.equal(f.sent.length,1);
 f.api.result({token:'stale',accepted:true});f.location.href='https://m.youtube.com/watch?v=lmnopqrstuv';f.timers.forEach(fn=>fn());assert.equal(f.sent.length,1,'stale response cannot notify or mutate a new video');
}
for(const extra of [{isTrusted:false},{defaultPrevented:true},{button:1},{ctrlKey:true},{metaKey:true},{shiftKey:true},{altKey:true}]){const f=fixture();f.configure(true);assert.equal(f.click(undefined,extra).prevented,false);}
for(const anchor of [{target:'_blank'},{hasAttribute:()=>true}]){const f=fixture();f.configure(true);assert.equal(f.click(undefined,{},anchor).prevented,false);}
for(const path of ['/','/watch?v=bad','/feed/subscriptions']){const f=fixture({path});f.configure(true);assert.equal(f.click().prevented,false);}
for(const url of ['https://evil.example/@example','https://www.youtube.com/@example','http://m.youtube.com/@example','https://user@m.youtube.com/@example','https://m.youtube.com:444/@example','https://m.youtube.com/@example#x','https://m.youtube.com/@example?v=abcdefghijk','https://m.youtube.com/@','https://m.youtube.com/channel/','https://m.youtube.com/account','https://m.youtube.com/watch?v=lmnopqrstuv']){const f=fixture();f.configure(true);assert.equal(f.click(url).prevented,false,url);}
for(const flag of ['hidden','fullscreenElement']){const f=fixture();f.configure(true);f.document[flag]=true;assert.equal(f.click().prevented,false);}
{const f=fixture();f.configure(false);assert.equal(f.click().prevented,false);}
for(const args of [{subframe:true},{origin:'https://www.youtube.com'}])assert.equal(fixture(args).api,undefined);
const coordinator=read('app/src/main/java/com/harmotube/android/RetainedHome.kt');
const channel=coordinator.slice(coordinator.indexOf('fun openChannel('),coordinator.indexOf('fun backToHome('));
assert.ok(channel.indexOf('app.clonePip.ready && presentedSource==id')<channel.indexOf('check(showHome(forceRoot=false))'),'presentation and engine handoff precede feed selection');
assert.ok(channel.indexOf('it.selectedTabId==destination')<channel.indexOf('app.sessions.loadUrl(url)'),'navigation waits for the browsing session');
assert.match(channel,/sourceMatches\(\).*ownsPip\(\)/,'handoff validates the same source and PiP owner');
assert.doesNotMatch(channel,/controller\?\.play|sessions\.loadUrl\(from\)|clonePip\.close|loadUri/,'channel handoff cannot force play, replace video, or change clone startup');
const main=read('app/src/main/java/com/harmotube/android/MainActivity.kt');
assert.match(main,/ACTION_DOWN\)\{app\.retainedHome\.cancelChannel\(\)/,'new input cancels delayed navigation');
assert.match(coordinator,/fun pipClosed\(\)\{cancelChannel\(\)/,'closure cancels pending channel destination');
const manifest=JSON.parse(read('app/src/main/assets/extensions/youtube/manifest.json'));
const scripts=manifest.content_scripts[0].js;assert.ok(scripts.indexOf('channel-navigation.js')<scripts.indexOf('hdr-bridge.js'));
console.log('Channel navigation: trusted links, untouched watch media, failure/stale boundaries, PiP-before-browse and cancellation passed');
