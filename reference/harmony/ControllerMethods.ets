// Historical behavior reference only; not an Android implementation.
// Extracted unchanged methods from source commit 67576a2f0544fbfffe835af85030d716367ad836.
class HarmonyControllerReference {
  private surfaceTap(): void {
    this.focusPlayer();
    if (!this.fullPlayer || this.controlsVisible) { this.toggleNativePlayback(); }
    this.revealControls();
  }
  private toggleNativePlayback(): void {
    const play = this.loadAutoplay !== undefined ? !this.loadAutoplay : !this.playing;
    if (!play) {
      if (this.resolving || this.loadAutoplay !== undefined) { this.pendingAutoplay = false; this.loadAutoplay = false; }
      this.player.pause(); return;
    }
    this.resumeNativePlayback();
  }
  private resumeNativePlayback(): void {
    if (!this.preferNative && !this.hdrRequired && !this.resolving) { this.watchInBrowser('Using your preferred browser player.'); return; }
    if (this.resolving || this.loadAutoplay !== undefined) { this.pendingAutoplay = true; this.loadAutoplay = true; }
    this.player.play();
  }
  private restoreLoadPlayback(): void {
    if (this.loadAutoplay === undefined) { return; }
    const play = this.loadAutoplay;
    this.loadAutoplay = undefined;
    if (play) { this.player.play(); } else { this.player.pause(); }
    console.info('FoldTube LOAD_PLAYING ' + play);
  }
  private reloadQuality(index: number): void {
    const play = this.loadAutoplay ?? (this.resolving ? this.pendingAutoplay : this.playing);
    this.maxHeight = [720, 1080, 1440, 2160][index];
    this.quality = this.maxHeight + 'p';
    this.openVideo(this.currentId, this.displayedPosition(), undefined, play, true);
  }
  private setDefaultPlayer(value: boolean): void {
    if (value === this.preferNative) { return; }
    this.preferNative = value;
    this.routingSerial++;
    try {
      this.settings?.putSync('preferNativePlayer', value);
      this.settings?.flush().catch(() => { this.settingsError = 'Could not save player preference.'; });
    } catch (_) { this.settingsError = 'Could not save player preference.'; }
    if (!this.smoothPlayerSwitching) { this.refreshPlayerModePage(this.routingSerial); return; }
    // Keep current playback untouched; only arm the next browser Play action.
    if (!this.nativeMode) {
      const id = videoIdFromUrl(this.browserUrl);
      this.lastBrowserId = id;
      const keepHDR = this.resumeHDR && id === this.resumeId;
      this.resumeId = value || keepHDR ? id : '';
      this.controller.runJavaScript(RELEASE_NATIVE_MARKER_SCRIPT + ';' + resumeIntentScript(this.resumeId)).catch(() => {});
    }
    console.info('FoldTube PLAYER_PREFERENCE native=' + value + ' deferred');
  }
  private async refreshPlayerModePage(serial: number): Promise<void> {
    if (this.nativeMode) {
      if (!await this.returnFromPiP() || serial !== this.routingSerial) { return; }
      this.stopNativeForBrowser(true, false, false);
    }
    if (serial !== this.routingSerial) { return; }
    try {
      const id = videoIdFromUrl(this.controller.getUrl());
      const keepHDR = this.resumeHDR && this.resumeId === id;
      this.resumeId = this.preferNative || keepHDR ? id : '';
      this.resumePosition = 0;
      this.browserChoiceId = '';
      this.browserChoicePosition = 0;
      this.lastBrowserId = id;
      this.refreshNeedsPlay = true;
      this.pageLoading = true;
      this.controller.refresh();
      console.info('FoldTube PLAYER_MODE_REFRESH native=' + this.preferNative);
    } catch (_) { this.settingsError = 'Could not refresh the page. Tap Reload to try again.'; }
  }
  private setSmoothPlayerSwitching(value: boolean): void {
    this.smoothPlayerSwitching = value;
    try {
      this.settings?.putSync('experimentalSmoothPlayerSwitching', value);
      this.settings?.flush().catch(() => { this.settingsError = 'Could not save switching setting.'; });
    } catch (_) { this.settingsError = 'Could not save switching setting.'; }
  }
  private setDefaultResolution(index: number): void {
    this.defaultHeight = [720, 1080, 1440, 2160][index];
    try {
      this.settings?.putSync('defaultResolution', this.defaultHeight);
      this.settings?.flush().catch(() => { this.settingsError = 'Could not save resolution.'; });
    } catch (_) { this.settingsError = 'Could not save resolution.'; }
  }
  private async browse(): Promise<void> {
    this.showCaptionMenu = false;
    this.showDetails = false;
    if (this.nativeMode && this.loaded && !this.error && this.playing) {
      await this.startPiP();
    } else { this.stopNativeForBrowser(); }
  }
  private pauseWeb(): void {
    if (!this.nativeMode || this.webGuardPending) { return; }
    this.webGuardPending = true;
    try {
      this.controller.setAudioMuted(true);
      this.controller.runJavaScript(NATIVE_PAUSE_SCRIPT).then(() => {
        // Pause through YouTube/HTML media, without suspending ArkWeb's retained media pipeline.
        if (!this.nativeMode) { this.releaseWeb(); }
      }).catch(() => {
        if (!this.nativeMode) { this.controller.setAudioMuted(false); }
      }).finally(() => { this.webGuardPending = false; });
    } catch (_) { this.webGuardPending = false; }
  }
  private releaseWeb(playInBrowser: boolean = false): void {
    try {
      const id = playInBrowser ? this.browserChoiceId : this.resumeId;
      const position = playInBrowser ? this.browserChoicePosition : this.resumePosition;
      // ArkWeb audio ownership must be released even if page JavaScript is not ready.
      if (!this.nativeMode) { this.controller.setAudioMuted(false); }
      this.controller.runJavaScript(RELEASE_NATIVE_MARKER_SCRIPT + ';' + resumeIntentScript(playInBrowser ? '' : id) + ';' + `(() => {
        window.__foldNative = false;
        window.__foldNativeResumeRequest = null;
        if ('${id}') {
          const p = document.getElementById('movie_player');
          const r = p && p.getPlayerResponse ? p.getPlayerResponse() : null;
          if (r?.videoDetails?.videoId === '${id}') {
            p.pauseVideo(); p.seekTo(${position}, true); ${playInBrowser ? 'p.playVideo();' : 'p.pauseVideo();'}
          }
        }
      })()`).then(() => {
        if (!this.nativeMode) {
          this.controller.setAudioMuted(false);
          if (playInBrowser) {
            this.controller.runJavaScript(`(() => {
              const p=document.getElementById('movie_player');
              if (p?.getPlayerResponse?.()?.videoDetails?.videoId === '${id}' && !window.__foldNative) p.playVideo();
            })()`).catch(() => {});
          }
        }
      }).catch(() => { if (!this.nativeMode) { this.controller.setAudioMuted(false); } });
    } catch (_) {}
  }
  private async restoreWindowFocus(main: window.Window): Promise<void> {
    // Recovering an immersive 2-in-1 window may leave the desktop focused.
    if (this.appBackground || !this.nativeMode || this.browsingWithPiP || this.pipActive) { return; }
    try {
      await main.showWindow({ focusOnShow: true });
      this.focusPlayer();
      console.info('FoldTube WINDOW_FOCUS restored');
    } catch (_) { this.focusPlayer(); }
  }
  private playerKey(event: KeyEvent): boolean {
    if (this.nativeMode && !this.browsingWithPiP && event.keyCode === KeyCode.KEYCODE_BACK) {
      if (event.type === KeyType.Down) { return this.onBackPress(); }
      return true;
    }
    if (!this.nativeMode || this.browsingWithPiP || this.addressEditing || this.showSettings || this.showDetails || this.showCaptionMenu || event.type !== KeyType.Down ||
        event.metaKey || event.getModifierKeyState?.(['Ctrl']) || event.getModifierKeyState?.(['Alt'])) { return false; }
    switch (event.keyCode) {
      case KeyCode.KEYCODE_F: this.setFullPlayer(!this.fullscreenTarget); break;
      case KeyCode.KEYCODE_ESCAPE:
        if (!this.fullPlayer) { return false; }
        this.setFullPlayer(false); break;
      case KeyCode.KEYCODE_SPACE:
      case KeyCode.KEYCODE_K: this.toggleNativePlayback(); this.revealControls(); break;
      case KeyCode.KEYCODE_DPAD_LEFT: this.requestSeek(this.displayedPosition() - 5); this.hint('−5 seconds'); break;
      case KeyCode.KEYCODE_DPAD_RIGHT: this.requestSeek(this.displayedPosition() + 5); this.hint('+5 seconds'); break;
      case KeyCode.KEYCODE_J: this.requestSeek(this.displayedPosition() - 10); this.hint('−10 seconds'); break;
      case KeyCode.KEYCODE_L: this.requestSeek(this.displayedPosition() + 10); this.hint('+10 seconds'); break;
      case KeyCode.KEYCODE_DPAD_UP:
      case KeyCode.KEYCODE_DPAD_DOWN:
        const volume = Math.max(0, Math.min(100, this.player.state.volume +
          (event.keyCode === KeyCode.KEYCODE_DPAD_UP ? 5 : -5)));
        this.player.setVolume(volume); this.hint('Volume ' + Math.round(volume) + '%'); break;
      case KeyCode.KEYCODE_M:
        if (this.player.state.volume > 0) {
          this.volumeBeforeMute = this.player.state.volume; this.player.setVolume(0); this.hint('Muted');
        } else { this.player.setVolume(this.volumeBeforeMute); this.hint('Sound on'); }
        break;
      case KeyCode.KEYCODE_MOVE_HOME: this.requestSeek(0); this.revealControls(); break;
      case KeyCode.KEYCODE_MOVE_END: this.requestSeek(Math.max(0, this.duration - 1)); this.revealControls(); break;
      default: return false;
    }
    return true;
  }
  private captionsEnabled(): boolean {
    return this.creatorCaptions || this.autoCaptions;
  }
  private setCaptions(tracks: CaptionTrack[]): void {
    if (tracks.length === 0) { return; }
    this.captionSources = tracks;
    this.captions = tracks.filter((track: CaptionTrack) => captionTrackEnabled(track, this.creatorCaptions, this.autoCaptions));
    const selected = this.captions.find((track: CaptionTrack) => this.captionKey(track) === this.selectedCaption);
    this.captionValue = selected ? captionLabel(selected) : 'CC · Off';
    if (this.selectedCaption && !selected) { this.selectedCaption = ''; this.applyCaption(); }
    console.info('FoldTube CAPTIONS tracks=' + tracks.length);
  }
  private setCaptionExperiment(value: boolean, automatic: boolean): void {
    if (automatic) { this.autoCaptions = value; } else { this.creatorCaptions = value; }
    this.showCaptionMenu = false;
    if (!this.captionsEnabled()) {
      this.selectedCaption = ''; this.captionValue = 'CC · Off'; this.captions = []; this.applyCaption();
    } else if (this.loaded) {
      this.setCaptions(this.captionSources.length > 0 ? this.captionSources : this.loaded.captions);
      this.loadPageDetails(this.currentId, this.requestId);
    }
    try {
      this.settings?.putSync(automatic ? 'experimentalAutoCaptions' : 'experimentalCreatorCaptions', value);
      this.settings?.flush().catch(() => { this.settingsError = 'Could not save caption setting.'; });
    } catch (_) { this.settingsError = 'Could not save caption setting.'; }
  }
}
