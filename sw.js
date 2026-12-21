// Offline support. The app itself is network-first, so a new release is picked up on the next visit;
// versioned CDN files and fonts are cache-first.
const CACHE = "bingo-v2";
const SHELL = ["./", "rules.js", "manifest.webmanifest", "icons/icon-192.png"];
const CDN = ["unpkg.com", "esm.run", "cdn.jsdelivr.net", "fonts.googleapis.com", "fonts.gstatic.com"];
self.addEventListener("install", e => e.waitUntil(caches.open(CACHE).then(c => c.addAll(SHELL)).then(() => self.skipWaiting())));
self.addEventListener("activate", e => e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k.startsWith("bingo-") && k !== CACHE).map(k => caches.delete(k)))).then(() => self.clients.claim())));
self.addEventListener("fetch", e => {
  const r = e.request, u = new URL(r.url);
  if (r.method !== "GET") return;
  const keep = res => { if (res.ok || res.type === "opaque") { const c = res.clone(); e.waitUntil(caches.open(CACHE).then(x => x.put(r, c))); } return res; };
  if (u.origin === location.origin) e.respondWith(fetch(r).then(keep).catch(() => caches.match(r, { ignoreSearch: true }).then(m => m || (r.mode === "navigate" ? caches.match("./") : Response.error()))));
  else if (CDN.includes(u.hostname)) e.respondWith(caches.match(r).then(m => m || fetch(r).then(keep)));
});
