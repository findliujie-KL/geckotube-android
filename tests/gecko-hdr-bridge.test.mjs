import assert from 'node:assert/strict';
import vm from 'node:vm';
import {readFileSync} from 'node:fs';
const source=readFileSync(new URL('../app/src/main/assets/extensions/youtube/hdr-bridge.js',import.meta.url),'utf8');
function fixture({hdr=true,restricted=false,ad=false,origin='https://m.youtube.com',hidden=false,audioId='zh.original',audioTrack,tracks,tracksError=false,mini,anti,feed,start,codec,browse}={}) {
 let now=0,tick,receive,disconnect;const events={},sent=[],backgroundSettings=[];
 const location={origin,href:origin+'/watch?v=abcdefghijk',pathname:'/watch'};
 const v={videoWidth:1920,videoHeight:1080,paused:false,ended:false,currentTime:17,playCalls:0,pause(){this.paused=true},play(){this.paused=false;this.playCalls++;return Promise.resolve()}};
 const response={videoDetails:{videoId:'abcdefghijk',isMembersOnly:restricted},streamingData:{adaptiveFormats:[{qualityLabel:hdr?'1080p HDR':'1080p'}]}};
 const p={getPlayerResponse:()=>response,getAudioTrack:()=>audioTrack || ({id:audioId}),getAvailableAudioTracks:()=>{if(tracksError)throw Error("Fixture unavailable");return tracks},classList:{contains:()=>ad}};
 const window={};window.top=window;
 const port={postMessage:x=>sent.push(x),onMessage:{addListener:fn=>receive=fn},onDisconnect:{addListener:fn=>disconnect=fn}};
 vm.runInNewContext(source,{HarmoBrowsePip:browse,HarmoBrowserCodec:codec,HarmoFeedStart:start,HarmoFeedNavigation:feed,HarmoAntiTranslate:anti,HarmoBrowserPresentation:mini,HarmoLegacyMiniNavigation:mini,HarmoBrowserBackground:{configure:s=>backgroundSettings.push(s)},window,location,document:{hidden,querySelector:()=>v,querySelectorAll:()=>[v],getElementById:()=>p,addEventListener:(n,fn)=>events[n]=fn},browser:{runtime:{connectNative:()=>port}},setInterval:fn=>tick=fn,setTimeout:()=>{},Date:{now:()=>now},URL,Number,String,JSON});
 return {v,response,sent,backgroundSettings,location,enable:()=>receive?.({type:'settings',enabled:true}),message:m=>receive(m),tick:()=>tick?.(),disconnect:()=>disconnect(),advance:n=>now+=n,events};
}
{
 const f=fixture();f.enable();assert.equal(f.sent.length,1);assert.equal(f.sent[0].audioId,'zh.original');assert.equal(f.v.paused,true);
 f.message({type:'claim',id:'abcdefghijk'});f.v.paused=false;f.tick();assert.equal(f.v.paused,true,'native owns browser audio');
 f.message({type:'release',id:'xxxxxxxxxxx',position:55,resume:true});assert.equal(f.v.currentTime,17,'stale release cannot seek');
 f.message({type:'release',id:'abcdefghijk',position:34,resume:false});assert.equal(f.v.currentTime,34);assert.equal(f.v.playCalls,0);
 f.v.paused=false;f.tick();assert.equal(f.sent.length,1,'browser return must not loop back into native');
}
for(const options of [{hdr:false},{restricted:true},{ad:true},{hidden:true},{origin:'https://accounts.google.com'}]){const f=fixture(options);f.enable();assert.equal(f.sent.length,0);assert.equal(f.v.paused,false);}
{
 const f=fixture();f.enable();f.advance(6000);f.tick();assert.equal(f.v.playCalls,1,'unacknowledged handoff restores browser');assert.equal(f.sent.length,1);
}
{
 const f=fixture();f.response.videoDetails.videoId='xxxxxxxxxxx';f.enable();assert.equal(f.sent.length,0,'stale response rejected');
}
{
 const f=fixture();f.enable();f.message({type:'claim',id:'abcdefghijk'});f.location.href='https://m.youtube.com/watch?v=xxxxxxxxxxx';f.message({type:'release',id:'abcdefghijk',position:90,resume:true});assert.equal(f.v.currentTime,17);assert.equal(f.v.playCalls,0,'navigation prevents stale resume');
}
console.log('Gecko HDR bridge: metadata scope, restrictions, selected audio, ownership, timeout, paused return and stale navigation passed');

