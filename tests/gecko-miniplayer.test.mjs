import assert from 'node:assert/strict';
import vm from 'node:vm';
import {readFileSync} from 'node:fs';
const source=readFileSync(new URL('../app/src/main/assets/extensions/youtube/browser-video-presentation.js',import.meta.url),'utf8');
const navigation=readFileSync(new URL('../app/src/main/assets/extensions/youtube/legacy/miniplayer-navigation.js',import.meta.url),'utf8');
function fixture({legacy=true,origin='https://m.youtube.com',subframe=false}={}){
 const classes=new Set(),events={},timers=[],navigations=[];
 const location={origin,href:origin+'/watch?v=abcdefghijk',pathname:'/watch',assign:url=>navigations.push(url)};
 const v={paused:false,ended:false,currentTime:22,duration:120,videoWidth:1920,videoHeight:1080,playCalls:0,pauseCalls:0,pause(){this.paused=true;this.pauseCalls++},play(){this.paused=false;this.playCalls++;return Promise.resolve()}};
 const calls=[];let sitePaused=false;
 const player={
  playVideo(){calls.push('playVideo');sitePaused=false;v.paused=false;},
  pauseVideo(){calls.push('pauseVideo');sitePaused=true;v.paused=true;},
  seekTo(time){calls.push('seekTo');v.currentTime=time;},
  setSize(width,height){calls.push(['setSize',width,height]);},
 };
 const root={classList:{add:s=>classes.add(s),remove:s=>classes.delete(s)}};
 const nativeOuter={width:432,height:840};const resizes=[];
 const window={devicePixelRatio:1,innerWidth:432,innerHeight:840,Event:class{constructor(type){this.type=type}},dispatchEvent:e=>resizes.push(e.type)};
 Object.defineProperties(window,{outerWidth:{configurable:true,get:()=>nativeOuter.width},outerHeight:{configurable:true,get:()=>nativeOuter.height}});
 window.top=subframe?{}:window;
 const context={window,location,URL,Number,String,Math,Date,document:{documentElement:root,querySelector:()=>v,querySelectorAll:()=>[],getElementById:()=>({wrappedJSObject:player,parentElement:{classList:{add(){}},getBoundingClientRect:()=>({width:window.innerWidth})}}),addEventListener:(n,fn)=>events[n]=fn},setTimeout:fn=>(timers.push(fn),timers.length),clearTimeout:id=>{if(id>0)timers[id-1]=()=>{}}};
 vm.runInNewContext(source,context);
 if(legacy)vm.runInNewContext(navigation,context);
 function click(url,extra={}){let prevented=false;const a={href:url,target:'',hasAttribute:()=>false};events.click({button:0,target:{closest:()=>a},preventDefault(){prevented=true},stopImmediatePropagation(){},...extra});return prevented;}
 return {window,nativeOuter,resizes,calls,sitePaused:()=>sitePaused,api:context.HarmoBrowserPresentation,nav:context.HarmoLegacyMiniNavigation,v,classes,location,click,timers,navigations};
}
{
 const f=fixture();f.api.command({action:'enter',id:'abcdefghijk'});assert.equal(f.api.active,true);assert.ok(f.classes.has('harmotube-miniplayer'));
 assert.equal(f.v.playCalls,0,'shrinking never restarts playback');assert.equal(f.v.pauseCalls,0,'shrinking never pauses playback');
 f.api.command({action:'seek',id:'xxxxxxxxxxx',position:70});assert.equal(f.v.currentTime,22,'stale commands ignored');
 f.api.command({action:'seek',id:'abcdefghijk',position:70});assert.equal(f.v.currentTime,70);
 f.api.command({action:'seek',id:'abcdefghijk',position:999});assert.equal(f.v.currentTime,120);
 f.api.command({action:'seek',id:'abcdefghijk',position:NaN});assert.equal(f.v.currentTime,120);
 f.api.command({action:'toggle',id:'abcdefghijk'});assert.equal(f.v.paused,true);
 f.api.command({action:'leave',id:'abcdefghijk'});assert.equal(f.v.paused,true,'expand preserves paused intent');assert.equal(f.api.active,false);
 f.api.command({action:'enter',id:'abcdefghijk'});f.api.command({action:'toggle',id:'abcdefghijk'});assert.equal(f.v.paused,false);
 f.api.command({action:'close',id:'abcdefghijk'});assert.equal(f.v.paused,true,'close stops audio');assert.equal(f.api.active,false);
}
{
 const f=fixture();f.api.command({action:'enter',id:'abcdefghijk'});f.v.duration=Infinity;assert.equal(f.api.status().duration,0,'live streams disable finite seeking');
 f.location.href='https://m.youtube.com/watch?v=xxxxxxxxxxx';assert.equal(f.api.status(),null);assert.equal(f.api.active,false);assert.equal(f.classes.size,0,'navigation clears crop');
}
{
 const f=fixture();const sent=[];f.nav.setBrowseHandler((url,token)=>{sent.push({url,token});return true});
 for(const url of ['https://evil.example/','https://m.youtube.com/watch?v=xxxxxxxxxxx','https://m.youtube.com/shorts/xxxxxxxxxxx'])assert.equal(f.click(url),false);
 assert.equal(f.click('https://m.youtube.com/',{ctrlKey:true}),false);
 assert.equal(f.click('https://m.youtube.com/'),true);assert.equal(sent.length,1);
 f.nav.result({action:'browse-result',id:'abcdefghijk',token:sent[0].token,accepted:true});f.timers.forEach(fn=>fn());assert.equal(f.navigations.length,0,'accepted browse keeps original document');
 assert.equal(f.click('https://m.youtube.com/results?search_query=test'),true);f.timers.at(-1)();assert.equal(f.navigations.length,1,'timeout restores ordinary navigation');
}
{
 const f=fixture();f.nav.setBrowseHandler(()=>false);assert.equal(f.click('https://m.youtube.com/'),false,'unavailable or paused playback leaves navigation untouched');
}
for(const options of [{origin:'https://accounts.google.com'},{subframe:true}])assert.equal(fixture(options).api,undefined);
console.log('Gecko miniplayer: retained playback, pause intent, seeking, stale IDs, live streams, safe browse interception and timeout passed');

