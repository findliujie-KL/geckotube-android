// Platform-neutral contract. Android must supply its own on-device HTTP adapter.
export interface HttpRequestOptions {
  method: 'GET' | 'POST'; header?: Record<string, string>;
  extraData?: string; expectDataType?: 'string'; connectTimeout?: number;
  readTimeout?: number; usingCache?: boolean;
}
export interface HttpResponse {
  responseCode: number; result: string; header: Record<string, string | string[]>; cookies?: string;
}
export interface HttpTransport { request(url: string, options: HttpRequestOptions): Promise<HttpResponse>; }
import { signalsFromResponse, BrowserOnlyVideo } from './PlaybackPolicy.ts';

export interface AudioTrackInfo { id: string; displayName?: string; audioIsDefault?: boolean; }
interface CaptionName { simpleText?: string; runs?: CaptionRun[]; }
interface CaptionRun { text: string; }
export interface CaptionTrack { baseUrl: string; languageCode: string; name?: CaptionName; kind?: string; vssId?: string; }
interface CaptionRenderer { captionTracks?: CaptionTrack[]; }
interface Captions { playerCaptionsTracklistRenderer?: CaptionRenderer; }

export function captionTracksFromResponse(json: string): CaptionTrack[] {
  const player = JSON.parse(json) as PlayerResponse;
  return (player.captions?.playerCaptionsTracklistRenderer?.captionTracks || []).filter((track: CaptionTrack) =>
    /^https:\/\/(www\.)?youtube\.com\/api\/timedtext\?/i.test(track.baseUrl));
}
export function captionLabel(track: CaptionTrack): string {
  const name = track.name?.simpleText || track.name?.runs?.map((run: CaptionRun) => run.text).join('') || track.languageCode;
  return name.replace(/\s*\(auto-generated\)/i, '') + (track.kind === 'asr' ? ' (auto)' : '');
}
export function captionVttUrl(track: CaptionTrack): string {
  return track.baseUrl.replace(/([?&])fmt=[^&]*/g, '$1').replace(/([?&])xosf=[^&]*/g, '$1') + '&fmt=vtt';
}
interface ColorInfo {
  primaries?: string;
  transferCharacteristics?: string;
}
export interface YouTubeFormat {
  itag: number;
  url?: string;
  mimeType: string;
  qualityLabel?: string;
  height?: number;
  width?: number;
  fps?: number;
  bitrate?: number;
  colorInfo?: ColorInfo;
  audioTrack?: AudioTrackInfo;
}
interface StreamingData { adaptiveFormats?: YouTubeFormat[]; }
interface Playability { status: string; reason?: string; }
interface VideoDetails { videoId?: string; title: string; lengthSeconds?: string; shortDescription?: string; author?: string; viewCount?: string; }
interface PlayerResponse {
  captions?: Captions;
  playabilityStatus: Playability;
  streamingData?: StreamingData;
  videoDetails?: VideoDetails;
}
interface Client {
  clientName: string;
  clientVersion: string;
  deviceMake: string;
  deviceModel: string;
  userAgent: string;
  osName: string;
  osVersion: string;
  hl: string;
  timeZone: string;
  utcOffsetMinutes: number;
}
interface Context { client: Client; }
interface ContentPlaybackContext { html5Preference: string; signatureTimestamp: number; }
interface PlaybackContext { contentPlaybackContext: ContentPlaybackContext; }
interface PlayerRequest {
  context: Context;
  videoId: string;
  playbackContext: PlaybackContext;
  contentCheckOk: boolean;
  racyCheckOk: boolean;
}
export interface ResolvedVideo {
  captions: CaptionTrack[];
  id: string;
  title: string;
  video: YouTubeFormat;
  audio: YouTubeFormat;
  hdr: boolean;
  availableHeights: number[];
  audioTracks: YouTubeFormat[];
  mediaUserAgent: string;
  description: string;
  author: string;
  viewCount: string;
}

const DESKTOP_UA: string = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/147.0.0.0 Safari/537.36';
export const MEDIA_UA: string = 'Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15';

