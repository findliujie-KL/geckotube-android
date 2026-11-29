// Implement this asynchronous contract around Android WebView.evaluateJavascript.
export interface ScriptController { runJavaScript(script: string): Promise<string>; }

interface WatchedRange { start: number; end: number; }
interface HistoryResult { token: number; done: boolean; status: string; }

// Only playback measurements cross into the page. Account cookies and tracking URLs stay there.
export class YouTubeHistory {
  private enabled: boolean = false;
  private generation: number = 0;
  private serial: number = 0;
  private inFlight: boolean = false;
  private id: string = '';
  private position: number = 0;
  private sampledAt: number = 0;
  private active: boolean = false;
  private ranges: WatchedRange[] = [];
  private sentAt: number = 0;
  private firstReport: boolean = true;
  private controller: ScriptController;
  private status: (message: string) => void;

  constructor(controller: ScriptController, status: (message: string) => void) {
    this.controller = controller;
    this.status = status;
  }

  setEnabled(value: boolean): void {
    this.enabled = value;
    this.generation++;
    this.ranges = [];
    this.id = '';
    this.active = false;
    this.status(value ? 'Waiting for native playback.' : 'Native watch-history updates are off.');
    try {
      this.controller.runJavaScript(`(() => {
        if (window.__foldHistoryAbort) { window.__foldHistoryAbort.abort(); }
        window.__foldHistoryEnabled = ${value};
        if (!${value}) { window.__foldPiPHistory = null; }
      })()`).catch(() => {});
    } catch (_) {}
  }

  sample(id: string, position: number, active: boolean): void {
    if (!this.enabled) { return; }
    const now = Date.now();
    if (id !== this.id) {
      this.flush();
      this.id = id;
      this.ranges = [];
      this.position = position;
      this.sampledAt = now;
      this.active = false;
      this.sentAt = now;
      this.firstReport = true;
    }
    if (!id || !Number.isFinite(position)) { return; }
    const delta = position - this.position;
    const elapsed = (now - this.sampledAt) / 1000;
    // Seek jumps, pauses and buffering must not become watched intervals.
    if (active && this.active && delta > 0 && delta <= Math.max(2, elapsed * 1.5)) {
      const last = this.ranges[this.ranges.length - 1];
      if (last && Math.abs(last.end - this.position) < 0.1) { last.end = position; }
      else { this.ranges.push({ start: Math.max(0, this.position), end: position }); }
    }
    const paused = this.active && !active;
    this.position = position;
    this.sampledAt = now;
    this.active = active;
    if (paused || now - this.sentAt >= (this.firstReport ? 3000 : 15000)) { this.flush(); }
  }

  stop(): void {
    this.active = false;
    this.flush();
  }

  async rememberForPiP(id: string): Promise<void> {
    if (!this.enabled || !/^[A-Za-z0-9_-]{11}$/.test(id)) { return; }
    try {
      await this.controller.runJavaScript(`(() => {
        const p=document.getElementById('movie_player'), r=p?.getPlayerResponse?.();
        if (r?.videoDetails?.videoId === '${id}' && window.ytcfg?.get('LOGGED_IN')) {
          window.__foldPiPHistory={id:'${id}',tracking:r.playbackTracking,at:Date.now(),
            account:String(window.ytcfg.get('SESSION_INDEX') || 0)};
        }
      })()`);
    } catch (_) {}
  }

  private flush(): void {
    if (!this.enabled || this.inFlight || !this.id || !this.ranges.length) { return; }
    const ranges = this.ranges.splice(0, 24);
    this.send(this.id, this.position, ranges);
  }

