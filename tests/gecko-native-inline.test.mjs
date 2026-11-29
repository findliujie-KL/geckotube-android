import assert from 'node:assert/strict';import vm from 'node:vm';import {readFileSync} from 'node:fs';
const read=p=>readFileSync(new URL('../'+p,import.meta.url),'utf8');
function fixture({origin='https://m.youtube.com',subframe=false}={}){
 const sent=[],events={},docEvents={},frames=new Map(),attrs=new Map(),vars=new Map();let serial=0,style=null,overlays=[],headerOn=true;
 const window={addEventListener:(k,f)=>events[k]=f,visualViewport:{addEventListener(){}}};window.top=subframe?{}:window;
 const location={origin,href:origin+'/watch?v=abcdefghijk',pathname:'/watch'};
 const root={style:{setProperty:(k,v)=>vars.set(k,v)},setAttribute:(k,v)=>attrs.set(k,v),removeAttribute:k=>attrs.delete(k)};
 const rect=(x,y,width,height)=>({x,y,width,height,left:x,right:x+width,top:y,bottom:y+height});
 const movie={getBoundingClientRect:()=>rect(0,48,432,243)};
 const container={getBoundingClientRect:()=>rect(0,Number.parseFloat(vars.get('--htg-native-top')||48),432,Number.parseFloat(vars.get('--htg-native-height')||243))};
 const header={hidden:false,getAttribute:()=>null,getBoundingClientRect:()=>headerOn?rect(0,0,432,48):rect(0,-48,432,48)};
 const video={currentTime:0};
 const document={body:{},head:{appendChild:s=>style=s},documentElement:root,getElementById:k=>k==='movie_player'?movie:k==='player-container-id'?container:style,querySelector:s=>s==='#movie_player video'?video:header,querySelectorAll:()=>overlays,createElement:()=>({}),addEventListener:(k,f)=>docEvents[k]=f};
 const context={window,document,location,innerWidth:432,innerHeight:840,URL,Date,Math,JSON,Number,MutationObserver:class{observe(){}},requestAnimationFrame:f=>{frames.set(++serial,f);return serial},cancelAnimationFrame:k=>frames.delete(k),setInterval(){},queueMicrotask:f=>f(),getComputedStyle:()=>({visibility:'visible',display:'block',opacity:'1'})};
 vm.runInNewContext(read('app/src/main/assets/extensions/youtube/native-inline.js'),context);const api=context.HarmoNativeInline;
 const port={postMessage:m=>sent.push(m)};
 return {api,sent,attrs,vars,location,video,context,get style(){return style},configure:id=>api?.configure({inlineNativeId:id},port),frame(){const fs=[...frames.values()];frames.clear();fs.forEach(f=>f());},layout:()=>api.command({action:'enter',id:'abcdefghijk'}),modal(y=0,h=500){overlays=[{hidden:false,getAttribute:()=>null,getBoundingClientRect:()=>rect(0,y,432,h)}]},clearModal(){overlays=[]},tick(){events.scroll?.();const fs=[...frames.values()];frames.clear();fs.forEach(f=>f());},headerOff(){headerOn=false;},click(url,extra={}){let prevented=false;events.click?.({isTrusted:true,button:0,target:{closest:()=>({href:url,target:'',hasAttribute:()=>false})},preventDefault(){prevented=true},stopImmediatePropagation(){},...extra});return prevented;},seek(seconds){video.currentTime=seconds;docEvents.seeking({target:video});}};
}
{
 const f=fixture();assert.equal(f.attrs.size,0);f.configure('abcdefghijk');f.frame();
 assert.ok(f.attrs.has('data-htg-inline-native'));assert.equal(f.sent.at(-1).type,'native-inline-geometry');assert.equal(f.sent.at(-1).rect.y,48);assert.equal(f.sent.at(-1).rect.height,243);
 assert.equal(f.sent.at(-1).occluded,false);assert.match(f.style.textContent,/html\[data-htg-inline-native\]/,'CSS is native-owner scoped');
 assert.match(f.style.textContent,/min-height:var\(--htg-native-height\)!important;box-sizing:border-box!important;padding:0!important/,'placeholder does not add YouTube aspect padding to player height');
 const count=f.sent.length;f.tick();assert.equal(f.sent.length,count,'unchanged geometry is not repeatedly bridged');
 f.modal(291,500);f.tick();assert.equal(f.sent.at(-1).occluded,false,'comments below video do not hide native surface');
 f.modal();f.tick();assert.equal(f.sent.at(-1).occluded,true,'overlapping website dialog hides presentation for touch access');
 f.clearModal();f.tick();assert.equal(f.sent.at(-1).occluded,false);f.headerOff();f.tick();assert.equal(f.sent.at(-1).rect.y,0);
 f.api.command({action:'leave'});assert.equal(f.attrs.has('data-htg-inline-native'),false,'leaving restores website layout');
}
{
 const f=fixture();f.configure('abcdefghijk');f.frame();
 f.api.command({action:'browse',id:'abcdefghijk'});f.frame();
 assert.ok(f.attrs.has('data-htg-native-browse'),'native PiP collapses the inline area');
 f.configure('abcdefghijk');assert.ok(f.attrs.has('data-htg-native-browse'),'settings refresh preserves PiP layout');
 f.api.command({action:'enter',id:'abcdefghijk'});f.frame();assert.equal(f.attrs.has('data-htg-native-browse'),false,'return restores inline layout');
 f.api.command({action:'browse',id:'abcdefghijk'});f.frame();f.api.command({action:'leave'});assert.equal(f.attrs.has('data-htg-native-browse'),false,'close restores site layout');
}
{
 const f=fixture();f.configure('abcdefghijk');f.frame();
 assert.equal(f.click('https://m.youtube.com/watch?v=abcdefghijk&t=1m2s'),true);assert.equal(f.sent.at(-1).seconds,62);assert.equal(f.sent.at(-1).type,'native-inline-seek');
 f.seek(100);assert.equal(f.sent.at(-1).seconds,100,'website chapter seeks route to native without forcing Play');
 assert.equal(f.click('https://m.youtube.com/watch?v=abcdefghijk&t=20',{ctrlKey:true}),false);
 assert.equal(f.click('https://evil.example/watch?v=abcdefghijk&t=20'),false);
 assert.equal(f.click('https://m.youtube.com/watch?v=lmnopqrstuv'),false,'new video retains website navigation');assert.equal(f.sent.at(-1).type,'native-inline-gone');assert.equal(f.attrs.size,0);
}
{const f=fixture();f.configure('abcdefghijk');f.frame();f.location.href='https://m.youtube.com/watch?v=lmnopqrstuv';f.tick();assert.equal(f.sent.at(-1).type,'native-inline-gone');assert.equal(f.attrs.size,0);}
{const f=fixture();f.configure('abcdefghijk');f.frame();f.api.disconnect();assert.equal(f.attrs.size,0);}
for(const args of [{origin:'https://www.youtube.com'},{origin:'https://evil.example'},{subframe:true}])assert.equal(fixture(args).api,undefined);
const host=read('app/src/main/java/com/harmotube/android/NativeInlineHost.kt');
assert.ok(host.includes('as? SurfaceView'),'HDR host requires SurfaceView');assert.ok(!host.includes('TextureView'),'do not tone-map native HDR through TextureView');
assert.ok(!/setMediaSource|resolveOptions|HttpDataSource/.test(host),'presentation does not create a second stream/resolver');
assert.match(host,/fun handoff\(\)\{if\(!active\)return;cleanup\(false\);fallback\(\)\}/,'separate player handoff does not finish service');
const main=read('app/src/main/java/com/harmotube/android/MainActivity.kt');assert.match(main,/prefs.getBoolean\("inline_native",true\)/,'prototype is enabled for this build with setting fallback');
assert.match(main,/inlineNative.active\)\{inlineNative.userLeave\(\);return\}/,'native Home bypasses browser cloning');
const source=read('app/src/main/java/com/harmotube/android/NativePlaybackService.kt');assert.match(source,/BoundedMediaDataSource.Factory/,'bounded transport remains the service source');
console.log('Inline native: scoped pin/geometry, modal occlusion, source replacement, timestamp routing, SurfaceView and fallback/PiP ownership passed');

