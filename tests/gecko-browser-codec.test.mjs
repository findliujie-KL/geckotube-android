import assert from 'node:assert/strict';
import vm from 'node:vm';
import {readFileSync} from 'node:fs';
const source=readFileSync(new URL('../app/src/main/assets/extensions/youtube/browser-codec.js',import.meta.url),'utf8');
function fixture({saved=null,origin='https://m.youtube.com',subframe=false,wrapped=false,legacySaved=null}={}){
 let exports=0;const stored=new Map(saved===null?[]:[['__htgH264CompatibilityV1',saved]]);
 if(legacySaved!==null)stored.set('__htgClonePipH264',legacySaved);
 const page={localStorage:{getItem:k=>stored.get(k)??null,setItem:(k,v)=>stored.set(k,v)},MediaSource:{isTypeSupported:()=>true},ManagedMediaSource:{isTypeSupported:()=>true},HTMLMediaElement:{prototype:{canPlayType:()=> 'probably'}}};
 const window=wrapped?{wrappedJSObject:page}:page;window.top=subframe?{}:window;
 const context={window,location:{origin},String,exportFunction:fn=>{exports++;return fn}};vm.runInNewContext(source,context);
 return {page,api:context.HarmoBrowserCodec,stored,exports:()=>exports};
}
{
 const f=fixture({wrapped:true,saved:'true'});assert.equal(f.exports(),3,'patch real page constructors rather than content-world copies');
 for(const type of ['video/webm; codecs="vp9"','video/mp4; codecs="av01.0.08M.08"','video/mp4; codecs="vp09.00.51.08"']){
  assert.equal(f.page.MediaSource.isTypeSupported(type),false,type);assert.equal(f.page.ManagedMediaSource.isTypeSupported(type),false);assert.equal(f.page.HTMLMediaElement.prototype.canPlayType(type),'');
 }
 for(const type of ['video/mp4; codecs="avc1.640028"','audio/webm; codecs="opus"','audio/mp4; codecs="mp4a.40.2"']){
  assert.equal(f.page.MediaSource.isTypeSupported(type),true,type);assert.equal(f.page.HTMLMediaElement.prototype.canPlayType(type),'probably');
 }
 f.api.configure({preferH264:false});assert.equal(f.page.MediaSource.isTypeSupported('video/mp4; codecs="av01"'),true,'off restores original capability result');assert.equal(f.stored.get('__htgH264CompatibilityV1'),'false');
 f.api.configure({preferH264:true});assert.equal(f.page.MediaSource.isTypeSupported('video/webm; codecs="vp9"'),false);
}
{
 const f=fixture({saved:'false'});assert.equal(f.page.MediaSource.isTypeSupported('video/mp4; codecs="av01"'),true,'saved off is respected at document start before native settings');
}
for(const options of [{origin:'https://accounts.google.com'},{subframe:true}])assert.equal(fixture(options).api,undefined);
console.log('Browser H.264 preference: early page-realm filtering, AV1/VP9 exclusion, original AVC/audio capabilities, persisted off and reversible settings passed');

for(const options of [{},{legacySaved:'true'}]){
 const f=fixture(options);
 assert.equal(f.page.MediaSource.isTypeSupported('video/mp4; codecs="av01.0.08M.08"'),true,'fresh install/upgrade starts with original AV1 capabilities');
 assert.equal(f.page.MediaSource.isTypeSupported('video/webm; codecs="vp9"'),true,'legacy clone preference cannot enable compatibility');
 assert.equal(f.page.HTMLMediaElement.prototype.canPlayType('video/webm; codecs="vp9"'),'probably');
}
