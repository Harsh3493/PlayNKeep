// Runs before YouTube's own scripts, with RULES (see AdRules.kt) and HIDE_SHORTS filled in by Watch.kt.
// Ads are part of the answers YouTube's pages get. Cutting them out there means the player never hears of them.
const inner = (o) => o !== null && typeof o === 'object';
const own = (o, k) => Object.prototype.hasOwnProperty.call(o, k);

/** Whether the path exists. "[]" and "*" stand for any child, "[-]" for a list entry that is to be removed as a whole. */
const has = (o, path, i = 0) => {
  if (i === path.length) return true;
  if (!inner(o)) return false;
  if (path[i] === '[]' || path[i] === '*' || path[i] === '[-]') return Object.values(o).some((c) => has(c, path, i + 1));
  return own(o, path[i]) && has(o[path[i]], path, i + 1);
};
const cut = (o, path, i = 0) => {
  if (!inner(o)) return false;
  const k = path[i];
  let done = false;
  if (k === '[-]') {
    if (Array.isArray(o)) for (let j = o.length - 1; j >= 0; j--) if (has(o[j], path, i + 1)) { o.splice(j, 1); done = true; }
  } else if (k === '[]' || k === '*') {
    for (const c of Object.values(o)) done = cut(c, path, i + 1) || done;
  } else if (own(o, k)) {
    if (i === path.length - 1) done = delete o[k]; else done = cut(o[k], path, i + 1);
  }
  return done;
};
const paths = (s) => (s || '').split(/\s+/).filter(Boolean).map((p) => p.split('.'));

/** "text" or "/pattern/", with an optional "url:" in front. */
const matcher = (s) => {
  const t = (s || '').replace(/^url:/, '');
  if (!t) return () => true;
  if (/^\/.+\/$/.test(t)) { try { const r = new RegExp(t.slice(1, -1)); return (u) => r.test(u); } catch (e) { return () => false; } }
  return (u) => u.includes(t);
};
const pruners = (name) => RULES.filter((r) => r[0] === name).map((r) => {
  const at = r.indexOf('propsToMatch');
  return { cut: paths(r[1]), need: paths(r[2]), url: matcher(at > 0 ? r[at + 1] : '') };
});
/** True when something was removed. */
const prune = (o, rules, url) => {
  let done = false;
  if (inner(o)) for (const r of rules) if (r.url(url) && r.need.every((p) => has(o, p))) for (const p of r.cut) done = cut(o, p) || done;
  return done;
};

const anywhere = pruners('json-prune').map((r) => ({ ...r, url: () => true }));
const fetched = pruners('json-prune-fetch-response');
const requested = pruners('json-prune-xhr-response');

// Asks for videos the way YouTube does for one that plays inside a list, which come without ads. When ads are only cut out of the
// answer, YouTube holds the video back for as long as they would have run, up to 16 seconds.
const write = JSON.stringify;
JSON.stringify = function (o, ...more) {
  try { if (inner(o) && typeof o.videoId === 'string' && inner(o.playbackContext) && inner(o.context) && !o.params) o = { ...o, params: 'eAFgAQ' }; } catch (e) {}
  return write.call(this, o, ...more);
};

const parse = JSON.parse;
JSON.parse = function (...a) { const o = parse.apply(this, a); try { prune(o, anywhere, ''); } catch (e) {} return o; };

