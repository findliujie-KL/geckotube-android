import assert from 'node:assert/strict';
import vm from 'node:vm';
import {readFileSync} from 'node:fs';
const source=readFileSync(new URL('../app/src/main/assets/browser-audio.js',import.meta.url),'utf8');
function fixture(origin='https://m.youtube.com') {
 const messages=[],events={};let tick;
 const video={paused:false,ended:false,currentTime:20,duration:120,readyState:4,playCalls:0,pause(){this.paused=true},play(){this.playCalls++;this.paused=false;return Promise.resolve()}};
 const window={HarmoAudio:{postMessage:s=>messages.push(JSON.parse(s))}};window.top=window;
 const document={title:'Fixture - YouTube',querySelector:()=>video,addEventListener:(name,fn)=>events[name]=fn};
 vm.runInNewContext(source,{window,document,location:{origin},setInterval:fn=>tick=fn,Number,JSON,Math});
 return {video,window,messages,events,tick:()=>tick?.()};
}
{
 const f=fixture();assert.equal(f.messages[0].playing,true);assert.equal(f.messages[0].title,'Fixture');
 f.window.HarmoBrowserAudio.command('pause');f.tick();assert.equal(f.messages.at(-1).playing,false);assert.equal(f.video.playCalls,0,'heartbeat must not undo a user pause');
 f.window.HarmoBrowserAudio.command('play');assert.equal(f.video.playCalls,1);
 f.window.HarmoBrowserAudio.command('seekBy',10000);assert.equal(f.video.currentTime,30);
 f.window.HarmoBrowserAudio.command('seekTo',999000);assert.equal(f.video.currentTime,120);
 f.video.ended=true;f.events.ended();assert.equal(f.messages.at(-1).ended,true);assert.equal(f.messages.at(-1).playing,false);
}
{const f=fixture('https://accounts.google.com');assert.equal(f.window.HarmoBrowserAudio,undefined);assert.equal(f.messages.length,0)}
{const f=fixture();f.video.duration=Infinity;f.video.currentTime=NaN;f.tick();assert.equal(f.messages.at(-1).duration,0);assert.equal(f.messages.at(-1).position,0)}
console.log('Browser audio reporting, explicit controls, pause preservation and origin tests passed');
