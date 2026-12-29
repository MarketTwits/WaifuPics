// node scripts/web_smoke.cjs <prepare_web.py output>. Requires playwright-core and Chrome.
const { chromium } = require('playwright-core');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const http = require('node:http');
const path = require('node:path');
const { gzipSync } = require('node:zlib');

const root = path.resolve(process.argv[2]);
const mime = {
  '.html': 'text/html', '.js': 'application/javascript', '.mjs': 'application/javascript',
  '.wasm': 'application/wasm', '.png': 'image/png', '.css': 'text/css',
  '.webmanifest': 'application/manifest+json', '.ttf': 'font/ttf',
};
const assets = new Map();
for (const name of fs.readdirSync(root, {recursive: true})) {
  const file = path.join(root, name);
  if (!fs.statSync(file).isFile()) continue;
  const data = fs.readFileSync(file);
  const compress = /\.(m?js|wasm|html|ttf|webmanifest)$/.test(name);
  assets.set('/gallery/' + name.split(path.sep).join('/'), {
    body: compress ? gzipSync(data) : data,
    headers: {'Content-Type': mime[path.extname(name)] || 'application/octet-stream',
      ...(compress ? {'Content-Encoding': 'gzip'} : {})}
  });
}

let simulateUpdate = false, serverOffline = false;
let origin, photo, received = 0, responses = 0, failWasm = false;
const server = http.createServer((req, res) => {
  // Chrome can revalidate sw.js outside the tab's DevTools network settings.
  if (serverOffline) return req.socket.destroy();
  const url = new URL(req.url, origin);
  const key = url.pathname.endsWith('/') ? url.pathname + 'index.html' : url.pathname;
  function send(body, headers) {
    const data = Buffer.from(body);
    received += data.length;
    res.writeHead(200, {...headers, 'Content-Length': data.length});
    res.end(data);
  }
  if (simulateUpdate && key.endsWith('/sw.js')) {
    const script = fs.readFileSync(path.join(root, key.slice('/gallery/'.length)), 'utf8');
    return send(script.replace('const VERSION = "', 'const VERSION = "test-'), {'Content-Type': mime['.js']});
  }
  if (failWasm && key === '/gallery/wasm/composeApp.js') {
    failWasm = false;
    return res.writeHead(503).end();
  }
  if (key === '/v4/images/random') {
    return send(JSON.stringify(Array.from({length: 15}, (_, i) => ({
      id: 125+i, artist_name: 'Local', rating: 'safe', color_dominant: [231,42,90],
      color_palette: [[231,42,90]], tags: ['local'], source_url: null, url: origin+'/photo-'+i+'.png'
    }))), {'Content-Type': 'application/json'});
  }
  if (key.startsWith('/photo-')) {
    responses++;
    return send(photo, {'Content-Type': 'image/png'});
  }
  if (key.endsWith('/nekos-proxy-config.js')) {
    const config = fs.readFileSync(path.join(root, key.slice('/gallery/'.length)), 'utf8');
    return send(config+'\nglobalThis.WAIFUPICS_NEKOS_API_URL="'+origin+'/v4/";', {'Content-Type': mime['.js']});
  }
  const asset = assets.get(key);
  if (!asset) return res.writeHead(404).end();
  send(asset.body, asset.headers);
});

// Check displayed pixels, not just HTTP success. Time includes screenshot sampling overhead.
async function imageVisible(page, guide = false) {
  const png = await page.screenshot({clip: {x: 100, y: 210, width: 215, height: 360}});
  return page.evaluate(async ([data, guide]) => {
    const canvas = new OffscreenCanvas(20, 20);
    const ctx = canvas.getContext('2d');
    ctx.drawImage(await createImageBitmap(await (await fetch(data)).blob()), 0, 0, 20, 20);
    const pixels = ctx.getImageData(0,0,20,20).data;
    let matches = 0, dimmed = 0;
    for (let i=0; i<pixels.length; i+=4) {
      if (pixels[i]<20 && pixels[i+1]>235 && pixels[i+2]<20) matches++;
      if (pixels[i]<20 && pixels[i+1]>50 && pixels[i+1]<140 && pixels[i+2]<20) dimmed++;
    }
    return matches > 100 && (!guide || dimmed > 50);
  }, ['data:image/png;base64,' + png.toString('base64'), guide]);
}

