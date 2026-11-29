import assert from 'node:assert/strict';
import vm from 'node:vm';
import {readFileSync,existsSync} from 'node:fs';
const read=p=>readFileSync(new URL('../app/src/main/assets/extensions/youtube/'+p,import.meta.url),'utf8');
const adapter=read('anti-translate.js'),player=read('anti-translate/htg-player.js');
const flush=async()=>{for(let i=0;i<30;i++)await Promise.resolve();};
function fixture({origin='https://m.youtube.com',subframe=false}={}){
 const scripts=[];const window={};window.top=subframe?{}:window;
 const appendChild=s=>{scripts.push(s);queueMicrotask(()=>s.onload());};
 const context={window,location:{origin},document:{body:{},head:{appendChild},documentElement:{appendChild},createElement:()=>({dataset:{},remove(){}})},browser:{runtime:{getURL:p=>'moz-extension://fixture/'+p}},Promise,JSON,Set,Error};
 vm.runInNewContext(adapter,context);return {api:context.HarmoAntiTranslate,scripts,window};
}
{
 const f=fixture();f.api.configure({antiTranslate:false});await flush();assert.equal(f.scripts.length,0,'saved off preference injects no modules');
 f.api.configure({antiTranslate:true});await flush();assert.equal(f.scripts.length,6);
 assert.ok(f.scripts[0].src.endsWith('/global.js'));assert.ok(f.scripts[1].src.endsWith('/htg-player.js'),'HTG safety/audio adapter loads before DOM modules');
 f.api.configure({antiTranslate:true});await flush();assert.equal(f.scripts.length,6,'settings refresh does not create duplicate observers');
 f.window.YoutubeAntiTranslate={harmoOriginalTitle:id=>id==='abcdefghijk'?'Original title':''};assert.equal(f.api.title('abcdefghijk'),'Original title');
 f.api.configure({antiTranslate:false});assert.equal(JSON.parse(f.scripts[0].dataset.ytantitranslatesettings).untranslateTitle,false);assert.equal(f.api.title('abcdefghijk'),'');
}
for(const options of [{origin:'https://evil.example'},{subframe:true}])assert.equal(fixture(options).api,undefined);
async function playerFixture({paused=false,captions=true}={}){
 const preferences={disabled:false};const node={dataset:{ytantitranslatesettings:JSON.stringify(preferences)}};
 let tick,current={id:'en.dubbed'},id='abcdefghijk',sets=0,captionSets=0,requests=0,fail=false;
 const original={id:'zh.original'},dubbed={id:'en.dubbed'};
 const media={paused,ended:false};
 const p={getPlayerResponse:()=>({videoDetails:{videoId:id},captions:{playerCaptionsTracklistRenderer:{captionTracks:[{kind:'asr',languageCode:'zh'},{languageCode:'zh',name:{simpleText:'Original'}}]}}}),getAvailableAudioTracks:()=>[dubbed,original],getAudioTrack:()=>current,setAudioTrack:t=>{sets++;current=t;},isSubtitlesOn:()=>captions,getOption:()=>({languageCode:'en',translationLanguage:{languageCode:'en'}}),setOption:()=>captionSets++,classList:{contains:()=>false}};
 const api={settingsElement:node,getSettings:async()=>preferences,cachedRequest:async()=>{requests++;return fail?null:{data:{title:'Original title'}};},getCachedPlayer:()=>p,extractVideoIdFromUrl:url=>new URL(url,'https://m.youtube.com').searchParams.get('v') || ''};
 const context={window:{YoutubeAntiTranslate:api},document:{hidden:false,getElementById:()=>p,querySelector:()=>media},location:{href:'https://m.youtube.com/watch?v=abcdefghijk'},Map,JSON,Date,URL,Promise,atob,Number,Object,setInterval:f=>tick=f,setTimeout:f=>queueMicrotask(f)};
 await vm.runInNewContext('(async()=>{'+player+'})()',context);
 return {api,tick:()=>tick(),media,sets:()=>sets,captionSets:()=>captionSets,requests:()=>requests,setFail:v=>fail=v,setPreference:v=>node.dataset.ytantitranslatesettings=JSON.stringify({disabled:!v}),chooseDub:()=>current=dubbed,nextVideo:()=>{id='xxxxxxxxxxx';context.location.href='https://m.youtube.com/watch?v=xxxxxxxxxxx';}};
}
{
 const f=await playerFixture();assert.equal(f.sets(),1,'initial automatic dubbing selects original browser audio');assert.equal(f.captionSets(),1,'active auto-translated captions return to original');
 f.chooseDub();f.tick();assert.equal(f.sets(),1,'later manual audio choices are respected');assert.equal(f.captionSets(),1,'later caption choices are respected');
 f.nextVideo();f.tick();assert.equal(f.sets(),2,'policy applies independently to the next video');
 f.setPreference(false);f.nextVideo();f.tick();assert.equal(f.sets(),2,'off disables subsequent track changes');
}
{
 const f=await playerFixture({paused:true});assert.equal(f.sets(),0,'paused browser/native ownership is untouched');f.media.paused=false;f.tick();assert.equal(f.sets(),1);
 const url='https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v=abcdefghijk';
 await Promise.all([f.api.cachedRequest(url),f.api.cachedRequest(url)]);assert.equal(f.requests(),1,'concurrent metadata requests are deduplicated');assert.equal(f.api.harmoOriginalTitle('abcdefghijk'),'Original title');
 f.setFail(true);const failed=url+'&test=failure';await f.api.cachedRequest(failed,null,{Authorization:'test-first'});const calls=f.requests();await f.api.cachedRequest(failed,null,{Authorization:'test-rotated'});assert.equal(f.requests(),calls,'failed lookups back off instead of hammering YouTube');
 f.setPreference(false);await f.api.cachedRequest(url);assert.equal(f.requests(),calls,'off stops metadata requests');
}
{const f=await playerFixture({captions:false});assert.equal(f.captionSets(),0,'CC off is never switched on by anti-translation');}
assert.ok(read('anti-translate/LICENSE.txt').includes('Copyright (c) 2021 Ivan Baksheev'));
assert.equal(existsSync(new URL('../app/src/main/assets/extensions/youtube/anti-translate/background_mobile_audio.js',import.meta.url)),false,'separately restricted file is not bundled');
console.log('Anti Translate: settings, module order, scoped loading, original metadata, manual/paused media intent, dedup/backoff and license boundary passed');
