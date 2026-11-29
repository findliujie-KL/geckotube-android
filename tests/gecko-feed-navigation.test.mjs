import assert from 'node:assert/strict';
import vm from 'node:vm';
import {readFileSync} from 'node:fs';
const source=readFileSync(new URL('../app/src/main/assets/extensions/youtube/feed-navigation.js',import.meta.url),'utf8');
function fixture({origin='https://m.youtube.com',path='/',subframe=false}={}){
 const sent=[],timers=[],navigations=[],events={};let pauses=0,throws=false;
 const location={origin,href:origin+path,assign:u=>navigations.push(u)};
 const window={addEventListener:(n,f,capture)=>{assert.equal(capture,true);events[n]=f}};window.top=subframe?{}:window;
 const document={hidden:false,fullscreenElement:null,querySelectorAll:()=>[{pause(){pauses++}}]};
 const context={window,document,location,URL,Date,Math,String,setTimeout:f=>(timers.push(f),timers.length),clearTimeout:n=>{if(n)timers[n-1]=()=>{}}};
 vm.runInNewContext(source,context);
 const api=context.HarmoFeedNavigation;
 const port={postMessage:m=>{if(throws)throw Error('closed');sent.push(m)}};
 function click(url='https://m.youtube.com/watch?v=abcdefghijk',extra={},anchor={}){
  let prevented=false,stopped=false;
  events.click?.({isTrusted:true,button:0,target:{closest:()=>({href:url,target:'',hasAttribute:()=>false,...anchor})},preventDefault(){prevented=true},stopImmediatePropagation(){stopped=true},...extra});
  return {prevented,stopped};
 }
 return {api,location,document,sent,timers,navigations,click,pauses:()=>pauses,configure:(on=true,extra={})=>api.configure({retainFeed:on,...extra},port),events,throwSend:()=>throws=true};
}
{
 const f=fixture({path:'/results?search_query=example'});f.configure();const before=f.location.href;
 assert.deepEqual(f.click(),{prevented:true,stopped:true});assert.equal(f.sent.length,1);assert.equal(f.sent[0].type,'feed-video');assert.equal(f.sent[0].from,before);
 assert.equal(f.pauses(),0,'do not stop previews before acceptance');assert.equal(f.navigations.length,0);
 f.api.result({token:f.sent[0].token,accepted:true});f.timers.forEach(fn=>fn());
 assert.equal(f.location.href,before,'original route untouched');assert.equal(f.navigations.length,0,'success must never reload/feed navigate');assert.equal(f.pauses(),1,'preview audio stopped after admission');
}
for(const fail of ['reject','timeout','disconnect']){
 const f=fixture();f.configure();f.click();assert.equal(f.click().prevented,false,'no duplicate pending requests');
 f.api.result({token:'stale',accepted:true});assert.equal(f.pauses(),0);
 if(fail==='reject')f.api.result({token:f.sent[0].token,accepted:false});
 else if(fail==='timeout')f.timers.forEach(fn=>fn());else f.api.disconnect();
 f.timers.forEach(fn=>fn());assert.equal(f.navigations.length,1,'failed admission restores ordinary watch navigation once');assert.equal(f.pauses(),0);
}
{
 const f=fixture();f.configure();f.click();f.location.href='https://m.youtube.com/feed/subscriptions';f.api.result({token:f.sent[0].token,accepted:true});f.timers.forEach(fn=>fn());
 assert.equal(f.pauses(),0);assert.equal(f.navigations.length,0,'late response cannot affect a new route');
}
{
 const f=fixture();assert.equal(f.click().prevented,false,'off by default');f.configure(false);assert.equal(f.click().prevented,false);
 f.configure();f.throwSend();assert.equal(f.click().prevented,false,'bridge failure leaves the trusted original event untouched');
}
for(const extra of [{isTrusted:false},{ctrlKey:true},{metaKey:true},{shiftKey:true},{altKey:true},{defaultPrevented:true},{button:1}]){
 const f=fixture();f.configure();assert.equal(f.click(undefined,extra).prevented,false);
}
for(const url of ['https://evil.example/watch?v=abcdefghijk','https://m.youtube.com/shorts/abcdefghijk','https://m.youtube.com/live/abcdefghijk','https://m.youtube.com/watch?v=bad','https://m.youtube.com/watch?v=abcdefghijk#chapter','https://www.youtube.com/watch?v=abcdefghijk','https://m.youtube.com/']){
 const f=fixture();f.configure();assert.equal(f.click(url).prevented,false,url);
}
for(const path of ['/watch?v=abcdefghijk','/shorts/abcdefghijk','/signin','/account']){
 const f=fixture({path});f.configure();assert.equal(f.click().prevented,false,path);
}
for(const anchor of [{target:'_blank'},{hasAttribute:()=>true}]){const f=fixture();f.configure();assert.equal(f.click(undefined,{},anchor).prevented,false);}
for(const mode of ['hidden','fullscreenElement']){const f=fixture();f.configure();f.document[mode]=true;assert.equal(f.click().prevented,false);}
for(const options of [{origin:'https://accounts.google.com'},{subframe:true}])assert.equal(fixture(options).api,undefined);
console.log('Feed retention: trusted links, unchanged source document, ack/timeout fallback, preview audio, stale routes and boundaries passed');

