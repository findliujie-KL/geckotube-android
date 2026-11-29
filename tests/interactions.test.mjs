import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { stripTypeScriptTypes } from 'node:module';
import vm from 'node:vm';

const index = await readFile(new URL('../reference/harmony/ControllerMethods.ets', import.meta.url), 'utf8');
const guard = await readFile(new URL('../shared/src/BrowserPlaybackGuard.ts', import.meta.url), 'utf8');
const { resumeIntentScript, RELEASE_NATIVE_MARKER_SCRIPT, NATIVE_PAUSE_SCRIPT } = await import('data:text/javascript;base64,' + Buffer.from(stripTypeScriptTypes(guard)).toString('base64'));
// Execute the actual controller methods with a fake player/Web controller, excluding ArkUI builders.
const names = ['surfaceTap', 'toggleNativePlayback', 'resumeNativePlayback', 'restoreLoadPlayback', 'reloadQuality', 'setDefaultPlayer', 'refreshPlayerModePage', 'setSmoothPlayerSwitching', 'setDefaultResolution', 'browse', 'pauseWeb', 'releaseWeb', 'restoreWindowFocus', 'playerKey', 'captionsEnabled', 'setCaptions', 'setCaptionExperiment'];
const methods = names.map(name => {
  const match = index.match(new RegExp('^  private (?:async )?' + name + '\\([^]*?^  }', 'm'));
  assert.ok(match, name);
  return match[0];
}).join('\n');
const resolver = await readFile(new URL('../shared/src/YouTubeResolver.ts', import.meta.url), 'utf8');
const resolverCode = stripTypeScriptTypes(resolver.replace(/^import .*NetworkKit.*\r?\n/m,'').replace(/^import .*PlaybackPolicy.*\r?\n/m,''));
const { captionTrackEnabled, captionLabel } = await import('data:text/javascript;base64,' + Buffer.from(resolverCode).toString('base64'));
const Controller = vm.runInNewContext(stripTypeScriptTypes('class Controller {\n' + methods + '\n}\nController'), {
  console, resumeIntentScript, RELEASE_NATIVE_MARKER_SCRIPT, NATIVE_PAUSE_SCRIPT, captionTrackEnabled, captionLabel,
  KeyCode: { KEYCODE_BACK: 2 }, KeyType: { Down: 0, Up: 1 },
  videoIdFromUrl: url => new URL(url).searchParams.get('v') || ''
});
function fixture() {
  const c = new Controller(); const events = [];
  Object.assign(c, { playing: true, fullPlayer: true, controlsVisible: false, nativeMode: true, preferNative: true, smoothPlayerSwitching: true,
    hdrRequired: false, resolving: false, routingSerial: 0, browserUrl: 'https://www.youtube.com/watch?v=testVideo01',
    player: { play: () => events.push('play'), pause: () => events.push('pause') },
    focusPlayer: () => {}, revealControls() { this.controlsVisible = true; },
    settings: { putSync: (k,v) => events.push([k,v]), flush: () => Promise.resolve() },
    controller: { getUrl: () => 'https://www.youtube.com/watch?v=testVideo01', refresh: () => events.push('refresh'), runJavaScript: s => { events.push(['script',s]); return Promise.resolve(); }, setAudioMuted: v => events.push(['mute',v]) },
    watchInBrowser: () => events.push('browser'), startPiP: () => events.push('pip'), stopNativeForBrowser: () => events.push('stop'),
    displayedPosition: () => 123.5, openVideo: (...args) => events.push(args), currentId: 'testVideo01'
  });
  return { c, events };
}
{
  const {c,events}=fixture(); c.surfaceTap();
  assert.equal(c.controlsVisible,true); assert.deepEqual(events,[], 'first full-screen tap reveals controls only');
  c.surfaceTap(); assert.deepEqual(events,['pause']);
}
for (const playing of [true,false]) {
  const {c,events}=fixture(); c.playing=playing; c.reloadQuality(2);
  assert.deepEqual(events, [['testVideo01',123.5,undefined,playing,true]], 'quality preserves the intended playback state');
  c.loadAutoplay=playing; c.restoreLoadPlayback();
  assert.equal(events.at(-1), playing?'play':'pause');
  const count=events.length; c.restoreLoadPlayback(); assert.equal(events.length,count,'only restore once');
}
{
  const {c,events}=fixture(); c.playing=false; c.resolving=true; c.pendingAutoplay=true;
  c.reloadQuality(0); assert.equal(events[0][3],true,'rapid quality reload does not sample transient stopped state');
}
for (const preferNative of [false,true]) {
  const {c,events}=fixture(); c.nativeMode=false; c.smoothPlayerSwitching=false; c.preferNative=!preferNative;
  c.setDefaultPlayer(preferNative); await new Promise(resolve=>setImmediate(resolve));
  assert.equal(events.filter(e=>e==='refresh').length,1,'default-off mode switch reloads exactly once');
  assert.equal(c.refreshNeedsPlay,true,'refreshed page requires user Play');
  assert.equal(c.resumeId,preferNative?'testVideo01':'');
  assert.equal(events.includes('play'),false);
  c.setDefaultPlayer(preferNative); assert.equal(events.filter(e=>e==='refresh').length,1,'same selection is a no-op');
}
{
  const {c,events}=fixture(); c.smoothPlayerSwitching=false; c.pipActive=true;
  c.returnFromPiP=async()=>{events.push('restore');return true;};
  c.setDefaultPlayer(false); await new Promise(resolve=>setImmediate(resolve));
  assert.deepEqual(events.filter(e=>typeof e==='string'),['restore','stop','refresh'],'restore PiP and stop old native before reload');
}
{
  const {c,events}=fixture(); c.nativeMode=false; c.resumeHDR=true; c.resumeId='testVideo01';
  c.smoothPlayerSwitching=false; c.setDefaultPlayer(false); await new Promise(resolve=>setImmediate(resolve));
  assert.equal(c.resumeId,'testVideo01','refresh mode retains mandatory HDR resume');
}
{
  const {c,events}=fixture(); c.nativeMode=true; let finish;
  c.returnFromPiP=()=>new Promise(resolve=>{finish=resolve;});
  const task=c.refreshPlayerModePage(c.routingSerial); c.routingSerial++; finish(true); await task;
  assert.deepEqual(events,[],'stale restore completion must not stop or reload a newer session');
}
{
  const {c,events}=fixture(); c.setSmoothPlayerSwitching(false);
  assert.deepEqual(events,[['experimentalSmoothPlayerSwitching',false]],'experiment switch only persists, without changing playback');
}
for (const nativeMode of [true,false]) {
  const {c,events}=fixture(); c.nativeMode=nativeMode; c.setDefaultPlayer(false); c.setDefaultPlayer(true);
  assert.equal(events.some(e=>typeof e==='string'),false,'changing preference must not invoke transport or handoff');
  assert.equal(events.some(e=>Array.isArray(e) && e[0]==='mute'),false,'mode selection does not touch audio');
}
{
  const {c,events}=fixture(); c.nativeMode=false; c.resumeHDR=true; c.resumeId='testVideo01';
  c.setDefaultPlayer(false);
  assert.equal(c.resumeId,'testVideo01','Browser preference cannot disarm a paused HDR resume');
  assert.equal(events.some(e=>typeof e==='string'),false);
}
{
  const {c,events}=fixture(); c.setDefaultResolution(0);
  assert.equal(c.defaultHeight,720); assert.deepEqual(events,[['defaultResolution',720]],'saved quality does not reload current video');
}
{
  const {c,events}=fixture(); c.preferNative=false; c.playing=false; c.resumeNativePlayback();
  assert.deepEqual(events,['browser'],'next native resume applies the browser preference');
  events.length=0; c.hdrRequired=true; c.resumeNativePlayback(); assert.deepEqual(events,['play'],'HDR remains native');
}
for (const playing of [true,false]) {
  const {c,events}=fixture(); c.loaded={}; c.playing=playing;
  await c.browse(); assert.deepEqual(events,[playing?'pip':'stop']);
}
{
  const {c,events}=fixture(); c.nativeMode=false;
  c.controller.runJavaScript=()=>Promise.reject(new Error('Page not ready'));
  c.releaseWeb(); await new Promise(resolve=>setImmediate(resolve));
  assert.ok(events.filter(e=>Array.isArray(e)&&e[0]==='mute').every(e=>e[1]===false), 'failed handoff cannot retain ArkWeb mute');
}
{
  const {c,events}=fixture();
  c.controller.pauseAllMedia=()=>events.push('suspend');
  c.controller.resumeAllMedia=()=>events.push('resume-all');
  c.pauseWeb(); await new Promise(resolve=>setImmediate(resolve));
  assert.equal(events.includes('suspend'),false,'native ownership must not suspend the retained ArkWeb media pipeline');
  assert.deepEqual(events.filter(e=>Array.isArray(e)&&e[0]==='mute'),[['mute',true]]);
  c.nativeMode=false; c.resumeId=''; c.releaseWeb(); await new Promise(resolve=>setImmediate(resolve));
  assert.ok(events.some(e=>Array.isArray(e)&&e[0]==='mute'&&e[1]===false));
  assert.equal(events.includes('resume-all'),false,'a paused browser return must not start media through ArkWeb');
}
{
  const {c,events}=fixture(); let finish;
  c.controller.runJavaScript=()=>new Promise(resolve=>{finish=resolve;});
  c.controller.pauseAllMedia=()=>events.push('suspend');
  c.releaseWeb=()=>events.push('release');
  c.pauseWeb(); c.pauseWeb(); c.nativeMode=false; finish();
  await new Promise(resolve=>setImmediate(resolve));
  assert.equal(events.includes('suspend'),false); assert.ok(events.includes('release'),'late pause completion relinquishes browser ownership');
}
// Real injected script: arming changes no transport; actual Play is intercepted, ads and editable fields are excluded.
{
  let state=1, pauses=0; const handlers=new Map();
  const video={currentTime:42.25,ended:false,pause(){pauses++;state=2;}};
  let ad=false;
  const player={getPlayerState:()=>state,getPlayerResponse:()=>({videoDetails:{videoId:'testVideo01'}}),classList:{contains:()=>ad}};
  const page=vm.createContext({window:{},URL,location:{href:'https://www.youtube.com/watch?v=testVideo01'},document:{
    querySelector:()=>video,getElementById:()=>player,addEventListener:(name,fn)=>handlers.set(name,fn)
  }});
  vm.runInContext(resumeIntentScript('testVideo01'),page);
  assert.equal(pauses,0); assert.equal(state,1);
  state=2; let prevented=false;
  const event={type:'click',target:{closest:()=>true},preventDefault(){prevented=true;},stopImmediatePropagation(){}};
  ad=true; handlers.get('click')(event); assert.equal(pauses,0);
  ad=false; handlers.get('click')(event); assert.equal(pauses,1); assert.equal(prevented,true);
  assert.equal(page.window.__foldNativeResumeRequest.position,42.25);
  page.window.__foldNative=false; vm.runInContext(resumeIntentScript(''),page);
  handlers.get('play')({target:video}); assert.equal(pauses,1,'browser preference removes interception without playing');
}
{
  const {c,events}=fixture(); c.appBackground=false; c.browsingWithPiP=false; c.pipActive=false;
  c.focusPlayer=()=>events.push('focus');
  const main={showWindow: async options=>events.push(['show',options.focusOnShow])};
  await c.restoreWindowFocus(main); assert.deepEqual(events,[['show',true],'focus']);
  events.length=0; c.appBackground=true; await c.restoreWindowFocus(main); assert.deepEqual(events,[], 'never reactivate a minimized window');
  c.appBackground=false; c.pipActive=true; await c.restoreWindowFocus(main); assert.deepEqual(events,[], 'never steal PiP focus');
}
{
  const {c,events}=fixture(); c.browsingWithPiP=false; c.onBackPress=()=>{events.push('back');return true;};
  assert.equal(c.playerKey({keyCode:2,type:0}),true);
  assert.equal(c.playerKey({keyCode:2,type:1}),true); assert.deepEqual(events,['back'],'Back is handled once before focused selector dispatch');
}
{
  const {c,events}=fixture(); const manual={languageCode:'zh',name:{simpleText:'Chinese'}};
  const auto={languageCode:'en',kind:'asr',name:{simpleText:'English'}};
  Object.assign(c,{creatorCaptions:true,autoCaptions:true,selectedCaption:'en:asr',captionSources:[manual,auto],loaded:{captions:[manual,auto]},
    captionKey:t=>t.languageCode+':'+(t.kind||''),applyCaption:()=>events.push('apply'),loadPageDetails:()=>{}});
  c.setCaptionExperiment(false,false);
  assert.equal(c.captions.length,1); assert.equal(c.captions[0],auto); assert.equal(c.selectedCaption,'en:asr');
  assert.equal(events.includes('apply'),false,'disabling the other category must retain the selected track');
  c.setCaptionExperiment(false,true); assert.equal(c.selectedCaption,''); assert.equal(c.captions.length,0); assert.ok(events.includes('apply'));
  events.length=0; c.setCaptionExperiment(true,false); assert.equal(c.captions[0],manual); assert.equal(c.captions.length,1);
  c.selectedCaption='zh:'; c.setCaptionExperiment(true,true); c.setCaptionExperiment(false,false);
  assert.equal(c.selectedCaption,''); assert.ok(events.includes('apply'),'disabling selected category removes subtitles even when another category stays on');
}
console.log('Controller tap, reload, deferred mode, paused PiP, mute-race and browser Play-intent tests passed.');
