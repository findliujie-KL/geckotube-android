import assert from 'node:assert/strict';import vm from 'node:vm';import {readFileSync} from 'node:fs';
const read=p=>readFileSync(new URL('../'+p,import.meta.url),'utf8');
function fixture({origin='https://m.youtube.com',subframe=false}={}){
 const sent=[],events={};let header=null,candidates=[],panels=[],menus=[],toggles=[],clicks=0,blurs=0;
 const window={innerWidth:432,innerHeight:840};window.top=subframe?{}:window;
 const location={origin,href:origin+'/watch?v=abcdefghijk'};
 const body={tagName:'BODY'};
 const document={activeElement:body,querySelector:()=>header,querySelectorAll:selector=>selector==='ytm-engagement-panel'?panels:selector.startsWith('bottom-sheet-container')?menus:selector.startsWith('.ytp-settings-button')?toggles:candidates,addEventListener:(k,f)=>events[k]=f};
 const element=(tag='TEXTAREA',scope=null)=>({tagName:tag,type:'text',isConnected:true,isContentEditable:false,getBoundingClientRect:()=>({width:100,height:30}),closest:()=>scope,getAttribute:()=>null,blur(){blurs++;document.activeElement=body;},dispatchEvent(){},textContent:''});
 const context={window,document,location,KeyboardEvent:class{},getComputedStyle:()=>({visibility:'visible',display:'block'})};
 vm.runInNewContext(read('app/src/main/assets/extensions/youtube/website-back.js'),context);const api=context.HarmoWebsiteBack;
 const port={postMessage:m=>sent.push(m)};
 return {api,sent,location,document,events,element,menu({kind='dialog',close=true}={}){
 const b=element('BUTTON');b.getBoundingClientRect=()=>({width:40,height:40,left:0,right:40,top:0,bottom:40});b.getAttribute=()=>kind==='confirm'?'Cancel':'Close';b.click=()=>{clicks++;menus=[];};
 const m=element('DIV');m.getBoundingClientRect=()=>({width:300,height:200,left:50,right:350,top:100,bottom:300});m.contains=()=>false;m.matches=()=>kind==='player';
 m.querySelectorAll=s=>s==='button, [role="button"]'?(close&&kind!=='scrim'&&kind!=='player'?[b]:[]):s.startsWith('ytw-scrim')?(close&&kind==='scrim'?[b]:[]):[];
 if(kind==='nested'){const owner=element('BOTTOM-SHEET-CONTAINER');owner.getBoundingClientRect=m.getBoundingClientRect;owner.querySelectorAll=s=>s.startsWith('ytw-scrim')?[b]:[];m.closest=()=>owner;m.querySelectorAll=()=>[];}
 toggles=close&&kind==='player'?[b]:[];menus=[m];return m;
 },panel({hidden=false,offscreen=false,comments=true,close=true}={}){
 const button=element('BUTTON');button.getBoundingClientRect=()=>({width:48,height:48,left:376,right:424,top:311,bottom:359});button.click=()=>{clicks++;panels=[];};
 const p=element('YTM-ENGAGEMENT-PANEL');p.contains=()=>false;p.hidden=hidden;p.getBoundingClientRect=()=>({width:432,height:549,left:0,right:432,top:offscreen?1000:291,bottom:offscreen?1549:840});p.querySelector=()=>comments?{}:null;p.querySelectorAll=()=>close?[button]:[];panels=[p];return p;
 },get clicks(){return clicks},get blurs(){return blurs},run(extra={}){api.command({token:'request',from:location.href,...extra},port);return sent.at(-1)?.handled;},search({cancel=true,focused=true}={}){const input=element('INPUT');const back=element('BUTTON');back.click=()=>{clicks++;header=null;document.activeElement=body;};header={contains:p=>p===input,querySelectorAll:selector=>selector.startsWith('input')?[input]:(cancel?[back]:[])};if(focused)document.activeElement=input;return input;},comment({cancel=true,focused=true}={}){let editor;const button=element('BUTTON');button.textContent='Cancel';button.click=()=>{clicks++;editor.isConnected=false;candidates=[];};const scope={querySelectorAll:selector=>cancel?[button]:[]};editor=element('TEXTAREA',scope);candidates=[editor];if(focused){document.activeElement=editor;events.focusin({target:editor});}return editor;}};
}
{const f=fixture();assert.equal(f.run(),false,'ordinary playback declines website Back');}
for(const focused of [true,false]){const f=fixture();f.search({focused});assert.equal(f.run(),true);assert.equal(f.clicks,1);assert.equal(f.run(),false,'after search dismissal ordinary navigation can resume');}
{const f=fixture();f.search({cancel:false});assert.equal(f.run(),true);assert.equal(f.blurs,1,'unknown search variant safely blurs instead of PiP/exit');}
for(const focused of [true,false]){const f=fixture();f.comment({focused});assert.equal(f.run(),true);assert.equal(f.clicks,1);assert.equal(f.blurs,1);assert.equal(f.run(),false,'closed composer no longer consumes Back');}
{const f=fixture();const editor=f.comment({cancel:false});Object.defineProperty(editor,'value',{get(){throw Error('draft must not be read')},set(){throw Error('draft must not be overwritten')}});assert.equal(f.run(),true);assert.equal(f.clicks,0);assert.equal(f.run(),true,'still-visible unknown composer cannot fall through into PiP');}
{const f=fixture();const editor=f.comment();f.document.activeElement={tagName:'BODY'};assert.equal(f.run(),true,'composer remains detectable after keyboard has lost focus');}
{const f=fixture();f.comment();f.location.href='https://m.youtube.com/';f.document.activeElement={tagName:'BODY'};f.api.disconnect();f.document.querySelectorAll=()=>[];assert.equal(f.run(),false,'stale editor cannot consume a different route');}
{const f=fixture();const input=f.element('INPUT');f.document.activeElement=input;assert.equal(f.run(),true);assert.equal(f.run(),false,'ordinary input blur is consumed once');input.type='range';f.document.activeElement=input;assert.equal(f.run(),false,'player sliders do not count as typing');}
{const f=fixture();assert.equal(f.run({from:'https://m.youtube.com/'}),undefined,'stale request cannot change page');}
assert.equal(fixture({origin:'https://evil.example'}).api,undefined);assert.equal(fixture({subframe:true}).api,undefined);
const main=read('app/src/main/java/com/harmotube/android/MainActivity.kt');
const back=main.slice(main.indexOf('private fun back()'),main.indexOf('override fun onStart()'));
assert.ok(back.indexOf('consumeWebsiteBack(')<back.indexOf('fullscreen.onBackPressed()'),'website editing precedes fullscreen/PiP/app-exit decisions');
assert.match(back,/selectedTabId!=selected.id/,'late result validates selected source');
assert.match(main,/websiteBackJob\?\.cancel\(\);websiteBackJob=null/,'new input/lifecycle cancels pending app fallback');
const bridge=read('app/src/main/java/com/harmotube/android/HdrBridge.kt');assert.match(bridge,/withTimeoutOrNull\(500\)\{result.await\(\)\} \?: true/,'missing response cannot cause unintended app navigation');
console.log('Website Back: search/composer dismissal, keyboard-blurred draft, fallback preservation, stale source and normal playback paths passed');