async function check(variant) {
  const context = await chromium.launchPersistentContext('', {
    channel:'chrome', headless:true, args:['--enable-unsafe-swiftshader'], viewport: {width:415, height:840}
  });
  try {
    const url = origin + '/gallery/' + variant;
    const errors = [];
    context.on('page', p => p.on('pageerror', err => errors.push(err.message)));
    const page = await context.newPage();
    const cdp = await context.newCDPSession(page);
    await cdp.send('Page.enable');
    photo = Buffer.from(await page.evaluate(() => {
      const canvas = document.createElement('canvas');
      canvas.width = 480;
      canvas.height = 640;
      const ctx = canvas.getContext('2d');
      ctx.fillStyle = '#00ff00';
      ctx.fillRect(0,0,480,640);
      return canvas.toDataURL().split(',')[1];
    }), 'base64');
    received = responses = 0;
    failWasm = variant === '?failure=1';
    const first = page.waitForResponse(r => r.url().startsWith(origin+'/photo-'), {timeout: 45000});
    await page.goto(url, {waitUntil:'commit'});
    await first;
    for (let n=0; !(await imageVisible(page)); n++) {
      if (n>50) throw Error('First image missing: ' + errors.join(', '));
      await page.waitForTimeout(80);
    }
    const firstImage = await page.evaluate(() => ({
      firstImageMs: Math.round(performance.now()),
      pageTransferBytes: [...performance.getEntriesByType('navigation'), ...performance.getEntriesByType('resource')]
        .reduce((n, item) => n + item.transferSize, 0)
    }));
    await page.waitForFunction(() => !!navigator.serviceWorker.controller, null, {timeout: 45000});
    assert.deepEqual((await cdp.send('Page.getInstallabilityErrors')).installabilityErrors, []);
    const cached = await page.evaluate(async () => (await Promise.all((await caches.keys())
      .filter(name => name.startsWith('waifupics-shell:')).map(async name =>
        (await (await caches.open(name)).keys()).map(req => req.url)))).flat());
    assert(cached.length && !cached.some(u => /\/photo-|\/v4\//.test(u)));
    if (variant === '?failure=1') {
      assert(!failWasm);
      assert(page.url().includes('runtime=js'));
    }
    const selectedUrl = page.url();
    assert.equal(cached.find(u => u.includes('composeApp.js?v=')).includes('/wasm/'), !variant.startsWith('?'));
    const installBytes = received;
    if (variant === '' || variant === '?runtime=js') {
      // Both the original green photo and the dimmed area must be visible.
      for (let n=0; !(await imageVisible(page, true)); n++) {
        if (n>50) throw Error('First-run spotlight missing: ' + errors.join(', '));
        await page.waitForTimeout(100);
      }
      // Focus the canvas through its scrim. No underlying action should be triggered.
      await page.mouse.click(15, 290);
      await page.keyboard.press('ArrowRight');
      const progress = mask => JSON.parse(localStorage.getItem('nekoSettings') ?? '{}').guideMask === mask;
      await page.waitForFunction(progress, 1);
      await page.keyboard.press('Escape');
      await page.waitForFunction(progress, -1);
      simulateUpdate = true;
      await page.evaluate(() => {
        sessionStorage.setItem('test-state', 'retained');
        window.addEventListener('waifu-available', () => { window.promptReady = true; });
        window.dispatchEvent(new Event('waifu-check'));
      });
      await page.waitForFunction(() => window.promptReady === true, null, {timeout: 45000});
      assert(await page.evaluate(async () => !!(await navigator.serviceWorker.getRegistration()).waiting));
      const shells = await page.evaluate(async () => (await caches.keys()).filter(k => k.startsWith('waifupics-shell:')));
      assert.equal(shells.length, 2);
      assert.equal(shells.filter(k => k.includes('test-')).length, 1);
      const reload = page.waitForEvent('framenavigated', f => f === page.mainFrame());
      // Compose renders the dialog on a canvas. Hit Restart now in the fixed 415 × 840 viewport.
      await page.waitForTimeout(1200);
      await page.mouse.click(207, 735);
      await reload;
      await page.waitForFunction(() => performance.getEntriesByName('waifu-ready').length > 0);
      assert.equal(await page.evaluate(() => sessionStorage.getItem('test-state')), 'retained');
      assert(await page.evaluate(progress, -1));
      const active = await page.evaluate(async () => (await caches.keys()).filter(k => k.startsWith('waifupics-shell:')));
      assert.deepEqual(active, shells.filter(k => k.includes('test-')));
    }
    // The restarted tab may still be requesting the feed or registering its worker.
    await page.waitForLoadState('networkidle');
    await page.close();
    serverOffline = true;
    await context.setOffline(true);
    const beforeOffline = received;
    const offline = await context.newPage();
    await offline.goto(selectedUrl + (selectedUrl.includes('?') ? '&' : '?') + 'offline=1', {waitUntil: 'commit'});
    await offline.locator('canvas').first().waitFor({state:'visible'});
    await offline.waitForFunction(() => performance.getEntriesByName('waifu-ready').length > 0);
    assert.equal(await offline.locator('#startup').count(), 0);
    assert.equal(received, beforeOffline);
    assert.deepEqual(errors, []);
    console.log(JSON.stringify({variant: variant || 'auto', ...firstImage, installBytes, responses,
      offline: true, update: simulateUpdate, cached: cached.length}));
  } finally {
    await context.close();
    serverOffline = simulateUpdate = false;
  }
}

(async () => {
  try {
    await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
    origin = 'http://127.0.0.1:' + server.address().port;
    for (const variant of ['', '?runtime=js', 'wasm/', '?failure=1']) await check(variant);
  } finally {
    server.close();

  }
})().catch(err => { console.error(err); process.exitCode = 1; });
