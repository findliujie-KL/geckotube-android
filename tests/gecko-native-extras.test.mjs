import assert from 'node:assert/strict';
import vm from 'node:vm';
import {readFileSync} from 'node:fs';
import {webcrypto} from 'node:crypto';
const source=readFileSync(new URL('../app/src/main/assets/extensions/youtube/native-extras.js',import.meta.url),'utf8');
function fixture(){
 let now=0;const out=[],requests=[];
 const r={videoDetails:{videoId:'abcdefghijk',shortDescription:'0:00 Intro\n1:02 Main'},captions:{playerCaptionsTracklistRenderer:{captionTracks:[{baseUrl:'/api/timedtext?v=abcdefghijk',languageCode:'en',vssId:'.en',name:{simpleText:'English'}}]}},playbackTracking:{videostatsPlaybackUrl:{baseUrl:'https://s.youtube.com/api/stats/playback?v=abcdefghijk'},videostatsWatchtimeUrl:{baseUrl:'https://s.youtube.com/api/stats/watchtime?v=abcdefghijk'}}};
 const p={getPlayerResponse:()=>r,setOption:()=>{},loadModule:()=>{},unloadModule:()=>{},isSubtitlesOn:()=>false};const w={ytcfg:{get:k=>k==='LOGGED_IN'?true:0}};w.top=w;
 const context={window:w,location:{origin:'https://m.youtube.com',href:'https://m.youtube.com/watch?v=abcdefghijk'},document:{getElementById:()=>p},URL,AbortController,crypto:webcrypto,setTimeout,clearTimeout,performance:{now:()=>now,getEntriesByType:()=>[{startTime:now,name:'https://m.youtube.com/api/timedtext?v=abcdefghijk&lang=en&pot=fixture&fmt=json3'}]},fetch:async(url,options)=>{requests.push({url:new URL(url),options});return {ok:true,text:async()=>JSON.stringify({events:[{tStartMs:1000,dDurationMs:2000,segs:[{utf8:'Hello'}]}]})}}};
 vm.createContext(context);vm.runInContext(source,context);
 const api=context.HarmoNativeExtras;
 const command=m=>api.command({id:'abcdefghijk',token:'one',...m},m=>out.push(m));
 const sample=(position,playing=true,revision=0)=>{now+=1000;command({action:'sample',position,playing,revision,speed:1})};
 return {api,command,sample,out,requests,r,context};
}
const settle=()=>new Promise(r=>setImmediate(r));
{
 const f=fixture();f.command({action:'start'});for(let i=0;i<20;i++)f.sample(i);await settle();assert.equal(f.requests.length,0);assert.equal(f.out.filter(x=>x.type==='native-extra-catalog').length,0);
 f.api.configure({nativeHistory:true,nativeExtras:true});
 assert.equal(f.out.findLast(x=>x.type==='native-extra-catalog').chapters[1].position,62);
 f.command({action:'caption',index:0});await settle();f.sample(1.5);assert.equal(f.out.findLast(x=>x.type==='native-extra-cue').text,'Hello');
 const before=f.out.length;f.sample(1.7,true,1);assert.ok(f.out.length>before);assert.equal(f.out.findLast(x=>x.type==='native-extra-cue').text,'Hello');
 f.sample(5);assert.equal(f.out.findLast(x=>x.type==='native-extra-cue').text,'');
 f.api.configure({nativeHistory:false,nativeExtras:false});assert.equal(f.out.findLast(x=>x.type==='native-extra-cue').text,'');
}
{
 const f=fixture();f.api.configure({nativeHistory:true});f.command({action:'start'});
 f.sample(0);f.sample(1);f.sample(2);f.sample(60,true,1);f.sample(61,true,1);await settle();
 const report=f.requests.find(x=>x.url.pathname==='/api/stats/watchtime');assert.ok(report);assert.equal(report.url.origin,'https://m.youtube.com');assert.equal(report.options.credentials,'same-origin');assert.equal(report.url.searchParams.get('st'),'0.000');assert.equal(report.url.searchParams.get('et'),'2.000');f.sample(61,false,1);await settle();const next=f.requests.filter(x=>x.url.pathname==='/api/stats/watchtime').at(-1);assert.equal(next.url.searchParams.get('st'),'60.000');assert.equal(next.url.searchParams.get('et'),'61.000');
 const count=f.requests.length;f.api.configure({nativeHistory:false});for(let i=0;i<30;i++)f.sample(62+i);await settle();assert.equal(f.requests.length,count);
}
{
 const f=fixture();f.api.configure({nativeHistory:true});f.command({action:'start'});for(let i=0;i<8;i++)f.sample(0,false);await settle();assert.equal(f.requests.length,0);
 f.context.window.ytcfg.get=()=>false;for(let i=0;i<8;i++)f.sample(i);await settle();assert.equal(f.requests.length,0);
}
{
 const f=fixture();f.api.configure({nativeExtras:true});f.command({action:'start'});
 let resolve;f.context.fetch=()=>new Promise(r=>resolve=r);f.command({action:'caption',index:0});f.api.configure({nativeExtras:false});resolve({ok:true,text:async()=>JSON.stringify({events:[{tStartMs:0,dDurationMs:10000,segs:[{utf8:'stale'}]}]})});await settle();f.sample(1);assert.notEqual(f.out.findLast(x=>x.type==='native-extra-cue')?.text,'stale');
}
{
 const f=fixture();f.r.captions.playerCaptionsTracklistRenderer.captionTracks[0].baseUrl='https://evil.example/api/timedtext';f.api.configure({nativeExtras:true});f.command({action:'start'});f.command({action:'caption',index:0});await settle();assert.equal(f.requests.length,0);
 f.r.playbackTracking.videostatsPlaybackUrl.baseUrl='https://evil.example/api/stats/playback';f.api.configure({nativeHistory:true});for(let i=0;i<6;i++)f.sample(i);await settle();assert.equal(f.requests.length,0);
}
console.log('Native experiments: defaults, chapters, caption clock/disable/stale reply, signed-in bounded history, seek/pause exclusion and endpoint validation passed');
{
 const f=fixture();let account=0;f.context.window.ytcfg.get=k=>k==='LOGGED_IN'?true:account;
 f.api.configure({nativeHistory:true});f.command({action:'start'});f.sample(0);f.sample(1);account=1;f.sample(10);f.sample(11);f.sample(12);f.sample(13);await settle();
 const report=f.requests.find(x=>x.url.pathname==='/api/stats/watchtime');assert.ok(report);assert.equal(report.url.searchParams.get('authuser'),'1');assert.equal(report.url.searchParams.get('st'),'10.000');
}
{
 const f=fixture();f.api.configure({nativeExtras:true});f.command({action:'start'});const count=f.out.length;
 f.command({action:'catalog',token:'stale'});assert.equal(f.out.length,count);
 f.context.window.ytInitialData={currentVideoEndpoint:{watchEndpoint:{videoId:'another-id!'}},chapterRenderer:{timeRangeStartMillis:999000,title:{simpleText:'stale'}}};f.command({action:'catalog'});
 assert.equal(f.out.findLast(x=>x.type==='native-extra-catalog').chapters.length,2);
}
{
 const f=fixture();const runs=[{text:'English'}];runs.map=()=>{throw Error('page realm method')};f.r.captions.playerCaptionsTracklistRenderer.captionTracks[0].name={runs};
 f.context.window.ytInitialData={currentVideoEndpoint:{watchEndpoint:{videoId:'abcdefghijk'}},playerOverlays:{chapterRenderer:{timeRangeStartMillis:86000,title:{runs:[{text:'Chapter two'}]}}}};
 f.api.configure({nativeExtras:true});f.command({action:'start'});const catalog=f.out.findLast(x=>x.type==='native-extra-catalog');assert.equal(catalog.tracks[0].label,'English');assert.equal(catalog.chapters[0].position,86);
}
{
 const f=fixture();f.r.captions.playerCaptionsTracklistRenderer.captionTracks.unshift({kind:'asr',languageCode:'en',baseUrl:'/api/timedtext',name:{simpleText:'Automatic'}});f.api.configure({nativeExtras:true});f.command({action:'start'});const c=f.out.findLast(x=>x.type==='native-extra-catalog');assert.equal(c.tracks.length,1);assert.equal(c.tracks[0].label,'English');
}
