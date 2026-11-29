import assert from 'node:assert/strict';import vm from 'node:vm';import {readFileSync} from 'node:fs';
const read=p=>readFileSync(new URL('../'+p,import.meta.url),'utf8');
function fixture({origin='https://m.youtube.com',subframe=false,path='/'}={}){
 const events={},docEvents={},sent=[],created=[];let refresh,headerPresent=true,visibleSearch=true,searchWidth=48,searchHeight=48;
 const window={addEventListener:(k,f)=>events[k]=f};window.top=subframe?{}:window;
 const location={origin,href:origin+path};
 const makeSearch=()=>({getBoundingClientRect:()=>({width:visibleSearch?searchWidth:0,height:visibleSearch?searchHeight:0}),after(b){b.previousElementSibling=this;b.isConnected=true;}});
 let search=makeSearch();const hiddenSearch={getBoundingClientRect:()=>({width:0,height:0})};
 const header={querySelectorAll:()=>[hiddenSearch,search]};
 const svgElement=tag=>({tag,style:{},attrs:{},children:[],setAttribute(k,v){this.attrs[k]=v;},appendChild(c){this.children.push(c);}});
 const document={createElementNS:(ns,tag)=>svgElement(tag),hidden:false,fullscreenElement:null,querySelector:()=>headerPresent?header:null,addEventListener:(k,f)=>docEvents[k]=f,createElement:tag=>{const b={tag,style:{},attrs:{},children:[],appendChild(c){this.children.push(c);},isConnected:false,setAttribute(k,v){this.attrs[k]=v;},remove(){this.isConnected=false;}};created.push(b);return b;}};
 const context={window,document,location,URL,Object,MutationObserver:class{constructor(f){refresh=f}observe(){}},setInterval:f=>{refresh=f}};
 vm.runInNewContext(read('app/src/main/assets/extensions/youtube/home-settings.js'),context);const api=context.HarmoHomeSettings;
 const port={postMessage:m=>sent.push(m)};
 return {api,location,document,events,docEvents,sent,created,get button(){return created.findLast(b=>b.isConnected)},get search(){return search},size(w,h){searchWidth=w;searchHeight=h;refresh();},configure:on=>api?.configure({websiteSettings:on},port),refresh:()=>refresh?.(),replace(){search=makeSearch();refresh();},noSearch(){visibleSearch=false;refresh();},click(extra={}){let prevented=false,stopped=false;events.click?.({isTrusted:true,button:0,target:{closest:()=>this.button},preventDefault(){prevented=true},stopImmediatePropagation(){stopped=true},...extra});return {prevented,stopped};}};
}
{
 const f=fixture();f.configure(true);assert.ok(f.button);assert.equal(f.button.previousElementSibling,f.search,'gear is beside visible search, not hidden search form');
 assert.equal(f.button.type,'button');assert.equal(f.button.attrs['aria-label'],'GeckoTube settings');assert.equal(f.button.style.width,'48px');
 const button=f.button;f.refresh();assert.equal(f.button,button,'no replacement/duplicate during ordinary refresh');
 assert.deepEqual(f.click(),{prevented:true,stopped:true});assert.equal(f.sent[0].type,'website-settings');assert.equal(f.sent[0].from,f.location.href);
 f.replace();assert.equal(button.isConnected,false);assert.ok(f.button);assert.equal(f.button.previousElementSibling,f.search);
 f.location.href='https://m.youtube.com/watch?v=abcdefghijk';f.refresh();assert.equal(f.button,undefined,'remove outside Home without navigation');
 f.location.href='https://m.youtube.com/';f.refresh();assert.ok(f.button);f.api.disconnect();assert.equal(f.button,undefined);
}
for(const path of ['/feed/subscriptions','/watch?v=abcdefghijk','/shorts/abcdefghijk','/@example','/?v=abcdefghijk']){const f=fixture({path});f.configure(true);assert.equal(f.button,undefined);}
for(const flag of ['hidden','fullscreenElement']){const f=fixture();f.configure(true);f.document[flag]=true;f.refresh();assert.equal(f.button,undefined);}
for(const extra of [{isTrusted:false},{defaultPrevented:true},{button:1},{ctrlKey:true},{metaKey:true},{shiftKey:true},{altKey:true},{target:{closest:()=>({})}}]){const f=fixture();f.configure(true);assert.equal(f.click(extra).prevented,false);assert.equal(f.sent.length,0);}
{const f=fixture();f.configure(false);assert.equal(f.button,undefined);f.configure(true);f.noSearch();assert.equal(f.button,undefined);}
for(const args of [{origin:'https://www.youtube.com'},{origin:'https://evil.example'},{subframe:true}])assert.equal(fixture(args).api,undefined);
const main=read('app/src/main/java/com/harmotube/android/MainActivity.kt');assert.match(main,/onWebsiteSettings=\{if\(inFullscreen \|\| settingsPane!=null\)false else \{settings\(\);true\}\}/);assert.match(main,/onWebsiteSettings=null/);
const bridge=read('app/src/main/java/com/harmotube/android/HdrBridge.kt');assert.match(bridge,/tab.id==app.store.state.selectedTabId && tab.content.url==s.optString\("from"\) && RetainedHomeTabs.homepage\(tab.content.url\)\)onWebsiteSettings\?\.invoke/);
console.log('Home settings wrench: search adjacency, dedup/replacement, Home-only scope, trusted clicks, lifecycle cleanup and native settings routing passed');

{
 const f=fixture();f.configure(true);const b=f.button;assert.equal(b.style.height,'48px');assert.equal(b.style.padding,'0');assert.equal(b.style.alignItems,'center');
 const icon=b.children[0];assert.equal(icon.tag,'svg');assert.equal(icon.attrs.viewBox,'0 0 26 26');assert.equal(icon.attrs.width,'24');assert.equal(icon.attrs['aria-hidden'],'true');assert.equal(icon.children.length,1,'original wrench replaces gear');
 f.size(40,44);assert.equal(f.button,b,'resize does not replace button');assert.equal(b.style.width,'40px');assert.equal(b.style.height,'44px','hitbox follows actual search dimensions');
}