{
 const f=fixture();f.api.command({action:'enter',id:'abcdefghijk'});
 f.v.paused=true; // display detachment can pause an originally playing video
 f.api.command({action:'attached',id:'abcdefghijk'});assert.equal(f.v.paused,false);assert.deepEqual(f.calls,['playVideo']);
 f.v.paused=true;f.api.command({action:'attached',id:'abcdefghijk'});assert.equal(f.v.paused,true,'restore is one-shot, never an autoplay loop');
 f.api.command({action:'toggle',id:'abcdefghijk'});assert.equal(f.sitePaused(),false);assert.equal(f.v.playCalls,0,'resume uses the site controller, never raw element.play');
 f.api.command({action:'toggle',id:'abcdefghijk'});assert.equal(f.sitePaused(),true);
 f.api.command({action:'seek',id:'abcdefghijk',position:50});assert.equal(f.v.paused,true,'paused seek stays paused');assert.ok(f.calls.includes('seekTo'));
}
{
 const f=fixture();f.api.command({action:'enter',id:'abcdefghijk'});f.api.command({action:'cancel-resume',id:'abcdefghijk'});f.v.paused=true;
 f.api.command({action:'attached',id:'abcdefghijk'});assert.equal(f.v.paused,true,'explicit user media action cancels entry restoration');
}

{
 const f=fixture();f.v.paused=true;
 f.api.command({action:'enter',id:'abcdefghijk',resume:true});f.api.command({action:'attached',id:'abcdefghijk'});
 assert.equal(f.v.paused,false,'host preserves playing intent across a cancelled inline swipe touch');
 f.v.paused=true;f.api.command({action:'attached',id:'abcdefghijk'});assert.equal(f.v.paused,true,'gesture recovery remains one-shot');
}

{
 const f=fixture();f.window.devicePixelRatio=2.5;
 f.api.command({action:'enter',id:'abcdefghijk',windowWidthPx:1080,windowHeightPx:2100});
 f.nativeOuter.width=208;f.nativeOuter.height=117;f.window.innerWidth=208;f.window.innerHeight=117;
 const screenArea=432*936;
 assert.ok(f.nativeOuter.width*f.nativeOuter.height/screenArea<0.33,'the small Gecko view triggers the site PiP heuristic');
 assert.equal(f.window.outerWidth,432);assert.equal(f.window.outerHeight,840);
 assert.ok(f.window.outerWidth*f.window.outerHeight/screenArea>0.33,'the real browser window must not be classified as external PiP');
 assert.equal(f.window.innerWidth,208,'actual video viewport stays small');assert.equal(f.v.playCalls,0,'metrics do not start playback');
 f.api.command({action:'window-metrics',id:'xxxxxxxxxxx',windowWidthPx:1,windowHeightPx:1});assert.equal(f.window.outerWidth,432,'stale metrics rejected');
 f.api.updateWindow({windowWidthPx:2160,windowHeightPx:1080});assert.equal(f.window.outerWidth,864);assert.equal(f.window.outerHeight,432,'rotation updates parent window dimensions');
 f.api.command({action:'leave',id:'abcdefghijk'});f.api.status();assert.equal(f.window.outerWidth,864,'retain metrics until full-size display reattaches');
 f.nativeOuter.width=864;f.nativeOuter.height=432;f.timers.forEach(fn=>fn());assert.equal(f.window.outerWidth,864,'original getters restored');
 f.nativeOuter.width=700;assert.equal(f.window.outerWidth,700);
}
{
 const f=fixture();f.api.command({action:'enter',id:'abcdefghijk'});f.nativeOuter.width=200;
 f.api.disconnect();assert.equal(f.window.outerWidth,200,'port disconnection restores real metrics');
}