const { json, text } = Response.prototype;
Response.prototype.json = function () {
  return json.call(this).then((o) => { try { prune(o, anywhere, ''); prune(o, fetched, this.url); } catch (e) {} return o; });
};
const cleanText = (t, rules, url) => {
  if (typeof t !== 'string' || !/^\s*[[{]/.test(t) || !rules.some((r) => r.url(url))) return t;
  try { const o = parse(t); return prune(o, rules, url) ? JSON.stringify(o) : t; } catch (e) { return t; }
};
Response.prototype.text = function () { return text.call(this).then((t) => cleanText(t, fetched, this.url)); };

const xhr = XMLHttpRequest.prototype;
for (const key of ['response', 'responseText']) {
  const d = Object.getOwnPropertyDescriptor(xhr, key);
  Object.defineProperty(xhr, key, {
    ...d,
    get() {
      const v = d.get.call(this);
      if (this.readyState !== 4) return v;
      if (inner(v) && this.responseType === 'json') { try { prune(v, anywhere, ''); prune(v, requested, this.responseURL); } catch (e) {} return v; }
      return cleanText(v, requested, this.responseURL);
    },
  });
}

// "set": values the page puts into its global variables.
const VALUES = { undefined: undefined, null: null, true: true, false: false, "''": '', 0: 0, 1: 1, '[]': [], '{}': {}, noopFunc: () => {} };
const roots = {};
for (const [name, path, value] of RULES) if (name === 'set') { const p = path.split('.'); (roots[p[0]] = roots[p[0]] || []).push([p.slice(1), VALUES[value]]); }
for (const root of Object.keys(roots)) {
  let now = window[root];
  const apply = () => {
    for (const [path, value] of roots[root]) {
      if (!path.length) { now = value; continue; }
      let o = now;
      for (const k of path.slice(0, -1)) o = inner(o) ? o[k] : undefined;
      if (inner(o)) o[path[path.length - 1]] = value;
    }
  };
  try { Object.defineProperty(window, root, { configurable: true, get: () => now, set: (v) => { now = v; try { apply(); } catch (e) {} } }); } catch (e) {}
}

// One rule per selector, so that one the engine doesn't know can't spoil the others.
const HIDE = [
  'ytm-ad-slot-renderer', 'ad-slot-renderer', 'ytm-promoted-video-renderer', 'ytm-promoted-sparkles-web-renderer', 'ytm-promoted-sparkles-text-search-renderer', 'ytm-companion-ad-renderer', 'ytm-companion-slot',
  'ytm-statement-banner-renderer', 'ytm-rich-item-renderer:has(ad-slot-renderer)', 'ytm-item-section-renderer:has(> lazy-list > ad-slot-renderer)', 'ytm-mealbar-promo-renderer', 'ytmusic-mealbar-promo-renderer', 'ytmusic-statement-banner-renderer',
  '.ytp-ad-module', '.ytp-suggested-action', '.ytp-paid-content-overlay', '.upsell-dialog-lightbox', 'ytm-app-promo-renderer', 'ytm-button-renderer:has(> a[href^="intent:"])', 'a[href^="intent:"]',
];
const SHORTS = [
  'ytm-pivot-bar-item-renderer:has(.pivot-shorts)', 'ytm-rich-section-renderer:has(ytm-shorts-lockup-view-model)', 'grid-shelf-view-model:has(ytm-shorts-lockup-view-model)', 'ytm-reel-shelf-renderer', 'ytm-shorts-lockup-view-model',
];
const dress = () => {
  const root = document.documentElement;
  if (!root) return false;
  const style = document.createElement('style');
  style.textContent = HIDE.map((s) => s + '{display:none!important}').concat(SHORTS.map((s) => '.nest-no-shorts ' + s + '{display:none!important}')).join('\n');
  root.appendChild(style);
  root.classList.toggle('nest-no-shorts', HIDE_SHORTS);
  return true;
};
if (!dress()) new MutationObserver((_, o) => { if (dress()) o.disconnect(); }).observe(document, { childList: true });

// If an ad still gets through: silent, fast, and skipped as soon as that is possible.
let before = null;
setInterval(() => {
  const player = document.querySelector('.html5-video-player');
  const video = player && player.querySelector('video');
  if (!video) return;
  if (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting')) {
    if (!before) before = { muted: video.muted, rate: video.playbackRate };
    video.muted = true;
    video.playbackRate = 16;
    player.querySelectorAll('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button').forEach((b) => b.click());
  } else if (before) {
    video.muted = before.muted;
    video.playbackRate = before.rate;
    before = null;
  }
}, 250);
