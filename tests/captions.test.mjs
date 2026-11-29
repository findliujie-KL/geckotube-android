// Run with Node 24+: node tests/captions.test.mjs
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { stripTypeScriptTypes } from 'node:module';

const source = await readFile(new URL('../shared/src/YouTubeResolver.ts', import.meta.url), 'utf8');
const code = stripTypeScriptTypes(source.replace(/^import .*NetworkKit.*\r?\n/m, '').replace(/^import .*PlaybackPolicy.*\r?\n/m, ''));
const { captionTracksFromResponse, captionLabel, captionVttUrl, captionTrackEnabled } = await import('data:text/javascript;base64,' + Buffer.from(code).toString('base64'));
const manual = { baseUrl: 'https://www.youtube.com/api/timedtext?v=abc&sig=secret%2Bvalue&fmt=srv3&xosf=1',
  languageCode: 'zh-Hant', name: { runs: [{ text: 'Traditional ' }, { text: 'Chinese' }] } };
const automatic = { ...manual, languageCode: 'en', kind: 'asr', name: { simpleText: 'English (auto-generated)' } };
const tracks = captionTracksFromResponse(JSON.stringify({ captions: { playerCaptionsTracklistRenderer: {
  captionTracks: [manual, automatic, { ...manual, baseUrl: 'https://youtube.com.evil.test/api/timedtext?v=abc' },
    { ...manual, baseUrl: 'http://youtube.com/api/timedtext?v=abc' }]
} } }));
assert.equal(tracks.length, 2, 'only YouTube HTTPS caption addresses are accepted');
assert.equal(captionLabel(tracks[0]), 'Traditional Chinese');
assert.equal(captionLabel(tracks[1]), 'English (auto)');
assert.equal(captionLabel({ ...manual, name: undefined }), 'zh-Hant');
const url = new URL(captionVttUrl(manual));
assert.equal(url.searchParams.get('sig'), 'secret+value', 'signed parameters survive format selection');
assert.deepEqual(url.searchParams.getAll('fmt'), ['vtt']);
assert.equal(url.searchParams.has('xosf'), false);
assert.deepEqual(captionTracksFromResponse('{}'), []);
for (const creator of [false, true]) {
  for (const automaticEnabled of [false, true]) {
    assert.equal(captionTrackEnabled(manual, creator, automaticEnabled), creator);
    assert.equal(captionTrackEnabled(automatic, creator, automaticEnabled), automaticEnabled);
    assert.deepEqual(tracks.filter(t => captionTrackEnabled(t, creator, automaticEnabled)).map(t => t.languageCode),
      [...(creator ? ['zh-Hant'] : []), ...(automaticEnabled ? ['en'] : [])]);
  }
}
console.log('Caption metadata, labels and signed URL tests passed.');
