import assert from 'node:assert/strict';
import vm from 'node:vm';
import {readFileSync} from 'node:fs';
const code=readFileSync(new URL('../app/src/main/assets/mobile.js',import.meta.url),'utf8');
function fixture({origin='https://m.youtube.com',restricted=false,hdr=false,alreadyPlaying=false}={}) {
 let listener, timer;
 class Video {paused=!alreadyPlaying;currentTime=42;pause(){this.paused=true}play(){this.paused=false;return Promise.resolve()}}
 const video=new Video(), messages=[];
 const location={origin,href:origin+'/watch?v=abcdefghijk',pathname:'/watch'};
 const response={videoDetails:{videoId:'abcdefghijk',isMfk:restricted},streamingData:{adaptiveFormats:[{qualityLabel:hdr?'1080p HDR':'1080p'}]}};
 const player={getPlayerResponse:()=>response,getAudioTrack:()=>({id:'original'}),classList:{contains:()=>false}};
 const window={HarmoBridge:{postMessage:s=>messages.push(JSON.parse(s))}};window.top=window;window.window=window;
 const document={getElementById:()=>player,querySelector:s=>s==='video'?video:player,querySelectorAll:()=>[video],addEventListener:(_,f)=>listener=f};
 const context=vm.createContext({window,document,location,URL,HTMLVideoElement:Video,setInterval:f=>timer=f,Number,JSON});vm.runInContext(code,context);
 return {window,video,messages,location,response,play(){video.paused=false;listener({target:video})},tick(){timer?.()}};
}
{
 const f=fixture();f.play();assert.equal(f.messages.length,1);assert.equal(f.messages[0].audioId,'original');assert.equal(f.messages[0].position,42);assert.equal(f.video.paused,true);
 f.play();assert.equal(f.messages.length,1,'ownership suppresses browser retries');
 f.window.HarmoMobile.release(63,true);assert.equal(f.video.currentTime,63);f.play();assert.equal(f.messages.length,1,'fallback does not re-resolve in a loop');
}
{const f=fixture({restricted:true,hdr:true});f.play();assert.equal(f.messages.length,0);assert.equal(f.video.paused,false)}
{const f=fixture({hdr:true});f.window.HarmoMobile.preferNative=false;f.play();assert.equal(f.messages[0].action,'native','HDR wins over browser preference')}
{const f=fixture();f.window.HarmoMobile.preferNative=false;f.play();assert.equal(f.messages.length,0)}
{const f=fixture({alreadyPlaying:true});assert.equal(f.messages.length,1,'late injection captures active playback')}
{
 const f=fixture();f.play();f.location.href='https://m.youtube.com/watch?v=xxxxxxxxxxx';f.response.videoDetails.videoId='xxxxxxxxxxx';f.window.HarmoMobile.preferNative=false;f.play();assert.equal(f.messages[1].action,'browser','new browser video relinquishes native ownership');
}
{const f=fixture({origin:'https://accounts.google.com'});assert.equal(f.window.HarmoMobile,undefined,'no bridge code on Google sign-in pages')}
console.log('Mobile bridge tests passed');
