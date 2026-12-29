// Only install the selected renderer. Never cache API or user image requests here.
const useWasm = WASM.length > 0 && new URL(self.location.href).searchParams.has("wasm");
const FILES = SHARED.concat(useWasm ? WASM : PRIMARY);
const prefix = "waifupics-shell:" + self.registration.scope + ":";
const current = prefix + VERSION + (useWasm ? ":wasm" : ":default");
const assets = new Set(FILES.map(path => new URL(path, self.registration.scope).href));
const index = new URL("index.html", self.registration.scope).href;

self.addEventListener("install", event => {
  // A partial install must leave the previous version working.
  event.waitUntil(caches.open(current).then(cache => cache.addAll(
    Array.from(assets, url => new Request(url, { cache: /\/[a-f0-9]{16,}\.wasm$|[?]v=[a-f0-9]{20}$/.test(url) ? "force-cache" : "no-cache" }))
  )));
});

self.addEventListener("activate", event => {
  event.waitUntil((async () => {
    for (const key of await caches.keys()) {
      if (key.startsWith(prefix) && key !== current) await caches.delete(key);
    }
    await self.clients.claim();
  })());
});

self.addEventListener("fetch", event => {
  if (event.request.method !== "GET") return;
  const url = new URL(event.request.url);
  if (event.request.mode === "navigate") url.search = "";
  const key = url.href === self.registration.scope ? index : url.href;
  if (!assets.has(key)) return;
  event.respondWith(caches.open(current).then(async cache =>
    (await cache.match(key)) || fetch(event.request)
  ));
});

self.addEventListener("message", event => {
  if (event.data?.type === "ACTIVATE_UPDATE") event.waitUntil(self.skipWaiting());
});
