const VERSION = "520e093b334d49d7fb4369fc66615622ba6055fdba4b795218f79b36562bc64d";
const SHARED = ["731.js", "apple-touch-icon.png", "composeApp.js.LICENSE.txt", "composeResources/waifupics.modules.core.core_ui.generated.resources/drawable/favicon.png", "composeResources/waifupics.modules.core.core_ui.generated.resources/drawable/ic_app.xml", "composeResources/waifupics.modules.core.core_ui.generated.resources/drawable/ic_launcher.webp", "composeResources/waifupics.modules.core.core_ui.generated.resources/drawable/ic_launcher_background.xml", "composeResources/waifupics.modules.core.core_ui.generated.resources/drawable/ic_launcher_foreground.xml", "composeResources/waifupics.modules.core.core_ui.generated.resources/drawable/ic_warning.xml", "composeResources/waifupics.modules.core.core_ui.generated.resources/values/strings.commonMain.cvr", "composeResources/waifupics.modules.core.theme.generated.resources/files/Rubik-OFL.txt", "composeResources/waifupics.modules.core.theme.generated.resources/font/rubik.ttf", "composeResources/waifupics.modules.features.about.generated.resources/values/strings.commonMain.cvr", "composeResources/waifupics.modules.features.gallery.generated.resources/drawable/ic_heart.xml", "composeResources/waifupics.modules.features.gallery.generated.resources/values/strings.commonMain.cvr", "composeResources/waifupics.modules.features.navigation.generated.resources/drawable/about_menu_icon.xml", "composeResources/waifupics.modules.features.navigation.generated.resources/drawable/gallery_menu_icon.xml", "composeResources/waifupics.modules.features.navigation.generated.resources/drawable/home_menu_icon.xml", "composeResources/waifupics.modules.features.random.filter.generated.resources/values/strings.commonMain.cvr", "composeResources/waifupics.modules.features.random.image.generated.resources/drawable/ic_bookmark.xml", "composeResources/waifupics.modules.features.random.image.generated.resources/drawable/ic_bookmark_solid.xml", "composeResources/waifupics.modules.features.random.image.generated.resources/drawable/ic_filter.xml", "composeResources/waifupics.modules.features.random.image.generated.resources/drawable/ic_flag.xml", "composeResources/waifupics.modules.features.random.image.generated.resources/drawable/ic_heart.xml", "composeResources/waifupics.modules.features.random.image.generated.resources/drawable/ic_heart_solid.xml", "composeResources/waifupics.modules.features.random.image.generated.resources/drawable/ic_refresh.xml", "composeResources/waifupics.modules.features.random.image.generated.resources/drawable/ic_rotate.xml", "composeResources/waifupics.modules.features.random.image.generated.resources/drawable/ic_share.xml", "composeResources/waifupics.modules.features.random.image.generated.resources/values/strings.commonMain.cvr", "composeResources/waifupics.modules.features.random.report.generated.resources/values/strings.commonMain.cvr", "favicon.ico", "favicon.png", "icon-192.png", "icon-512.png", "index.html", "manifest.webmanifest", "nekos-proxy-config.js", "startup.js"];
const PRIMARY = ["composeApp.js?v=ac17de6e298b9afc15c2", "6c56c39d16176f79727d.wasm"];
const WASM = ["wasm/composeApp.js?v=9d801e7ba2f321fd2e22", "wasm/6c56c39d16176f79727d.wasm", "wasm/ecc4b54905590ccf87b7.wasm"];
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
