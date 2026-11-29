// HarmoTube-owned feed navigation motion; preserve the website's buttons and destinations.
(() => {
  if(location.origin!=='https://m.youtube.com' || window.top!==window)return;
  let bar=null,route='',hidden=false,delta=0,lastY=0,lastInput=-Infinity,ignoreUntil=0,pending=false;
  let originalAria=null,originalInert=false;
  let chromeToken=-1,chromeBusy=false,settling=false,freezeTop=false,frame=0,stable=0,sample='',deadline=0;
  const now=()=>Date.now();
  const root=()=>document.scrollingElement || document.documentElement;
  const offset=()=>Math.max(0,Number(root()?.scrollTop)||0);
  const feed=()=>!/^\/(watch|shorts|live)(?:\/|$)/.test(location.pathname);
  const suspended=()=>!feed() || document.hidden || !!document.fullscreenElement ||
    document.documentElement?.classList.contains('harmotube-miniplayer') ||
    /^(INPUT|TEXTAREA|SELECT)$/.test(document.activeElement?.tagName || '') || document.activeElement?.isContentEditable;
  function release(){
    if(!bar)return;
    bar.classList.remove('harmotube-bottom-nav','harmotube-bottom-nav-hidden');
    if(originalAria===null)bar.removeAttribute('aria-hidden');else bar.setAttribute('aria-hidden',originalAria);
    bar.inert=originalInert;bar=null;
  }
  function show(on){
    hidden=!on;
    if(!bar)return;
    bar.classList.toggle('harmotube-bottom-nav-hidden',hidden);
    if(hidden)bar.setAttribute('aria-hidden','true');else bar.removeAttribute('aria-hidden');
    // A replaced/rebound bar can inherit HTG's previous disabled attributes.
    // While managed, interaction follows current visibility, never that stale snapshot.
    bar.inert=hidden;
  }
  function refresh(){
    pending=false;
    const key=location.pathname+location.search;
    if(key!==route){route=key;delta=0;lastY=offset();hidden=false;}
    if(suspended()){release();delta=0;lastY=offset();return;}
    if(bar?.isConnected){show(!hidden);return;}
    release();bar=document.querySelector('ytm-pivot-bar-renderer');
    if(!bar)return;
    const inherited=bar.classList.contains('harmotube-bottom-nav') || bar.classList.contains('harmotube-bottom-nav-hidden');
    originalAria=inherited?null:bar.getAttribute('aria-hidden');originalInert=!inherited && bar.inert===true;
    bar.classList.add('harmotube-bottom-nav');show(!hidden);lastY=offset();
  }
  function resetMotion(){delta=0;lastY=offset();lastInput=-Infinity;}
  const locked=()=>chromeBusy || settling;
  function geometry(){return [window.innerWidth,window.innerHeight,window.visualViewport?.width,window.visualViewport?.height,offset()].join(':');}
  function settle(){
    frame=0;if(!locked())return;
    const next=geometry();stable=next===sample?stable+1:0;sample=next;
    if((!chromeBusy && stable>=2) || now()>=deadline){
      chromeBusy=false;settling=false;resetMotion();
      if(freezeTop && !suspended()){refresh();show(true);}freezeTop=false;return;
    }
    frame=requestAnimationFrame(settle);
  }
  function queueSettle(){if(!frame)frame=requestAnimationFrame(settle);}
  function command(m){
    if(!Number.isSafeInteger(m.token) || m.token<chromeToken)return;
    if(m.token===chromeToken && m.active===chromeBusy)return;
    const wasLocked=locked(),newToken=m.token!==chromeToken;chromeToken=m.token;
    chromeBusy=m.active===true;
    if(!chromeBusy && !wasLocked && !newToken)return;
    settling=true;freezeTop=freezeTop || m.atTop===true || offset()<=4;
    stable=0;sample='';deadline=now()+1000;resetMotion();
    if(freezeTop && !suspended()){refresh();show(true);}queueSettle();
  }
  function input(){if(locked()){resetMotion();return;}lastInput=now();}
  function scroll(){
    refresh();
    const y=offset(),step=y-lastY;lastY=y;
    if(!bar)return;
    if(locked()){delta=0;if(freezeTop || y<=4)show(true);return;}
    if(y<=4){delta=0;show(true);return;}
    if(now()<ignoreUntil)return;
    if(now()-lastInput>1500 || !Number.isFinite(step))return;
    if(delta*step<0)delta=0;
    delta+=step;
    if(delta>=24){show(false);delta=0;}
    // Require a sustained upward return, rather than revealing on a small reversal.
    else if(delta<=-200){show(true);delta=0;}
  }
  function resize(){ignoreUntil=now()+120;resetMotion();if(locked()){stable=0;sample='';queueSettle();}}
  for(const event of ['touchstart','touchmove','wheel'])window.addEventListener(event,input,{passive:true,capture:true});
  window.addEventListener('keydown',e=>{if(['ArrowDown','ArrowUp','PageDown','PageUp','Home','End',' '].includes(e.key))input();},true);
  window.addEventListener('scroll',scroll,{passive:true});
  window.addEventListener('resize',resize,{passive:true});
  window.visualViewport?.addEventListener('resize',resize,{passive:true});
  document.addEventListener('fullscreenchange',refresh);
  document.addEventListener('visibilitychange',refresh);
  document.addEventListener('focusin',refresh);document.addEventListener('focusout',()=>setTimeout(refresh,0));
  new MutationObserver(()=>{if(!pending){pending=true;setTimeout(refresh,100);}}).observe(document,{childList:true,subtree:true});
  // SPA routes and presentation classes can change without replacing the pivot bar.
  globalThis.HarmoBottomNavigation={
    command,
    configure(m){if(Number.isSafeInteger(m.navigationResizeToken))command({token:m.navigationResizeToken,active:m.navigationResizing===true,atTop:m.navigationAtTop===true});},
    disconnect(){if(frame)cancelAnimationFrame(frame);frame=0;chromeToken=-1;chromeBusy=false;settling=false;freezeTop=false;resetMotion();},
  };
  setInterval(refresh,250);refresh();
})();