  private async send(id: string, position: number, ranges: WatchedRange[]): Promise<void> {
    this.inFlight = true;
    const generation = this.generation;
    const token = ++this.serial;
    let accepted = false;
    try {
      await this.controller.runJavaScript(`(() => {
        window.__foldHistoryEnabled = true;
        window.__foldHistoryResult = {token:${token},done:false,status:'pending'};
        const finish = status => {
          if (window.__foldHistoryResult?.token === ${token}) {
            window.__foldHistoryResult = {token:${token},done:true,status};
          }
        };
        if (location.protocol !== 'https:' || !['www.youtube.com','m.youtube.com','youtube.com'].includes(location.hostname)) {
          finish('page-not-ready'); return;
        }
        const p = document.getElementById('movie_player');
        const r = p && p.getPlayerResponse ? p.getPlayerResponse() : window.ytInitialPlayerResponse;
        if (!window.ytcfg?.get('LOGGED_IN')) { finish('signed-out'); return; }
        const onVideo = new URL(location.href).searchParams.get('v') === '${id}' && r?.videoDetails?.videoId === '${id}';
        const cached = window.__foldPiPHistory;
        const validCache = cached?.id === '${id}' && Date.now()-cached.at < 7200000 &&
          cached.account === String(window.ytcfg.get('SESSION_INDEX') || 0);
        if (!onVideo && !validCache) { finish('page-not-ready'); return; }
        const tracking = onVideo ? r.playbackTracking : cached.tracking;
        if (!tracking?.videostatsPlaybackUrl?.baseUrl || !tracking?.videostatsWatchtimeUrl?.baseUrl) {
          finish('tracking-unavailable'); return;
        }
        let session = window.__foldHistorySession;
        if (!session || session.id !== '${id}') {
          const alphabet = 'abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_';
          const bytes = crypto.getRandomValues(new Uint8Array(16));
          session = {id:'${id}',cpn:Array.from(bytes).map(n=>alphabet[n&63]).join(''),started:false,watched:0};
          window.__foldHistorySession = session;
        }
        const ranges = ${JSON.stringify(ranges)};
        const abort = new AbortController();
        window.__foldHistoryAbort = abort;
        const timeout = setTimeout(()=>abort.abort(),8000);
        const address = (base, watchtime) => {
          const url = new URL(base);
          if (url.protocol !== 'https:' || !(url.hostname === 'youtube.com' || url.hostname.endsWith('.youtube.com')) ||
              !['/api/stats/playback','/api/stats/watchtime'].includes(url.pathname)) { throw new Error('Invalid history endpoint'); }
          // Same-origin requests use the browser's existing account session.
          const local = new URL(url.pathname + url.search, location.origin);
          local.searchParams.set('ver','2'); local.searchParams.set('cpn',session.cpn);
          local.searchParams.set('cmt','${position.toFixed(3)}'); local.searchParams.set('el','detailpage');
          local.searchParams.set('authuser',String(window.ytcfg.get('SESSION_INDEX') || 0));
          if (watchtime) {
            local.searchParams.set('st',ranges.map(v=>v.start.toFixed(3)).join(','));
            local.searchParams.set('et',ranges.map(v=>v.end.toFixed(3)).join(','));
            local.searchParams.set('rt',String(session.watched + ranges.reduce((n,v)=>n+v.end-v.start,0)));
          }
          return local;
        };
        (async () => {
          const request = async url => {
            if (!window.__foldHistoryEnabled) { throw new Error('Disabled'); }
            const response = await fetch(url,{credentials:'same-origin',cache:'no-store',signal:abort.signal,redirect:'error'});
            if (!response.ok) { throw new Error('History request failed'); }
          };
          if (!session.started) { await request(address(tracking.videostatsPlaybackUrl.baseUrl,false)); session.started = true; }
          await request(address(tracking.videostatsWatchtimeUrl.baseUrl,true));
          session.watched += ranges.reduce((n,v)=>n+v.end-v.start,0);
          finish('accepted');
        })().catch(()=>finish('failed')).finally(()=>clearTimeout(timeout));
      })()`);
      for (let attempt = 0; attempt < 40; attempt++) {
        if (generation !== this.generation) { return; }
        const raw = await this.controller.runJavaScript('JSON.stringify(window.__foldHistoryResult || {token:0,done:false,status:"pending"})');
        let result = JSON.parse(raw) as HistoryResult | string;
        if (typeof result === 'string') { result = JSON.parse(result) as HistoryResult; }
        if (result.token === token && result.done) {
          accepted = result.status === 'accepted';
          console.info('FoldTube HISTORY ' + result.status);
          this.status(accepted ? 'Watch progress sent to YouTube.' : result.status === 'signed-out' ?
            'Sign in to YouTube to save native watch history.' : 'Waiting to update YouTube history.');
          break;
        }
        await new Promise<void>((resolve) => { setTimeout(resolve, 250); });
      }
    } catch (_) {
      if (generation === this.generation) { this.status('Could not update YouTube history. Will retry.'); }
    }
    finally {
      if (generation === this.generation) {
        if (!accepted && this.id === id) { this.ranges = ranges.concat(this.ranges).slice(-24); }
        this.sentAt = Date.now();
        if (accepted) { this.firstReport = false; }
      }
      this.inFlight = false;
    }
  }
}