{
 const f=fixture({hdr:false});f.response.videoDetails.title='Creator video title';f.tick();
 assert.equal(f.sent[0].type,'title');assert.equal(f.sent[0].title,'Creator video title');
 assert.equal(f.sent[0].videoWidth,1920);assert.equal(f.sent[0].videoHeight,1080,'PiP aspect uses the actual video dimensions');
 assert.equal(f.v.paused,false,'title updates must not change playback or require native mode');
 f.response.videoDetails.videoId='xxxxxxxxxxx';f.tick();assert.equal(f.sent.length,1,'stale video title ignored');
 f.response.videoDetails.videoId='abcdefghijk';f.location.href='https://m.youtube.com/';f.tick();assert.equal(f.sent.length,1,'watch title not reused on Home');
}

{
 const f=fixture({audioId:'und',tracks:[]});f.enable();assert.equal(f.sent[0].audioId,'','undefined audio with no tracks is not a selection');
 const explicit=fixture({audioId:'und',tracks:[{id:'und'}]});explicit.enable();assert.equal(explicit.sent[0].audioId,'und','actual selectable track must be preserved');
 const known=fixture({audioId:'fr.original',tracks:[]});known.enable();assert.equal(known.sent[0].audioId,'fr.original','never drop a real selected language');
}

{
 const f=fixture();f.enable();f.message({type:'claim',id:'abcdefghijk'});
 f.message({type:'release',id:'abcdefghijk',position:45,resume:false,bypass:false});
 f.tick();assert.equal(f.sent.length,1,'return stays paused without automatic handoff');
 f.v.paused=false;f.events.play();assert.equal(f.sent.length,2,'explicit Play reopens native HDR');
 assert.equal(f.sent[1].position,45);assert.equal(f.v.paused,true,'browser sound suppressed on reentry');
}

{
 const f=fixture({hdr:false});f.v.paused=true;
 f.message({type:'play-native',id:'abcdefghijk'});
 assert.equal(f.sent[0].type,'native');assert.equal(f.sent[0].position,17);assert.equal(f.sent[0].audioId,'zh.original');
 f.message({type:'claim',id:'abcdefghijk'});
 f.message({type:'release',id:'abcdefghijk',resume:false,bypass:false});
 f.tick();assert.equal(f.sent.length,1,'manual return remains paused');
 f.v.paused=false;f.events.play();assert.equal(f.sent[1].type,'native','SDR choice survives manual return');
 f.message({type:'release',id:'abcdefghijk',resume:false,bypass:false});
 f.message({type:'use-browser',id:'abcdefghijk'});f.v.paused=false;f.tick();assert.equal(f.sent.length,2,'inverse choice does not restart playback');
}
{
 const f=fixture({hdr:false});f.message({type:'play-native',id:'abcdefghijk'});
 assert.equal(f.v.paused,false,'explicit handoff waits for host claim before suppressing audio');
 f.message({type:'claim',id:'abcdefghijk'});assert.equal(f.v.paused,true);
 f.message({type:'release',id:'abcdefghijk',resume:true,bypass:true});f.tick();assert.equal(f.sent.filter(m=>m.type==='native').length,1,'failed manual handoff cannot loop');assert.equal(f.sent.at(-1).type,'manual-cancel');
}
for(const options of [{hdr:false,restricted:true},{hdr:false,ad:true}]){
 const f=fixture(options);f.message({type:'play-native',id:'abcdefghijk'});
 assert.equal(f.sent[0].type,'manual-unavailable');assert.equal(f.v.paused,false);
}
{
 const f=fixture({hdr:false});f.message({type:'play-native',id:'xxxxxxxxxxx'});assert.equal(f.sent.length,0);
 f.message({type:'play-native',id:'abcdefghijk'});f.message({type:'release',id:'abcdefghijk',resume:false,bypass:false});
 f.location.href='https://m.youtube.com/watch?v=xxxxxxxxxxx';f.response.videoDetails.videoId='xxxxxxxxxxx';f.v.paused=false;f.tick();
 assert.equal(f.sent.length,1,'new SDR video clears manual choice');
}

{
 const f=fixture({hdr:false});f.message({type:'settings',enabled:false,backgroundAudio:true,signedOutBackground:true});
 assert.equal(f.backgroundSettings[0].signedOutBackground,true,'host setting reaches compatibility layer without enabling HDR');
 f.disconnect();assert.deepEqual(Object.keys(f.backgroundSettings.at(-1)),[],'disconnect disables compatibility');
}

