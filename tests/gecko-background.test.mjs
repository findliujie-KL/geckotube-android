import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import vm from 'node:vm';
const source=readFileSync(new URL('../app/src/main/assets/extensions/youtube/browser-background.js',import.meta.url),'utf8');
function fixture({loggedIn=false,origin='https://m.youtube.com',subframe=false}={}) {
 let hidden=false,login=loggedIn,paused=false,plays=0;
 const listeners={};const pageDocument={};
 const page={ytcfg:{get:key=>key==='LOGGED_IN'?login:undefined}};
 const document={wrappedJSObject:pageDocument,get hidden(){return hidden},get visibilityState(){return hidden?'hidden':'visible'},inAndroidPipMode:false,querySelectorAll:()=>[{pause:()=>paused=true,play:()=>plays++}]};
 const window={wrappedJSObject:page,addEventListener:(name,fn)=>listeners[name]=fn};window.top=subframe?{}:window;
 const timers=[];let now=0;const context={window,document,location:{origin},exportFunction:fn=>fn,Date:{now:()=>now},setTimeout:fn=>(timers.push(fn),timers.length),clearTimeout:()=>{}};vm.createContext(context);vm.runInContext(source,context);
 return {transfer:()=>context.HarmoBrowserBackground?.transfer(),expire:()=>{now+=1600;timers.forEach(fn=>fn());},context,document,pageDocument,setHidden:value=>hidden=value,setLogin:value=>login=value,paused:()=>paused,plays:()=>plays,
 configure:settings=>context.HarmoBrowserBackground?.configure(settings),event:()=>{let stopped=false;listeners.visibilitychange?.({stopImmediatePropagation:()=>stopped=true});return stopped}};
}
const on={backgroundAudio:true,signedOutBackground:true};
{
 const f=fixture();f.setHidden(true);assert.equal(f.event(),false,'default is off');assert.equal(Object.hasOwn(f.pageDocument,'hidden'),false);
 f.configure(on);assert.equal(f.pageDocument.hidden,false);assert.equal(f.pageDocument.visibilityState,'visible');assert.equal(f.document.hidden,true,'isolated/native guards see real visibility');assert.equal(f.event(),true);
 assert.equal(f.plays(),0);assert.equal(f.paused(),false,'background compatibility never forces play/pause');
 f.setLogin(true);assert.equal(f.pageDocument.hidden,false);assert.equal(f.event(),true,'signed-in non-Premium sessions use the enabled experiment');
 f.setLogin(undefined);assert.equal(f.event(),true,'account detection is not required for opt-in compatibility');
 f.setLogin(false);f.document.inAndroidPipMode=true;assert.equal(f.event(),true);assert.equal(f.paused(),true,'PiP dismissal remains explicit stop');
 f.configure({});assert.equal(Object.hasOwn(f.pageDocument,'hidden'),false,'disconnect/off restores descriptors');assert.equal(f.event(),false);
}
{
 const f=fixture();const original=()=>true;Object.defineProperty(f.pageDocument,'hidden',{configurable:true,get:original});
 f.configure(on);f.configure({backgroundAudio:false,signedOutBackground:true});assert.equal(Object.getOwnPropertyDescriptor(f.pageDocument,'hidden').get,original);
 f.configure(on);f.configure({backgroundAudio:true,signedOutBackground:false});assert.equal(f.event(),false);
}
for(const options of [{origin:'https://accounts.google.com'},{subframe:true}])assert.equal(fixture(options).context.HarmoBrowserBackground,undefined);
for(const loggedIn of [false,true,undefined]){const f=fixture({loggedIn});f.setHidden(true);assert.equal(f.event(),false,'all account states default off');f.configure(on);assert.equal(f.event(),true);f.configure({});assert.equal(f.event(),false);}
console.log('Gecko background experiment: opt-in across account states, real visibility, no autoplay, PiP stop and reversible settings passed');

{
 const f=fixture();f.transfer();f.setHidden(true);assert.equal(f.event(),true,'foreground display transfer suppresses transient hide');assert.equal(f.document.hidden,true);
 f.expire();assert.equal(f.event(),false,'transfer does not enable background playback');assert.equal(Object.hasOwn(f.pageDocument,'hidden'),false);
 f.configure(on);f.transfer();f.expire();assert.equal(f.event(),true,'existing opted-in background behavior survives transfer');
 f.configure({});assert.equal(f.event(),false,'disconnect restores real visibility');
}
