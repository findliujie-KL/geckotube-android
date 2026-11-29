export interface BackState {
  settings: boolean;
  details: boolean;
  fullscreen: boolean;
  native: boolean;
  browsingPiP: boolean;
  canBack: boolean;
  videoPage: boolean;
}

// Keep playback back navigation inside the app, including the browser's history root.
export function backAction(state: BackState): string {
  if (state.settings) { return 'settings'; }
  if (state.details) { return 'details'; }
  if (state.fullscreen) { return 'fullscreen'; }
  if (state.native && !state.browsingPiP) { return 'browse'; }
  if (state.canBack) { return 'history'; }
  if (state.native || state.videoPage) { return 'stay'; }
  return 'default';
}