{
 const mini={active:true,status:()=>({type:'mini-state',id:'abcdefghijk',position:17,paused:false}),setBrowseHandler(){},updateWindow(){},disconnect(){},command(m){this.active=m.action==='enter';}};
 const f=fixture({mini});f.enable();assert.equal(f.sent.length,0,'floating browser HDR is not handed to native');
 f.message({type:'mini',id:'abcdefghijk',action:'leave',token:'transfer'});
 assert.equal(f.sent.at(-1).type,'mini-ready');assert.equal(f.sent.at(-1).ready,true,'display handoff acknowledgement follows page transition');
}

{
 const mini={active:false,status:()=>null,setBrowseHandler(){},updateWindow(){},disconnect(){},command(){}};
 const f=fixture({mini});f.enable();f.message({type:'claim',id:'abcdefghijk'});
 mini.active=true;f.v.paused=false;f.tick();assert.equal(f.v.paused,false,'browser Miniplayer ownership wins over stale native polling state');
}

{
 const settings=[];const anti={configure:m=>settings.push(m),title:id=>id==='abcdefghijk'?'Original creator title':''};
 const f=fixture({hdr:false,anti});f.response.videoDetails.title='Translated title';f.message({type:'settings',enabled:false,antiTranslate:true});f.tick();
 assert.equal(f.sent[0].title,'Original creator title','original per-video metadata reaches the app tab');assert.equal(settings[0].antiTranslate,true);
 f.disconnect();assert.equal(settings.at(-1).antiTranslate,false,'disconnect stops the integration');
}

{
 const mini={active:false,status:()=>null,setBrowseHandler(){},updateWindow(){},disconnect(){},command(m){this.active=m.action==='enter';}};
 const f=fixture({hdr:false,mini});f.message({type:'settings',enabled:false,miniAvailable:false});
 f.message({type:'mini',id:'abcdefghijk',action:'enter',token:'system-pip'});
 assert.equal(mini.active,true,'in-app navigation off must still admit video-only system PiP styling');
 assert.equal(f.sent.at(-1).ready,true);
 f.message({type:'mini',id:'abcdefghijk',action:'leave',token:'system-pip-return'});
 assert.equal(mini.active,false,'return from PiP restores the normal page with in-app mini off');
 assert.equal(f.v.playCalls,0,'PiP mode controls never force autoplay');
}

{
 const calls=[],feed={configure:(m,p)=>calls.push(['configure',m.retainFeed,!!p]),result:m=>calls.push(['result',m.accepted]),disconnect:()=>calls.push(['disconnect'])};
 const f=fixture({hdr:false,feed});f.message({type:'settings',enabled:false,retainFeed:true});
 f.message({type:'feed-result',token:'open',accepted:true});f.disconnect();
 assert.deepEqual(calls,[['configure',true,true],['result',true],['disconnect']],'feed admission uses only the existing scoped port and releases on disconnect');
 assert.equal(f.v.playCalls,0,'routing never forces playback');
}

{
 const calls=[],start={configure:(m,p)=>calls.push(['configure',m.feedStartToken,!!p]),tick:owned=>calls.push(['tick',owned]),disconnect:()=>calls.push(['disconnect'])};
 const f=fixture({hdr:false,start});f.message({type:'settings',enabled:false,feedStartToken:'feed-tap'});f.tick();
 assert.deepEqual(calls.slice(0,2),[['configure','feed-tap',true],['tick',false]],'bounded start receives only scoped settings and ownership');
 f.message({type:'play-native',id:'abcdefghijk'});f.message({type:'claim',id:'abcdefghijk'});f.tick();assert.deepEqual(calls.at(-1),['tick',true],'native ownership cancels deferred initial Play');
 f.disconnect();assert.deepEqual(calls.at(-1),['disconnect']);
}

{
 const calls=[];const f=fixture({hdr:false,codec:{configure:m=>calls.push(m.preferH264)}});
 f.message({type:'settings',enabled:false,preferH264:true});f.message({type:'settings',enabled:false,preferH264:false});
 assert.deepEqual(calls,[true,false],'clone preference reaches codec filter without native playback or transport');assert.equal(f.v.playCalls,0);
}

{
 const calls=[],browse={active:true,setSender:fn=>calls.push(['sender',!!fn]),command:m=>calls.push(['command',m.action]),layout:()=>calls.push(['layout']),disconnect:()=>calls.push(['disconnect'])};
 const f=fixture({browse});f.enable();assert.equal(f.sent.length,0,'browsing PiP source retains browser ownership');
 f.message({type:'browse-pip',id:'abcdefghijk',action:'enter'});assert.deepEqual(calls.at(-1),['command','enter']);f.tick();assert.ok(calls.some(c=>c[0]==='layout'));
 f.disconnect();assert.ok(calls.some(c=>c[0]==='disconnect'));
}

