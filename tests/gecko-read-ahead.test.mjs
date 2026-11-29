import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import vm from 'node:vm';
const source=readFileSync(new URL('../app/src/main/assets/extensions/youtube/page-read-ahead.js',import.meta.url),'utf8');
function fixture({hidden=false,saveData=false}={}) {
  const images=Array.from({length:15},()=>({loading:'lazy',getBoundingClientRect:()=>({width:100,height:100,top:900,bottom:1000,left:0,right:100})}));
  const far={loading:'lazy',getBoundingClientRect:()=>({width:100,height:100,top:3000,bottom:3100,left:0,right:100})};
  let tick; const window={addEventListener(){}};window.top=window;
  const context={window,location:{pathname:'/watch',origin:'https://m.youtube.com'},navigator:{connection:{saveData}},innerHeight:800,innerWidth:400,document:{addEventListener(){},visibilityState:hidden?'hidden':'visible',querySelectorAll:()=>[far,...images]},setInterval:fn=>{tick=fn;}};
  vm.runInNewContext(source,context);
  context.GeckoTubeHomeAhead.select(true);return {images,far};
}
const active=fixture();assert.equal(active.images.filter(i=>i.loading==='eager').length,12);assert.equal(active.far.loading,'lazy');
for(const options of [{hidden:true},{saveData:true}])assert.ok(fixture(options).images.every(i=>i.loading==='lazy'));
// The Home renderer supplies localized image sources before assigning img.src.
const attributes=new Map();
const root={setAttribute:(k,v)=>attributes.set(k,v),getAttribute:k=>attributes.get(k),
  removeAttribute:k=>attributes.delete(k),appendChild(){}};
const src='https://i.ytimg.com/vi/abcdefghijk/selected.jpg';
const grid={};
const img={src:'',currentSrc:'',hasAttribute:()=>false,getBoundingClientRect:()=>({width:400}),
  closest:s=>s==='ytm-rich-grid-renderer'?grid:{data:{contentImage:{thumbnailViewModel:{image:{sources:[{width:640,url:src}]}}}}}};
const row={parentElement:grid,getBoundingClientRect:()=>({top:100,bottom:325,width:400}),querySelector:()=>img};
const doc={documentElement:root,elementFromPoint:()=>({closest:()=>row}),visibilityState:'visible',hidden:false,
  querySelector:s=>s.startsWith('ytm-browse')?grid:null,querySelectorAll:()=>[],createElement:()=>({}),addEventListener(){}};
const win={addEventListener(){}};win.top=win;
let update;
const home={window:win,document:doc,location:new URL('https://m.youtube.com/'),URL,URLSearchParams,innerWidth:400,innerHeight:800,
  scrollY:0,devicePixelRatio:2,navigator:{connection:{}},setInterval:f=>(update=f,1)};
vm.runInNewContext(source,home);
home.GeckoTubeHomeAhead.select(true);
update();
assert.equal(attributes.get('data-geckotube-home-ahead'),'normal');
assert.equal(img.src,src);
home.GeckoTubeHomeAhead.select(false);
assert.equal(attributes.size,0,'retained but unselected feed must stop');
home.navigator.connection.saveData=true;home.GeckoTubeHomeAhead.select(true);
assert.equal(attributes.size,0);
home.navigator.connection.saveData=false;home.location=new URL('https://m.youtube.com/watch?v=abcdefghijk');update();
assert.equal(attributes.size,0,'watch recommendations never paginate early');
console.log('Home pagination, exact card artwork, tab visibility and Data Saver guards passed');