export function videoIdFromUrl(value: string): string {
  const trimmed = value.trim();
  if (/^[A-Za-z0-9_-]{11}$/.test(trimmed)) { return trimmed; }
  if (!/^https:\/\/(www\.|m\.)?(youtube\.com|youtu\.be)\//i.test(trimmed)) { return ''; }
  const match = /(?:[?&]v=|youtu\.be\/|\/shorts\/|\/live\/)([A-Za-z0-9_-]{11})(?:[?&#/]|$)/.exec(trimmed);
  return match ? match[1] : '';
}

function isHdr(format: YouTubeFormat): boolean {
  return (format.qualityLabel || '').includes('HDR') ||
    (format.colorInfo?.transferCharacteristics || '').includes('SMPTEST2084') ||
    (format.colorInfo?.transferCharacteristics || '').includes('HLG');
}

export class YouTubeResolver {
  private transport: HttpTransport | undefined;
  constructor(transport?: HttpTransport) { this.transport = transport; }
  async request(url: string, options: HttpRequestOptions): Promise<HttpResponse> {
    if (!this.transport) { throw new Error('An on-device HTTP transport must be supplied.'); }
    const response = await this.transport.request(url, options);
    if (response.responseCode !== 200) { throw new Error(`YouTube returned HTTP ${response.responseCode}.`); }
    return response;
  }

  async resolve(id: string, maxHeight: number, preferredAudio: string = ''): Promise<ResolvedVideo> {
    if (!/^[A-Za-z0-9_-]{11}$/.test(id)) { throw new Error('Open a YouTube video or paste its link.'); }
    const page = await this.request(`https://www.youtube.com/watch?v=${id}&bpctr=9999999999&has_verified=1`, {
      method: 'GET',
      header: { 'User-Agent': DESKTOP_UA, 'Cookie': 'PREF=hl=en&tz=UTC; SOCS=CAI' },
      expectDataType: 'string',
      connectTimeout: 15000, readTimeout: 25000,
      usingCache: false
    });
    const html = page.result as string;
    const visitorMatch = /"VISITOR_DATA"\s*:\s*"([^"]+)"/.exec(html);
    const stsMatch = /"STS"\s*:\s*(\d+)/.exec(html);
    const visitor = visitorMatch ? visitorMatch[1] : '';
    const headers = page.header as Record<string, string | string[]>;
    const rawCookies = headers['set-cookie'];
    let cookie = 'PREF=hl=en&tz=UTC; SOCS=CAI';
    if (Array.isArray(rawCookies)) {
      cookie += '; ' + rawCookies.map((item: string) => item.split(';')[0]).join('; ');
    } else if (typeof rawCookies === 'string') {
      const parts = rawCookies.split(/,(?=\s*[A-Za-z0-9_-]+=)|\r?\n/);
      cookie += '; ' + parts.map((item: string) => item.trim().split(';')[0]).join('; ');
    } else if (page.cookies) {
      cookie += '; ' + page.cookies.split(/\r?\n/).map((item: string) => item.split(';')[0]).join('; ');
    }
    const client: Client = {
      clientName: 'VISIONOS', clientVersion: '1.02', deviceMake: 'Apple',
      deviceModel: 'RealityDevice17,1', userAgent: MEDIA_UA,
      osName: 'visionOS', osVersion: '26.5.23O471', hl: 'en', timeZone: 'UTC', utcOffsetMinutes: 0
    };
    const body: PlayerRequest = {
      context: { client: client }, videoId: id,
      playbackContext: { contentPlaybackContext: {
        html5Preference: 'HTML5_PREF_WANTS', signatureTimestamp: stsMatch ? Number(stsMatch[1]) : 0
      } },
      contentCheckOk: true, racyCheckOk: true
    };
    const response = await this.request('https://www.youtube.com/youtubei/v1/player?prettyPrint=false', {
      method: 'POST',
      header: {
        'Content-Type': 'application/json', 'User-Agent': MEDIA_UA,
        'X-Youtube-Client-Name': '101', 'X-Youtube-Client-Version': '1.02',
        'Origin': 'https://www.youtube.com', 'X-Goog-Visitor-Id': visitor, 'Cookie': cookie
      },
      extraData: JSON.stringify(body), expectDataType: 'string',
      connectTimeout: 15000, readTimeout: 25000, usingCache: false
    });
    const player = JSON.parse(response.result as string) as PlayerResponse;
    const policy = signalsFromResponse(response.result as string);
    if (policy.membersOnly || policy.madeForKids) { throw new BrowserOnlyVideo(); }
    if (player.playabilityStatus?.status !== 'OK') {
      throw new Error(player.playabilityStatus?.reason || 'This video is unavailable for native playback.');
    }
    return this.select(player, id, maxHeight, preferredAudio, MEDIA_UA);
  }

  fromBrowser(json: string, id: string, maxHeight: number, preferredAudio: string, userAgent: string): ResolvedVideo {
    const player = JSON.parse(json) as PlayerResponse;
    if (player.videoDetails?.videoId !== id || player.playabilityStatus?.status !== 'OK') {
      throw new Error('The signed-in player is not ready for this video.');
    }
    return this.select(player, id, maxHeight, preferredAudio, userAgent);
  }

  private select(player: PlayerResponse, id: string, maxHeight: number, preferredAudio: string, userAgent: string): ResolvedVideo {
    const policy = signalsFromResponse(JSON.stringify(player));
    if (policy.membersOnly || policy.madeForKids) { throw new BrowserOnlyVideo(); }
    const formats = player.streamingData?.adaptiveFormats || [];
    const hdrVideos = formats.filter((f: YouTubeFormat) =>
      !!f.url && f.mimeType.includes('video/') && isHdr(f) &&
      (f.mimeType.includes('vp9.2') || f.mimeType.includes('vp09.02')));
    const sdrVideos = formats.filter((f: YouTubeFormat) =>
      !!f.url && f.mimeType.includes('video/') && !isHdr(f) &&
      (f.mimeType.includes('avc1') || f.mimeType.includes('vp9')));
    const videos = hdrVideos.length > 0 ? hdrVideos : sdrVideos;
    videos.sort((a: YouTubeFormat, b: YouTubeFormat) =>
      (b.height || 0) - (a.height || 0) || (b.fps || 0) - (a.fps || 0));
    const selected = videos.find((f: YouTubeFormat) => (f.height || 0) <= maxHeight) || videos[videos.length - 1];
    const audios = formats.filter((f: YouTubeFormat) => !!f.url && f.mimeType.includes('audio/mp4'));
    audios.sort((a: YouTubeFormat, b: YouTubeFormat) => (b.bitrate || 0) - (a.bitrate || 0));
    const chosenAudio = audios.find((f: YouTubeFormat) => !!preferredAudio && f.audioTrack?.id === preferredAudio) ||
      audios.find((f: YouTubeFormat) => f.audioTrack?.audioIsDefault === true) || audios[0];
    const tracks: YouTubeFormat[] = [];
    audios.forEach((f: YouTubeFormat) => {
      if (!tracks.some((t: YouTubeFormat) => (t.audioTrack?.id || '') === (f.audioTrack?.id || ''))) { tracks.push(f); }
    });
    if (!selected || !audios[0]) { throw new Error('No supported direct video/audio streams were offered.'); }
    for (const address of [selected.url || '', chosenAudio.url || '']) {
      if (!/^https:\/\/[^/]+\.googlevideo\.com\//i.test(address)) {
        throw new Error('YouTube returned an unexpected media address.');
      }
    }
    return {
      captions: captionTracksFromResponse(JSON.stringify(player)),
      id: id, title: player.videoDetails?.title || 'YouTube',
      video: selected, audio: chosenAudio, hdr: isHdr(selected),
      availableHeights: videos.map((f: YouTubeFormat) => f.height || 0),
      audioTracks: tracks, mediaUserAgent: userAgent,
      description: player.videoDetails?.shortDescription || '',
      author: player.videoDetails?.author || '', viewCount: player.videoDetails?.viewCount || ''
    };
  }
}

// YouTube marks speech-recognition caption tracks with kind=asr.
export function captionTrackEnabled(track: CaptionTrack, creator: boolean, automatic: boolean): boolean {
  return track.kind === 'asr' ? automatic : creator;
}
