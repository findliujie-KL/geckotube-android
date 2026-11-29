export interface PlaybackSignals { hdr: boolean; membersOnly: boolean; madeForKids: boolean; }
interface PolicyFormat { qualityLabel?: string; colorInfo?: PolicyColor; }
interface PolicyColor { transferCharacteristics?: string; }
interface PolicyDetails { isMfk?: boolean; isMadeForKids?: boolean; is_mfk?: boolean; isMembersOnly?: boolean; }
interface PolicyStatus { reason?: string; }
interface PolicyStreaming { adaptiveFormats?: PolicyFormat[]; formats?: PolicyFormat[]; }
interface PolicyResponse { videoDetails?: PolicyDetails; playabilityStatus?: PolicyStatus; streamingData?: PolicyStreaming; }

export function choosePlayer(preferNative: boolean, signals: PlaybackSignals): string {
  if (signals.membersOnly || signals.madeForKids) { return 'browser'; }
  if (signals.hdr) { return 'native'; }
  return preferNative ? 'native' : 'browser';
}
export function signalsFromResponse(json: string): PlaybackSignals {
  const data = JSON.parse(json) as PolicyResponse;
  const detail = data.videoDetails;
  const formats = (data.streamingData?.adaptiveFormats || []).concat(data.streamingData?.formats || []);
  const reason = data.playabilityStatus?.reason || '';
  return {
    hdr: formats.some((format: PolicyFormat) => /HDR/i.test(format.qualityLabel || '') ||
      /SMPTEST2084|SMPTE2084|HLG/i.test(format.colorInfo?.transferCharacteristics || '')),
    membersOnly: detail?.isMembersOnly === true || /members.only|join this channel.*(?:access|watch)/i.test(reason),
    madeForKids: detail?.isMfk === true || detail?.isMadeForKids === true || detail?.is_mfk === true
  };
}
export class BrowserOnlyVideo extends Error {
  constructor() { super('This video uses the signed-in browser player.'); }
}

// Read current-video metadata only. Related-video badges and Join-channel buttons are not eligibility signals.
export function browserSnapshotScript(id: string): string {
  return `(() => {
    const p=document.getElementById('movie_player');
    const r=p?.getPlayerResponse?.() || window.ytInitialPlayerResponse;
    if (r?.videoDetails?.videoId !== '${id}') return JSON.stringify({response:'',audioId:'',membersOnly:false,madeForKids:false,position:0});
    const a=p?.getAudioTrack?.(), v=p?.getVideoData?.() || {}, flex=document.querySelector('ytd-watch-flexy');
    const data=flex?.data || window.ytInitialData;
    const dataId=data?.currentVideoEndpoint?.watchEndpoint?.videoId;
    const metadataMatches=!dataId || dataId==='${id}';
    const contents=data?.contents?.twoColumnWatchNextResults?.results?.results?.contents || [];
    const badges=metadataMatches ? contents.flatMap(c => c.videoPrimaryInfoRenderer?.badges || []) : [];
    const mainBadges=JSON.stringify(badges);
    const metadata=document.querySelector('ytd-watch-metadata');
    const labels=metadataMatches ? Array.from(metadata?.querySelectorAll('ytd-badge-supported-renderer,yt-badge-shape') || []).map(b=>b.textContent).join(' ') : '';
    const membersOnly=/BADGE_STYLE_TYPE_MEMBERS_ONLY|BADGE_STYLE_TYPE_SUBSCRIPTION|MEMBERS_ONLY/.test(mainBadges) ||
      /members.only|會員專屬|会员专享|會員限定|会員限定/i.test(labels);
    const madeForKids=[v.isMfk,v.is_mfk,v.isMadeForKids,v.is_made_for_kids,r.videoDetails.isMfk,r.videoDetails.is_mfk,
      r.videoDetails.isMadeForKids,metadataMatches && flex?.isMfk,metadataMatches && flex?.isMfk_].some(x=>x===true || x===1 || x==='1') ||
      metadataMatches && (flex?.hasAttribute('is-mfk') === true || flex?.hasAttribute('is-mfk_') === true);
    return JSON.stringify({response:JSON.stringify(r),audioId:a?.id || '',membersOnly,madeForKids,
      position:Number.isFinite(p?.getCurrentTime?.()) ? p.getCurrentTime() : 0});
  })()`;
}
