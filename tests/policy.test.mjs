import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { stripTypeScriptTypes } from 'node:module';
import vm from 'node:vm';
const source = await readFile(new URL('../shared/src/PlaybackPolicy.ts', import.meta.url), 'utf8');
const moduleUrl = 'data:text/javascript;base64,' + Buffer.from(stripTypeScriptTypes(source)).toString('base64');
const { choosePlayer, signalsFromResponse, browserSnapshotScript, BrowserOnlyVideo } = await import(moduleUrl);
for (const preferNative of [true, false]) {
  for (const hdr of [true, false]) {
    for (const membersOnly of [true, false]) {
      for (const madeForKids of [true, false]) {
        assert.equal(choosePlayer(preferNative, { hdr, membersOnly, madeForKids }),
          membersOnly || madeForKids ? 'browser' : hdr || preferNative ? 'native' : 'browser');
      }
    }
  }
}
assert.equal(signalsFromResponse(JSON.stringify({ microformat: { playerMicroformatRenderer: { isFamilySafe: true } } })).madeForKids, false,
  'family-safe is not a made-for-kids designation');
assert.equal(signalsFromResponse(JSON.stringify({ streamingData: { adaptiveFormats: [{ colorInfo: { transferCharacteristics: 'HLG' } }] } })).hdr, true);
assert.equal(signalsFromResponse(JSON.stringify({ playabilityStatus: { reason: 'Join this channel to get access to members-only content.' } })).membersOnly, true);
let response = { videoDetails: { videoId: 'testVideo01' } };
let videoData = {};
let mainBadges = [];
let metadataId = 'testVideo01';
const context = vm.createContext({ window: {}, document: {
  getElementById: () => ({ getPlayerResponse: () => response, getVideoData: () => videoData, getCurrentTime: () => 37 }),
  querySelector: selector => selector === 'ytd-watch-flexy' ? { hasAttribute: () => false, data: {
    currentVideoEndpoint: { watchEndpoint: { videoId: metadataId } },
    contents: { twoColumnWatchNextResults: {
      results: { results: { contents: [{ videoPrimaryInfoRenderer: { badges: mainBadges } }] } },
      secondaryResults: { badges: [{ style: 'BADGE_STYLE_TYPE_MEMBERS_ONLY' }] }
    } }
  } } : null
} });
let snapshot = JSON.parse(vm.runInContext(browserSnapshotScript('testVideo01'), context));
assert.equal(snapshot.membersOnly, false, 'a related members-only recommendation must not change the current video route');
mainBadges = [{ metadataBadgeRenderer: { style: 'BADGE_STYLE_TYPE_MEMBERS_ONLY' } }];
snapshot = JSON.parse(vm.runInContext(browserSnapshotScript('testVideo01'), context));
assert.equal(snapshot.membersOnly, true);
metadataId = 'previousId1';
snapshot = JSON.parse(vm.runInContext(browserSnapshotScript('testVideo01'), context));
assert.equal(snapshot.membersOnly, false, 'badges left by the previous page cannot classify the new video');
metadataId = 'testVideo01';
videoData = { is_mfk: true };
snapshot = JSON.parse(vm.runInContext(browserSnapshotScript('testVideo01'), context));
assert.equal(snapshot.madeForKids, true);
response = { videoDetails: { videoId: 'anotherId01' } };
snapshot = JSON.parse(vm.runInContext(browserSnapshotScript('testVideo01'), context));
assert.equal(snapshot.response, '', 'stale player metadata cannot classify a newly navigated video');
let resolverSource = await readFile(new URL('../shared/src/YouTubeResolver.ts', import.meta.url), 'utf8');
resolverSource = resolverSource.replace(/^import .*NetworkKit.*\r?\n/m, '').replace("'./PlaybackPolicy.ts'", JSON.stringify(moduleUrl));
const resolverCode = stripTypeScriptTypes(resolverSource);
const { YouTubeResolver } = await import('data:text/javascript;base64,' + Buffer.from(resolverCode).toString('base64'));
assert.throws(() => new YouTubeResolver().fromBrowser(JSON.stringify({ videoDetails: { videoId: 'testVideo01', isMembersOnly: true },
  playabilityStatus: { status: 'OK' } }), 'testVideo01', 1080, '', ''), BrowserOnlyVideo,
  'signed-in direct streams cannot bypass the members-only browser rule');
console.log('Playback policy tests passed: all precedence combinations, HDR detection, scoped member badges, kids flags, stale IDs and signed-in bypass prevention.');
