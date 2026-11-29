import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { stripTypeScriptTypes } from 'node:module';
import vm from 'node:vm';
const source=await readFile(new URL('../shared/src/BrowserMiniplayer.ts',import.meta.url),'utf8');
const {INSTALL_BROWSER_MINIPLAYER,browserMiniplayerScript}=await import('data:text/javascript;base64,'+Buffer.from(stripTypeScriptTypes(source)).toString('base64'));
function fixture() {
 const events=new Map(), actions=[],routes=[]; let state=1, mini=false, kids=false;
 const location={origin:'https://www.youtube.com',href:'https://www.youtube.com/watch?v=testVideo01',pathname:'/watch',search:'?v=testVideo01',assign:u=>routes.push(['load',u])};
 const player={classList:{contains:n=>n==='ytp-player-minimized'?mini:false},getPlayerResponse:()=>({videoDetails:{videoId:'testVideo01'}}),getVideoData:()=>({isMfk:kids}),getPlayerState:()=>state};
 const video={paused:false,ended:false};
 const app={get miniplayerIsActive(){return mini;},fire:(name,detail)=>{actions.push([name,detail.actionName]);if(name==='yt-action'){mini=true;location.pathname='/';location.search='';}else{routes.push(['spa',detail.endpoint]);location.pathname=new URL(detail.endpoint.commandMetadata.webCommandMetadata.url,location.origin).pathname;}}};
 const context=vm.createContext({window:{},location,URL,AbortController,Promise,setTimeout,clearTimeout,
  document:{getElementById:()=>player,querySelector:s=>s==='ytd-app'?app:s==='video.html5-main-video'?video:s==='ytd-watch-flexy'?{hasAttribute:()=>false}:null,addEventListener:(n,f)=>events.set(n,f)},
  fetch:async()=>({ok:true,json:async()=>({endpoint:endpoint('/feed/history')})})});
 vm.runInContext(INSTALL_BROWSER_MINIPLAYER,context);
 return {context,events,actions,routes,video,location,player,mini:context.window.__foldMini,setState:v=>state=v,setKids:v=>kids=v,setMini:v=>mini=v};
}
function endpoint(url){return {commandMetadata:{webCommandMetadata:{url}},browseEndpoint:{browseId:'fixture'}};}
async function settled(f){for(let i=0;i<60&&f.mini.state().status==='pending';i++) await new Promise(r=>setTimeout(r,5));return f.mini.state();}
{
 const f=fixture();const mini=f.mini;vm.runInContext(INSTALL_BROWSER_MINIPLAYER,f.context);assert.equal(f.mini,mini);assert.equal(f.events.size,2,'one listener per event');
 const j=f.mini.start('/feed/history','navigate',endpoint('/feed/history'));await settled(f);
 assert.equal(f.mini.state().status,'handled');assert.equal(j.token,f.mini.state().token);
 assert.equal(f.actions[0][1],'yt-activate-miniplayer-from-watch-action');
 assert.equal(f.routes[0][0],'spa');assert.equal(f.video.paused,false,'do not pause or restart browser media');
}
{
 const f=fixture();f.mini.start('','back');await settled(f);assert.equal(f.mini.state().status,'handled');assert.equal(f.mini.active(),true);assert.equal(f.routes.length,0,'YouTube owns Back during minimize; no second Back');
}
for(const setup of [f=>{f.video.paused=true;f.setState(2);},f=>f.setKids(true),f=>{f.context.window.__foldNative=true;},f=>{f.video.ended=true;},f=>{f.location.pathname='/shorts/testVideo01';},f=>{f.player.getPlayerResponse=()=>({videoDetails:{videoId:'previous001'}});}]){
 const f=fixture();setup(f);assert.equal(f.mini.start('/feed/history').status,'unavailable');assert.equal(f.actions.length,0);
}
for(const url of ['https://example.com/','/watch?v=newVideo001','/shorts/newVideo001','/logout','/signin','/redirect?q=example.com','#comments']){
 const f=fixture();assert.equal(f.mini.start(url).status,'unavailable',url);assert.equal(f.actions.length,0);
}
{
 const f=fixture();f.setMini(true);f.video.paused=true;f.setState(2);f.mini.start('/feed/history','navigate',endpoint('/feed/history'));await settled(f);
 assert.equal(f.mini.state().status,'handled');assert.equal(f.actions.filter(a=>a[0]==='yt-action').length,0);assert.equal(f.video.paused,true,'existing paused miniplayer stays paused');
}
{
 const f=fixture();let resolve;f.context.fetch=()=>new Promise(r=>resolve=r);f.mini.start('/feed/history');f.mini.cancel();resolve({ok:true,json:async()=>({endpoint:endpoint('/feed/history')})});await new Promise(r=>setImmediate(r));assert.equal(f.actions.length,0,'cancelled URL resolution cannot later minimize or navigate');
}
{
 const f=fixture();let resolve;f.context.fetch=()=>new Promise(r=>resolve=r);f.mini.start('/feed/history');f.context.window.__foldNative=true;resolve({ok:true,json:async()=>({endpoint:endpoint('/feed/history')})});await new Promise(r=>setImmediate(r));assert.equal(f.actions.length,0,'native ownership cancels a pending browser transition');
}
{
 const f=fixture();let stopped=false;f.events.get('click')({button:0,target:{closest:()=>({href:'https://www.youtube.com/feed/history',target:'',hasAttribute:()=>false})},preventDefault(){stopped=true;},stopImmediatePropagation(){}});await settled(f);assert.equal(stopped,true);assert.equal(f.mini.state().status,'handled');
}
{
 const f=fixture();f.events.get('click')({button:0,ctrlKey:true,target:{closest:()=>{throw Error('modified click must be ignored');}}});assert.equal(f.actions.length,0);
 const job=JSON.parse(vm.runInContext(browserMiniplayerScript('navigate',"/results?search_query=a'\"b"),f.context));assert.ok(job.token);f.mini.cancel();
}
{
 const f=fixture();f.setMini(true);let prevented=false;
 f.events.get('click')({button:0,target:{closest:()=>({href:'https://www.youtube.com/watch?v=newVideo001',target:'',hasAttribute:()=>false})},preventDefault(){prevented=true;},stopImmediatePropagation(){}});
 assert.equal(prevented,true);assert.equal(f.routes[0][0],'load','new-video selection exposes its watch URL for HDR/restriction routing');
}
console.log('Browser Miniplayer scenarios passed. HarmonyOS fullscreen layout assertions are excluded from this portable suite.');
