import assert from 'node:assert/strict';
import vm from 'node:vm';
import {readFileSync} from 'node:fs';
const source=readFileSync(new URL('../app/src/main/assets/extensions/youtube/feed-start.js',import.meta.url),'utf8');
function fixture({origin='https://m.youtube.com',subframe=false}={}){
 const events={},sent=[];let now=0,plays=0;
 const location={origin,href:origin+'/watch?v=abcdefghijk'};
 const v={paused:true,ended:false,readyState:0};
 const response={videoDetails:{videoId:'abcdefghijk'}};
 const player={getPlayerResponse:()=>response,getPlayerState:()=>5,playVideo(){plays++}};
 const document={addEventListener:(n,f)=>events[n]=f,hidden:false,querySelector:()=>v,getElementById:()=>player};
 const window={addEventListener:(n,f)=>events[n]=f};window.top=subframe?{}:window;
 const context={location,window,document,URL,Date:{now:()=>now}};vm.runInNewContext(source,context);
 const api=context.HarmoFeedStart,port={postMessage:m=>sent.push(m)};
 const settings={feedStartToken:'tap-token',feedStartId:'abcdefghijk'};
 return {api,events,sent,location,document,v,player,response,settings,plays:()=>plays,configure:(m=settings)=>api.configure(m,port),advance:n=>now+=n};
}
{
 const f=fixture();f.configure();f.api.tick();assert.equal(f.plays(),1,'cued YouTube player can start before media metadata (readyState=0)');
 for(let i=0;i<10;i++)f.api.tick();f.configure();f.api.tick();assert.equal(f.plays(),1,'one command only, even if still paused or settings repeat');
 f.events.pointerdown({isTrusted:true});assert.equal(f.sent.length,1,'manual input cancels remaining permission window');
}
{
 const f=fixture();f.player.getPlayerState=()=>-1;f.configure();f.api.tick();assert.equal(f.plays(),0,'wait for cued/loaded player');
 f.v.readyState=1;f.api.tick();assert.equal(f.plays(),1,'metadata readiness also admits start');
}
for(const cause of ['pointerdown','keydown','pagehide','timeout','native','route','alreadyPlaying','ended','disconnect']){
 const f=fixture();f.configure();
 if(cause==='pointerdown'||cause==='keydown')f.events[cause]({isTrusted:true});
 else if(cause==='pagehide')f.events.pagehide();
 else if(cause==='timeout')f.advance(30001);
 else if(cause==='route')f.location.href='https://m.youtube.com/watch?v=xxxxxxxxxxx';
 else if(cause==='alreadyPlaying'){f.v.paused=false;f.events.playing({target:f.v});}
 else if(cause==='ended')f.v.ended=true;
 else if(cause==='disconnect')f.api.disconnect();
 f.api.tick(cause==='native');assert.equal(f.plays(),0,cause);assert.equal(f.sent.length,1,cause+' clears native grant');
}
{
 const f=fixture();f.api.tick();assert.equal(f.plays(),0,'ordinary page has no intent');
 f.configure({feedStartToken:'',feedStartId:''});f.api.tick();assert.equal(f.plays(),0);
 f.configure();f.document.hidden=true;f.api.tick();assert.equal(f.plays(),0,'do not start while hidden');f.document.hidden=false;f.api.tick();assert.equal(f.plays(),1);
}
{
 const f=fixture();f.configure();f.response.videoDetails.videoId='xxxxxxxxxxx';f.api.tick();assert.equal(f.plays(),0,'stale site response cannot start the wrong video');
 f.response.videoDetails.videoId='abcdefghijk';f.events.pointerdown({isTrusted:false});f.api.tick();assert.equal(f.plays(),1,'synthetic input cannot cancel intent');
}
{
 const f=fixture();f.configure();f.player.playVideo=()=>{throw Error('not ready')};f.api.tick();f.player.playVideo=()=>assert.fail('no retry after failed command');f.api.tick();assert.equal(f.sent.length,1);
}
for(const options of [{origin:'https://accounts.google.com'},{subframe:true}])assert.equal(fixture(options).api,undefined);
console.log('Feed initial Play: cued readiness, one-shot command, matching metadata, hidden/manual/native/timeout cancellation and no resume loop passed');

{
 const f=fixture();f.configure();f.api.tick();f.v.paused=false;f.api.tick();assert.equal(f.sent.length,0,'play intent is not proof autoplay permission completed');
 f.events.playing({target:{}});assert.equal(f.sent.length,0,'unrelated media cannot cancel the grant');
 f.events.playing({target:f.v});assert.equal(f.sent.length,1,'actual playing clears the grant');
}
