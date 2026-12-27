// The page as an engine: answers the app's questions, plays what the app says, and tells what is going on. Only its picture is seen.
const MUSIC = location.hostname === 'music.youtube.com';
const player = () => document.getElementById('movie_player');
const video = () => { const p = player(); return p && p.querySelector('video'); };
const inAd = (p) => p.classList.contains('ad-showing') || p.classList.contains('ad-interrupting');
const send = (o) => tubenest.postMessage(JSON.stringify(o));

// YouTube stops a video when its page is hidden. Whether it goes on is for the app to decide.
for (const [k, v] of [['visibilityState', 'visible'], ['webkitVisibilityState', 'visible'], ['hidden', false], ['webkitHidden', false]]) Object.defineProperty(document, k, { configurable: true, get: () => v });
// This page is only as large as the picture, but the app around it fills the screen. YouTube takes such a small window for picture-in-picture and pauses.
for (const [k, of] of [['outerWidth', 'width'], ['outerHeight', 'height']]) Object.defineProperty(window, k, { configurable: true, get: () => screen[of] });
for (const e of ['visibilitychange', 'webkitvisibilitychange', 'freeze']) document.addEventListener(e, (x) => x.stopImmediatePropagation(), true);

// Everything but the picture and its captions is out of sight. The player has the whole page, because it picks the quality by its size.
const style = document.createElement('style');
style.textContent = `
html, body { background: #000 !important; overflow: hidden !important; }
body * { visibility: hidden !important; }
#player, #player-container-id, :has(> #movie_player), :has(> * > #movie_player) { display: block !important; transform: none !important; contain: none !important; }
#movie_player { position: fixed !important; inset: 0 !important; width: 100vw !important; height: 100vh !important; z-index: 2147483000 !important; background: #000 !important; }
#movie_player .html5-video-container { width: 100% !important; height: 100% !important; }
#movie_player video { visibility: visible !important; position: absolute !important; inset: 0 !important; width: 100% !important; height: 100% !important; object-fit: contain !important; transform: none !important; }
.nest-fill #movie_player video { object-fit: cover !important; }
#movie_player .caption-window, #movie_player .caption-window * { visibility: visible !important; }
`;
const dress = () => (document.head || document.documentElement).appendChild(style);
if (document.documentElement) dress(); else new MutationObserver((_, o) => { if (document.documentElement) { o.disconnect(); dress(); } }).observe(document, { childList: true });

/** Checks often, because this is what a person waits for. */
const until = (what, ms = 14000) => new Promise((ok, no) => {
  const end = Date.now() + ms;
  const look = () => { let r; try { r = what(); } catch (e) { r = null; } if (r) ok(r); else if (Date.now() > end) no(new Error('page not ready')); else setTimeout(look, 40); };
  look();
});
const settings = () => window.ytcfg && ytcfg.get && ytcfg.get('INNERTUBE_CONTEXT') && ytcfg;
const able = () => { const p = player(); return p && p.loadVideoById && p; };

// Large, and nothing in the app needs it.
const LEAVE = new Set(['trackingParams', 'clickTrackingParams', 'loggingContext', 'commandMetadata', 'accessibility', 'accessibilityData', 'accessibilityContext', 'menu', 'responseContext', 'topbar', 'microformat', 'ustreamerConfig', 'frameworkUpdates', 'inlinePlayerData', 'menuOnTap', 'likeButton', 'signInEndpoint']);

let wanted = '';
let stopped = false;
// Nobody is there, so nothing starts by itself, not even what is still loading.
let held = false;
let last = '';
let level = 'auto';
let rate = 1;

const levels = (p) => {
  const seen = new Set();
  return ((p.getAvailableQualityData && p.getAvailableQualityData()) || []).filter((q) => q.isPlayable !== false && q.quality !== 'auto' && !seen.has(q.quality) && seen.add(q.quality)).map((q) => [q.quality, q.qualityLabel || q.quality]);
};
const captions = (p) => { try { return (p.getOption('captions', 'tracklist') || []).map((t) => [t.languageCode, t.displayName || t.languageName || t.languageCode]); } catch (e) { return []; } };
const problem = (p) => { const e = p.querySelector('.ytp-error-content-wrap-reason, .ytp-error-content-wrap'); return e && p.getPlayerState && p.getPlayerState() === -1 ? e.textContent.trim().slice(0, 300) : ''; };

