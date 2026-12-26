// Tells the app what is playing, and does what the lock screen and the app's own controls ask for.
const MUSIC = location.hostname === 'music.youtube.com';
const player = () => document.getElementById('movie_player') || document.querySelector('.html5-video-player');
const video = () => { const p = player(); return p && p.querySelector('video'); };
const inAd = (p) => p.classList.contains('ad-showing') || p.classList.contains('ad-interrupting');

// YouTube stops a video when its page is hidden. Whether it goes on is for the app to decide.
for (const [k, v] of [['visibilityState', 'visible'], ['webkitVisibilityState', 'visible'], ['hidden', false], ['webkitHidden', false]]) Object.defineProperty(document, k, { configurable: true, get: () => v });
for (const e of ['visibilitychange', 'webkitvisibilitychange', 'freeze']) document.addEventListener(e, (x) => x.stopImmediatePropagation(), true);

let stopped = false;
let last = '';

/** Previews in lists play silently by themselves and don't count. */
const onItsPage = () => MUSIC || /^\/(watch|shorts|live)\b/.test(location.pathname);

const state = () => {
  const p = player();
  const v = video();
  if (stopped || !p || !v || !p.getVideoData || v.readyState === 0 || (!onItsPage() && (v.muted || v.paused))) return { id: '' };
  const d = p.getVideoData() || {};
  return {
    id: d.video_id || '', list: d.list || (p.getPlaylistId && p.getPlaylistId()) || (MUSIC || onItsPage() ? new URLSearchParams(location.search).get('list') : '') || '', title: d.title || '', author: d.author || '',
    playing: !v.paused && !v.ended, position: v.currentTime, duration: Number.isFinite(v.duration) && !d.isLive ? v.duration : 0, wide: v.videoWidth === 0 || v.videoWidth >= v.videoHeight,
  };
};
const report = () => {
  const p = player();
  if (p && inAd(p)) return;
  const now = JSON.stringify(state());
  if (now !== last) { last = now; tubenest.postMessage(now); }
};
for (const e of ['play', 'playing', 'pause', 'seeked', 'ended', 'emptied', 'durationchange']) document.addEventListener(e, (x) => {
  if (!(x.target instanceof HTMLVideoElement)) return;
  if (e === 'play') stopped = false;
  // The first video after opening the site starts without sound, as in a browser. Here opening it was a tap.
  if (e === 'playing' && x.target.muted && onItsPage()) { const p = player(); if (p && !inAd(p) && p.unMute) { p.unMute(); x.target.muted = false; } }
  report();
}, true);
setInterval(report, 1000);

const press = (selector) => { const b = document.querySelector(selector); if (b) b.click(); return !!b; };
window.__tubenest = {
  play() { stopped = false; const p = player(); if (p) p.playVideo(); },
  pause() { const p = player(); if (p) p.pauseVideo(); },
  seek(s) { const p = player(); if (p) p.seekTo(s, true); },
  next() { if (!MUSIC || !press('ytmusic-player-bar .next-button')) { const p = player(); if (p) p.nextVideo(); } },
  previous() { if (!MUSIC || !press('ytmusic-player-bar .previous-button')) { const p = player(); if (p) p.previousVideo(); } },
  stop() { this.pause(); stopped = true; report(); },
  shorts(hide) { document.documentElement.classList.toggle('nest-no-shorts', hide); },
};
