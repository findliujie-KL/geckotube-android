// Prototype compatibility: prefer browser H.264, keeping audio and native HDR transport untouched.
(() => {
  if(!['https://m.youtube.com','https://www.youtube.com'].includes(location.origin) || window.top!==window)return;
  const page=window.wrappedJSObject || window,key='__htgH264CompatibilityV1';
  let enabled=false;
  try{enabled=page.localStorage.getItem(key)==='true';}catch{}
  const blocked=type=>enabled && /video\//i.test(String(type||'')) && /webm|vp0?9|av01/i.test(String(type||''));
  const expose=fn=>typeof exportFunction==='function'?exportFunction(fn,page):fn;
  for(const name of ['MediaSource','ManagedMediaSource']){
    const target=page[name];if(typeof target?.isTypeSupported!=='function')continue;
    const original=target.isTypeSupported;
    try{target.isTypeSupported=expose(function(type){return blocked(type)?false:original.call(this,type);});}catch{}
  }
  const prototype=page.HTMLMediaElement?.prototype;
  if(typeof prototype?.canPlayType==='function'){
    const original=prototype.canPlayType;
    try{prototype.canPlayType=expose(function(type){return blocked(type)?'':original.call(this,type);});}catch{}
  }
  globalThis.HarmoBrowserCodec={configure(m){
    enabled=m.preferH264===true;
    try{page.localStorage.setItem(key,String(enabled));}catch{}
  }};
})();