const state = () => {
  const p = player();
  const v = video();
  if (stopped || !wanted || !p || !v || !p.getVideoData) return { id: '' };
  const d = p.getVideoData() || {};
  if (d.video_id !== wanted) return { id: '' };
  const error = problem(p);
  if (v.readyState === 0 && !error) return { id: '' };
  const s = p.getPlayerState ? p.getPlayerState() : 1;
  const ended = v.ended || s === 0;
  return {
    id: wanted, title: d.title || '', author: d.author || '', playing: !v.paused && !ended && !error, ended, waiting: !v.paused && !ended && (s === 3 || v.readyState < 3), live: !!d.isLive, error,
    position: v.currentTime, duration: Number.isFinite(v.duration) && !d.isLive ? v.duration : 0, buffered: v.buffered.length ? v.buffered.end(v.buffered.length - 1) : 0,
    wide: v.videoWidth === 0 || v.videoWidth >= v.videoHeight, rate: v.playbackRate, level: (p.getPlaybackQuality && p.getPlaybackQuality()) || '', levels: levels(p), captions: captions(p),
  };
};
const report = () => {
  const p = player();
  if (p && inAd(p)) return;
  const now = JSON.stringify(state());
  if (now !== last) { last = now; tubenest.postMessage(now); }
};
for (const e of ['play', 'playing', 'pause', 'waiting', 'seeked', 'ended', 'emptied', 'durationchange', 'ratechange', 'loadedmetadata']) document.addEventListener(e, (x) => {
  if (!(x.target instanceof HTMLVideoElement)) return;
  if (e === 'play' && (!wanted || held)) { x.target.pause(); return; } // a preview the page started by itself
  if (e === 'playing') {
    const p = player();
    // The first video starts without sound, as in a browser. Here it was started by a tap.
    if (x.target.muted && p && !inAd(p) && p.unMute) { p.unMute(); x.target.muted = false; }
    if (p && rate !== 1 && x.target.playbackRate !== rate && p.setPlaybackRate) p.setPlaybackRate(rate);
  }
  report();
}, true);
setInterval(report, 500);

const useLevel = (p) => { if (p.setPlaybackQualityRange) p.setPlaybackQualityRange(level, level); };

window.__tubenest = {
  // A stranger doesn't say which visitor asks.
  async ask(id, endpoint, { stranger, ...body }) {
    try {
      const cfg = await until(settings);
      const headers = { 'content-type': 'application/json', 'x-youtube-client-name': String(cfg.get('INNERTUBE_CONTEXT_CLIENT_NAME')), 'x-youtube-client-version': cfg.get('INNERTUBE_CLIENT_VERSION') || cfg.get('INNERTUBE_CONTEXT').client.clientVersion };
      const own = cfg.get('INNERTUBE_CONTEXT');
      const context = stranger ? { ...own, client: { ...own.client, visitorData: undefined } } : own;
      const visitor = !stranger && (cfg.get('VISITOR_DATA') || own.client.visitorData);
      if (visitor) headers['x-goog-visitor-id'] = visitor;
      const r = await fetch('/youtubei/v1/' + endpoint + '?prettyPrint=false', { method: 'POST', credentials: 'include', headers, body: JSON.stringify({ context, ...body }) });
      if (!r.ok) throw new Error('answer ' + r.status);
      const answer = await r.json();
      tubenest.postMessage(JSON.stringify({ ask: id, answer }, (k, v) => (LEAVE.has(k) ? undefined : v)));
    } catch (e) { send({ ask: id, error: String(e && e.message) }); }
  },
  async load(id, at) {
    wanted = id; stopped = false; held = false;
    try {
      const p = await until(able);
      if (wanted !== id) return;
      p.loadVideoById(id, at || 0);
      if (level !== 'auto') useLevel(p);
    } catch (e) { if (wanted === id) send({ id, error: 'YouTube is not answering.' }); }
  },
  play() { stopped = false; held = false; const p = player(); if (p && p.playVideo) p.playVideo(); },
  pause() { const p = player(); if (p && p.pauseVideo) p.pauseVideo(); },
  hold() { held = true; this.pause(); },
  release() { held = false; },
  seek(s) { const p = player(); if (p && p.seekTo) { p.seekTo(s, true); report(); } },
  stop() { this.pause(); stopped = true; wanted = ''; report(); },
  quality(q) { level = q; const p = player(); if (p) useLevel(p); setTimeout(report, 300); },
  rate(r) { rate = r; const p = player(); if (p && p.setPlaybackRate) p.setPlaybackRate(r); },
  captions(language) {
    const p = player(); if (!p || !p.setOption) return;
    if (!language) { p.setOption('captions', 'track', {}); return; }
    if (p.loadModule) p.loadModule('captions');
    const t = (p.getOption('captions', 'tracklist') || []).find((x) => x.languageCode === language);
    if (t) p.setOption('captions', 'track', t);
  },
  fill(on) { document.documentElement.classList.toggle('nest-fill', on); },
};
send({ ready: true });
