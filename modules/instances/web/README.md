# WaifuPics for the web

Run from the repository root with JDK 17. Use an empty directory for each publication.

```sh
./gradlew :modules:instances:web:jsBrowserDistribution :modules:instances:web:wasmJsBrowserDistribution
python3 scripts/prepare_web.py build/site --proxy "$NEKOS_PROXY_BASE_URL"
python3 -m http.server 8080 --directory build/site
```

Open [the local server](http://localhost:8080/). The API proxy URL must include its version
and trailing slash. Without an override the local default is `http://127.0.0.1:8787/v4/`.
For deployment, serve the whole staged directory on HTTPS and return `application/wasm`
for Wasm files. Keep `sw.js`, the HTML and the proxy configuration revalidatable.

The default entry checks WasmGC support before loading the Wasm bundle. JS is the
fallback for unsupported browsers and startup failures. Use `?runtime=js` to force JS.
The separate `wasm/` entry runs Wasm directly. Direct Gradle distributions are useful
for development but do not include the generated offline asset manifest.

After the first successful online install, an offline launch opens Favorites.
Only static resources for the selected renderer are precached. The user-managed
offline album store has a separate lifetime. Network-only originals still need a
connection. When a new shell is ready, choose **Restart now** to activate it and return
to Home, Favorites or About. **Later** keeps this tab running until you restart from
About or close the old tabs. Other open tabs never reload automatically. A restart
restores the section and persisted data. Temporary search text and scroll position
are local to the tab.

## Browser check

With Chrome, Node 22 and `playwright-core` installed, run
`node scripts/web_smoke.cjs build/site`. The test serves a local fixture under a
subdirectory in fresh browser profiles. It checks automatic selection, JS, direct
Wasm, a simulated failure of the Wasm bundle, installability and offline restart.
The default and forced JS runs also stage an update, click **Restart now** and
verify the new cache and session storage before disconnecting the server.
It never calls the configured production API.

- `firstImageMs` runs from navigation until the fixture is visible in a sampled screenshot.
  It includes sampling overhead.
- `pageTransferBytes` sums browser navigation and resource transfer sizes at that point.
- `installBytes` counts response bodies sent by the local server through worker installation,
  including the initial navigation and gzip compression. It excludes HTTP headers.
- `responses` counts fixture image responses, including pager prefetches.

These numbers describe a local cold run. Compare the same hardware, Chrome version,
viewport and compression settings across builds.