{
 const f=fixture();f.panel();assert.equal(f.document.activeElement.tagName,'BODY');assert.equal(f.run(),true,'reading comments consumes Back without an editor');assert.equal(f.clicks,1,'close actual comments header control');assert.equal(f.run(),false,'closed panel releases ordinary Back');
}
{
 const f=fixture();f.panel();f.comment();assert.equal(f.run(),true);assert.equal(f.clicks,1,'composer cancellation has priority over comments window');assert.equal(f.run(),true);assert.equal(f.clicks,2,'next Back closes comments window');assert.equal(f.run(),false);
}
for(const options of [{hidden:true},{offscreen:true}]){const f=fixture();f.panel(options);assert.equal(f.run(),false,'hidden/offscreen panels cannot consume Back');assert.equal(f.clicks,0);}
{const f=fixture();f.panel({close:false});assert.equal(f.run(),true,'unknown visible comments panel blocks accidental PiP/exit');assert.equal(f.clicks,0);}
console.log('Comments panel Back: observed header Close, no-editor reading, composer priority, offscreen/unrelated exclusion and safe fallback passed');

{const f=fixture();f.panel({comments:false});assert.equal(f.run(),true);assert.equal(f.clicks,1,'description/general engagement panel closes without comments marker');}
for(const kind of ['dialog','confirm','scrim','player','nested']){const f=fixture();f.menu({kind});assert.equal(f.run(),true);assert.equal(f.clicks,1,'dismiss '+kind+' via close/cancel/scrim/settings toggle');assert.equal(f.run(),false);}
{const f=fixture();f.panel();f.menu();assert.equal(f.run(),true);assert.equal(f.clicks,1,'top modal closes before underlying engagement panel');assert.equal(f.run(),true);assert.equal(f.clicks,2);}
{const f=fixture();f.menu({close:false});assert.equal(f.run(),true);assert.equal(f.clicks,0,'unknown menu never falls through to PiP or confirms an action');}
console.log('Overlay Back: description, menu/dialog, cancellation-only confirmation, scrim fallback, player-settings toggle and layered priority passed');