{
 const f=fixture();f.configure(true,{retainMobileFeed:true});const original=f.location.href;
 assert.equal(f.click().prevented,true);f.api.result({token:f.sent[0].token,accepted:true});assert.equal(f.location.href,original);assert.equal(f.navigations.length,0);
}
for(const path of ['/watch?v=abcdefghijk','/shorts/abcdefghijk','/account','/?v=']){
 const f=fixture({path});f.configure(true,{retainMobileFeed:true});assert.equal(f.click().prevented,false,'retained feed excludes non-feed routes: '+path);
}
{
 const f=fixture({origin:'https://www.youtube.com'});f.configure(true,{retainMobileFeed:true});assert.equal(f.click('https://www.youtube.com/watch?v=abcdefghijk').prevented,false);
}
{
 const f=fixture();let previewPauses=0;const preview={pause(){previewPauses++}};
 f.configure(true,{retainMobileFeed:true,suppressFeedMedia:true});assert.equal(f.pauses(),1,'stop existing preview on returning Home with PiP');
 f.events.play({target:preview});assert.equal(previewPauses,1,'future feed previews cannot compete with PiP');
 f.configure(true,{retainMobileFeed:true,suppressFeedMedia:false});f.events.play({target:preview});assert.equal(previewPauses,1,'release guard without starting/resuming previews');
 f.configure(true,{suppressFeedMedia:true});f.api.disconnect();f.events.play({target:preview});assert.equal(previewPauses,1,'disconnect removes suppression');
}

for(const mode of ['reject','timeout','disconnect','send-throw']){
 const f=fixture();f.configure(true,{retainMobileFeed:true});if(mode==='send-throw')f.throwSend();
 assert.equal(f.click().prevented,true,'retained Home keeps original document even on '+mode);
 if(mode==='reject')f.api.result({token:f.sent[0].token,accepted:false});
 else if(mode==='timeout')f.timers.forEach(fn=>fn());else if(mode==='disconnect')f.api.disconnect();
 assert.equal(f.navigations.length,0,'failure cannot replace retained Home');assert.equal(f.pauses(),0,'failed opening cannot pause source media');
}

for(const path of ['/feed/subscriptions','/results?search_query=example','/playlist?list=example','/@example','/channel/example']){
 const f=fixture({path});f.configure(true,{retainMobileFeed:true});const from=f.location.href;
 assert.equal(f.click().prevented,true,'watch links use replacement/autoplay path from '+path);
 f.api.result({token:f.sent[0].token,accepted:true});assert.equal(f.location.href,from);assert.equal(f.navigations.length,0,'retain the actual source feed');
}
{
 const f=fixture();let newVideoPauses=0;const selected={pause(){newVideoPauses++}};
 f.configure(true,{retainMobileFeed:true,suppressFeedMedia:true});f.location.href='https://m.youtube.com/feed/subscriptions';
 f.events.play({target:selected});assert.equal(newVideoPauses,1,'Subscriptions previews are still suppressed during old PiP');
 assert.equal(f.click().prevented,true,'SPA Home to Subscriptions stays eligible without reconfiguration');
 f.api.result({token:f.sent[0].token,accepted:true});
 f.location.href='https://m.youtube.com/watch?v=abcdefghijk';f.events.play({target:selected});assert.equal(newVideoPauses,1,'stale preview guard cannot pause a selected watch video');
 const before=f.pauses();f.configure(true,{retainMobileFeed:true,suppressFeedMedia:true});assert.equal(f.pauses(),before,'reconfiguration cannot pause watch-page media either');
}