assert.match(host,/setFullscreenButtonClickListener \{ on -> fullscreen\(on\) \}/,'fullscreen lives in Media3 bottom controls');
assert.match(host,/setShowPreviousButton\(false\);setShowNextButton\(false\)/,'play and seek controls stay centered without extra skip buttons');
const selectors=read('app/src/main/java/com/harmotube/android/NativeExtras.kt');
assert.ok(selectors.includes('control("Quality ▾","Video quality",chooseQuality)'));
assert.ok(selectors.includes('control("1× ▾","Playback speed",chooseSpeed)'));
for(const source of [host,read('app/src/main/java/com/harmotube/android/NativeHdrActivity.kt')]) {
 assert.ok(source.includes('app,::chooseQuality,::chooseSpeed)'));
 assert.ok(!source.includes('setTitle("Player settings")'));
}
assert.match(host,/setFullscreenButtonState\(on\)/,'fullscreen button reflects expansion');

const gestures=read('app/src/main/java/com/harmotube/android/InlineGesturePlayerView.kt');
assert.ok(gestures.includes('if (seek(side)) showHint(side, steps)'), 'each accepted seek updates the cumulative hint');
assert.ok(gestures.includes('NativePlaybackPolicy.SEEK_INCREMENT_MS / 1000'));
assert.match(host,/clearSeekHint\(\)/,'hint is removed before PiP');
assert.match(source,/setSeekBackIncrementMs\(NativePlaybackPolicy.SEEK_INCREMENT_MS\)/);
assert.match(source,/setSeekForwardIncrementMs\(NativePlaybackPolicy.SEEK_INCREMENT_MS\)/);

const pipActivity=read('app/src/main/java/com/harmotube/android/NativeBrowsePipActivity.kt');
assert.match(host,/PlayerView\.switchTargetView\(p,source,target\)/,'same service player moves to PiP');
assert.match(host,/PlayerView\.switchTargetView\(p,target,playerView\)/,'same player returns to inline');
assert.match(pipActivity,/view\?\.player=null;host\?\.browsePipClosed\(\)/,'dismissal releases playback');
assert.match(main,/if\(inlineNative\.browsingPip\)inlineNative\.stop\(false\)/,'replacement stops old native playback first');
assert.match(read('app/src/main/java/com/harmotube/android/RetainedHome.kt'),/suppressPreviews[^\n]*app\.nativePipHost\?\.browsingPip==true/,'native PiP suppresses feed preview audio');
