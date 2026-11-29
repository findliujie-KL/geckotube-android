import assert from 'node:assert/strict';
import vm from 'node:vm';
import {readFileSync} from 'node:fs';
const read=p=>readFileSync(new URL('../'+p,import.meta.url),'utf8');
const script=read('app/src/main/assets/extensions/youtube/website-home.js');
function fixture({origin='https://m.youtube.com',subframe=false}={}){
 const events={},sent=[];let throws=false;
 const window={addEventListener:(k,f,c)=>{assert.equal(c,true);events[k]=f}};window.top=subframe?{}:window;
 const location={origin,href:origin+'/watch?v=abcdefghijk'};
 const context={window,location};vm.runInNewContext(script,context);const api=context.HarmoWebsiteHome;
 const port={postMessage:m=>{if(throws)throw Error('closed');sent.push(m)}};
 function click({logo=true,header=true,link=null,...extra}={}){
  let prevented=false,stopped=false;
  const logoElement={closest:selector=>header?{}:null};
  events.click?.({isTrusted:true,button:0,target:{closest:selector=>selector==='ytm-home-logo'?(logo?logoElement:null):link},preventDefault(){prevented=true},stopImmediatePropagation(){stopped=true},...extra});
  return {prevented,stopped};
 }
 return {api,sent,location,click,configure:on=>api?.configure({websiteHome:on},port),throwSend:()=>throws=true};
}
for(const path of ['/','/watch?v=abcdefghijk','/@example','/feed/subscriptions']){
 const f=fixture();f.location.href=f.location.origin+path;f.configure(true);
 assert.deepEqual(f.click(),{prevented:true,stopped:true});assert.equal(f.sent[0].type,'website-home');assert.equal(f.sent[0].from,f.location.href);
 assert.equal(f.location.href,f.location.origin+path,'page adapter never navigates the playing source itself');
}
for(const extra of [{logo:false},{header:false},{isTrusted:false},{defaultPrevented:true},{button:1},{ctrlKey:true},{metaKey:true},{shiftKey:true},{altKey:true},{link:{target:'_blank',hasAttribute:()=>false}},{link:{target:'',hasAttribute:()=>true}}]){
 const f=fixture();f.configure(true);assert.equal(f.click(extra).prevented,false);assert.equal(f.sent.length,0);
}
{const f=fixture();f.configure(false);assert.equal(f.click().prevented,false);f.configure(true);f.api.disconnect();assert.equal(f.click().prevented,false);}
{const f=fixture();f.configure(true);f.throwSend();assert.equal(f.click().prevented,true,'closed bridge cannot navigate/replace source');}
for(const args of [{origin:'https://www.youtube.com'},{origin:'https://evil.example'},{subframe:true}])assert.equal(fixture(args).api,undefined);
const main=read('app/src/main/java/com/harmotube/android/MainActivity.kt');
assert.match(main,/onWebsiteHome=\{if\(inFullscreen \|\| settingsPane!=null\)false else \{home\(\);true\}\}/,'website logo shares exact native Home behavior');
assert.match(main,/onWebsiteHome=null/,'stopped Activity cannot own logo callback');
const bridge=read('app/src/main/java/com/harmotube/android/HdrBridge.kt');
assert.match(bridge,/tab.id==app.store.state.selectedTabId && tab.content.url==s.optString\("from"\) && trusted\(tab.content.url\)\)onWebsiteHome\?\.invoke\(\)/,'logo request validates selected source and URL');
console.log('Website Home: trusted mobile logo only, source preservation, guards and shared native Home action passed');