{
 const f=fixture({hdr:false});f.message({type:'settings',enabled:true,nativeSdrTest:true});
 assert.equal(f.sent[0].type,'sdr');assert.equal(f.sent[0].hdr,false);assert.equal(f.v.paused,true);
 f.message({type:'claim',id:'abcdefghijk'});
 f.message({type:'release',id:'abcdefghijk',position:25,resume:false,bypass:false});
 assert.equal(f.v.paused,true);f.v.paused=false;f.events.play();assert.equal(f.sent.at(-1).type,'sdr');
}
for(const options of [{restricted:true},{ad:true},{hidden:true}]) {
 const f=fixture({hdr:false,...options});f.message({type:'settings',enabled:true,nativeSdrTest:true});
 assert.equal(f.sent.length,0);assert.equal(f.v.paused,false);
}
{
 const f=fixture({hdr:false});f.response.videoDetails.isMfk=true;f.message({type:'settings',enabled:true,nativeSdrTest:true});assert.equal(f.sent.length,0);
 const off=fixture({hdr:false});off.message({type:'settings',enabled:true,nativeSdrTest:false});assert.equal(off.sent.length,0);
 const paused=fixture({hdr:false});paused.v.paused=true;paused.message({type:'settings',enabled:true,nativeSdrTest:true});assert.equal(paused.sent.length,0);
 const failed=fixture({hdr:false});failed.message({type:'settings',enabled:true,nativeSdrTest:true});failed.message({type:'release',id:'abcdefghijk',position:17,resume:true});failed.tick();assert.equal(failed.sent.length,1,'resolver failure falls back without a loop');
}

// Synthetic transport IDs and descriptors: do not copy signed playback data into tests.
{
 const raw='251;synthetic-transport';
 const descriptor=(id)=>({id,name:'Fixture soundtrack',isDefault:false,isAutoDubbed:id.endsWith('.10')});
 for(const id of ['en-US.4','en-US.10','fr-FR.10','zh-Hant.3']){
  const f=fixture({audioTrack:{id:raw,renamedInternalKey:descriptor(id)},tracks:[{id:'251;another',jb:descriptor('es.3')}]});
  f.enable();assert.equal(f.sent[0].audioId,id,'retain exact variant, region and dub selection');
 }
 const listed=fixture({audioId:raw,tracks:[{id:raw,jb:descriptor('en-US.4')}]});listed.enable();assert.equal(listed.sent[0].audioId,'en-US.4');
 for(const track of [
  {id:raw},
  {id:raw,jb:{id:'en-US.4',name:'Missing type markers'}},
  {id:raw,jb:descriptor('en-US.4'),other:descriptor('en-US.10')},
  {id:raw,jb:descriptor('en-US')},
  {id:raw,captionTracks:[descriptor('en-US.4')]}
 ]){
  const f=fixture({audioTrack:track,tracks:[{id:'251;unselected',jb:descriptor('en-US.4')}]});
  f.enable();assert.equal(f.sent[0].audioId,raw,'unknown/ambiguous selection must fail safely, not choose another track');
 }
 const direct=fixture({audioTrack:{id:'fr-FR.10',jb:descriptor('en-US.4')}});direct.enable();assert.equal(direct.sent[0].audioId,'fr-FR.10','existing stable IDs are not overridden');
 const conflict=fixture({audioTrack:{id:raw,jb:descriptor('en-US.4')},tracks:[{id:raw,jb:descriptor('en-US.10')}]});conflict.enable();assert.equal(conflict.sent[0].audioId,raw,'conflicting copies remain unresolved');
 const sdr=fixture({hdr:false,audioTrack:{id:raw,jb:descriptor('fr-FR.10')}});sdr.message({type:'settings',enabled:true,sdrEnabled:true});
 // The same snapshot is used for explicit/native playback as well as HDR admission.
 sdr.message({type:'play-native',id:'abcdefghijk'});assert.equal(sdr.sent.find(m=>m.type==='native')?.audioId,'fr-FR.10');
}

{
 const f=fixture({audioId:'fr-FR.10',tracksError:true});f.enable();assert.equal(f.sent[0].audioId,'fr-FR.10','track list failure must not erase the selected soundtrack');
 const mapped=fixture({audioTrack:{id:'251;fixture',jb:{id:'en-US.4',name:'Fixture',isDefault:true,isAutoDubbed:false}},tracksError:true});mapped.enable();assert.equal(mapped.sent[0].audioId,'en-US.4');
}
