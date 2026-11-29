import assert from 'node:assert/strict';import vm from 'node:vm';import {readFileSync} from 'node:fs';
const source=readFileSync(new URL('../app/src/main/assets/extensions/youtube/menu-settings.js',import.meta.url),'utf8');
function fixture({origin='https://m.youtube.com',subframe=false,header=true,text='Open App'}={}){
 let refresh,click,closed=0;const sent=[];
 const button={textContent:text,isConnected:true,attrs:{},setAttribute(k,v){this.attrs[k]=v},removeAttribute(k){delete this.attrs[k]},closest:()=>({querySelector:()=>({click(){closed++}})})};
 const settings={textContent:'Settings',isConnected:true};
 const row=(href,text)=>{let display='flex',priority='';return {isConnected:true,querySelector:s=>s==='a[href]'?(href?{getAttribute:()=>href}:null):(text?{textContent:text}:null),style:{getPropertyValue:()=>display,getPropertyPriority:()=>priority,setProperty:(k,v,p)=>{display=v;priority=p},removeProperty:()=>{display='';priority=''}},get display(){return display;}};};
 const rows=[row('//myaccount.google.com/yourdata/youtube'),row(null,'Feedback'),row('//support.google.com/youtube/?src=web'),row('/other')];
 const menu={querySelector:()=>header?settings:null,querySelectorAll:s=>s==='ytm-menu-item'?rows:[button]};
 const document={querySelectorAll:()=>[menu]};const window={addEventListener:(k,f)=>click=f};window.top=subframe?{}:window;
 const context={URL,window,document,location:{origin,href:origin+'/watch?v=abcdefghijk'},MutationObserver:class{constructor(fn){refresh=fn}observe(){}}};vm.runInNewContext(source,context);
 const api=context.HarmoMenuSettings;
 return {api,button,settings,rows,sent,refresh:()=>refresh(),closed:()=>closed,configure:v=>api.configure({websiteSettings:v},{postMessage:m=>sent.push(m)}),click(extra={}){let stopped=false;click({isTrusted:true,button:0,target:{closest:()=>button},preventDefault(){stopped=true},stopImmediatePropagation(){},...extra});return stopped;}};
}
{
 const f=fixture();f.configure(true);assert.equal(f.button.textContent,'GeckoTube settings');f.refresh();assert.equal(f.button.textContent,'GeckoTube settings');assert(f.click());assert.equal(f.sent[0].type,'menu-settings');assert.equal(f.closed(),1);
 f.api.disconnect();assert.equal(f.button.textContent,'Open App');assert(!f.click());
 f.configure(true);f.button.textContent='Feedback';f.refresh();assert(!f.click(),'recycled button loses app action');assert.equal(f.button.textContent,'Feedback');
}
for(const options of [{header:false},{text:'Settings'},{text:'Feedback'},{text:'Open App settings'}]){const f=fixture(options);f.configure(true);assert(!f.click());assert.equal(f.sent.length,0);}
for(const extra of [{isTrusted:false},{defaultPrevented:true},{button:1},{ctrlKey:true},{metaKey:true},{shiftKey:true},{altKey:true}]){const f=fixture();f.configure(true);assert(!f.click(extra));assert.equal(f.sent.length,0);}
for(const options of [{origin:'https://evil.example'},{origin:'https://www.youtube.com'},{subframe:true}])assert.equal(fixture(options).api,undefined);
console.log('Menu settings: header scope, original styling, trusted action, sheet dismissal, disconnect and recycled-row restoration passed');

{const f=fixture();f.configure(true);assert.equal(f.settings.textContent,'YouTube Settings');assert.deepEqual(f.rows.map(r=>r.display),['none','none','none','flex']);f.refresh();f.api.disconnect();assert.equal(f.settings.textContent,'Settings');assert.deepEqual(f.rows.map(r=>r.display),['flex','flex','flex','flex']);}