{
 const f=fixture();f.api.command({action:'enter',id:'abcdefghijk'});
 f.api.command({action:'leave',id:'abcdefghijk'});
 f.nativeOuter.width=208;f.api.command({action:'enter',id:'abcdefghijk',windowWidthPx:432,windowHeightPx:936});
 f.timers.forEach(fn=>fn());assert.equal(f.window.outerWidth,432,'a cancelled old cleanup must not unprotect re-entry');
 f.api.command({action:'close',id:'abcdefghijk'});assert.equal(f.window.outerWidth,208,'close restores original window metrics');
}
{
 const f=fixture();Object.defineProperty(f.window,'outerHeight',{configurable:false,value:840});
 f.api.command({action:'enter',id:'abcdefghijk'});f.nativeOuter.width=208;
 assert.equal(f.window.outerWidth,208,'partial installation failure restores the other metric');
}

{
 const f=fixture();f.api.command({action:'enter',id:'abcdefghijk',windowWidthPx:432,windowHeightPx:936});
 f.nativeOuter.width=208;f.window.innerWidth=208;
 f.api.command({action:'leave',id:'abcdefghijk'});f.api.command({action:'expanded',id:'abcdefghijk'});
 assert.equal(f.calls.length,0,'do not fit the normal player to the stale mini viewport');
 assert.equal(f.window.outerWidth,432,'retain protection while full-size viewport is pending');
 f.window.innerWidth=432;f.nativeOuter.width=432;f.timers.forEach(fn=>fn());
 assert.deepEqual(f.calls.at(-1),['setSize',432,243],'full-size viewport recalculates YouTube-owned dimensions');
 assert.equal(f.v.currentTime,22);assert.equal(f.v.playCalls,0,'expansion never seeks or forces playback');
}
{
 const f=fixture();f.api.command({action:'enter',id:'abcdefghijk'});f.api.command({action:'leave',id:'abcdefghijk'});
 f.api.command({action:'expanded',id:'abcdefghijk'});const count=f.calls.length;
 f.api.command({action:'enter',id:'abcdefghijk'});f.timers.forEach(fn=>fn());
 assert.equal(f.calls.length,count,'late expansion layout cannot resize a newly minimized player');
}

{
 const f=fixture({legacy:false});assert.equal(f.nav,undefined);
 f.api.command({action:'enter',id:'abcdefghijk'});assert.equal(f.api.active,true);
 f.api.command({action:'leave',id:'abcdefghijk'});assert.equal(f.api.active,false);
 assert.equal(f.v.paused,false,'shared system PiP styling survives removing legacy navigation without changing play intent');
}

{
 const f=fixture({legacy:false});f.window.devicePixelRatio=2.5;f.window.innerWidth=226;
 f.nativeOuter.width=226;f.nativeOuter.height=127;f.v.paused=true;
 f.api.updateWindow({clonePipVideoId:'abcdefghijk',windowWidthPx:1080,windowHeightPx:2520});
 assert.equal(f.window.outerWidth,432);assert.equal(f.window.outerHeight,1008);
 assert.equal(f.window.innerWidth,226);assert.equal(f.api.active,false,'clone does not activate legacy presentation');
 assert.equal(f.v.paused,true);assert.equal(f.v.playCalls,0);assert.equal(f.calls.length,0,'no media commands or player resizing');
 f.api.updateWindow({clonePipVideoId:'abcdefghijk',windowWidthPx:2520,windowHeightPx:1080});
 assert.equal(f.window.outerWidth,1008,'normal parent-window rotation propagates');
 f.api.updateWindow({clonePipVideoId:''});assert.equal(f.window.outerWidth,1008);
 f.api.updateWindow({clonePipVideoId:'abcdefghijk',windowWidthPx:1080,windowHeightPx:2520});
 f.timers.forEach(fn=>fn());assert.equal(f.window.outerWidth,432,'re-entry cancels stale cleanup');
 f.api.updateWindow({clonePipVideoId:''});f.timers.forEach(fn=>fn());
 assert.equal(f.window.outerWidth,226,'close restores native descriptor after bounded grace');
 f.api.updateWindow({clonePipVideoId:'xxxxxxxxxxx',windowWidthPx:1080,windowHeightPx:2520});
 assert.equal(f.window.outerWidth,226,'other video cannot own correction');
 f.api.updateWindow({clonePipVideoId:'abcdefghijk',windowWidthPx:1080,windowHeightPx:2520});f.api.disconnect();
 assert.equal(f.window.outerWidth,226,'disconnect restores original getters');
}
console.log('Gecko clone metrics: source-scoped correction, density/rotation, paused intent, no legacy UI, cleanup and re-entry passed');
