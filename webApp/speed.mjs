// Opens the web app the way a cheap phone does (small screen, slow processor, slow network) and times it.
//   npm install --no-save puppeteer-core && node speed.mjs SITE_FOLDER_OR_ADDRESS SHOTS_FOLDER
// CHROME: where Chrome is (default /usr/bin/google-chrome). For a folder it fails when the app doesn't start, the page
// reports an error, or the learner is left with an empty page while it loads. An address is only measured.
import { createServer } from 'node:http';
import { appendFileSync, existsSync, mkdirSync, readFileSync, statSync } from 'node:fs';
import { gzipSync } from 'node:zlib';
import { extname, join, normalize } from 'node:path';
import puppeteer from 'puppeteer-core';

const [site, shots] = process.argv.slice(2), live = /^https?:/.test(site);
mkdirSync(shots, { recursive: true });
const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.wasm': 'application/wasm', '.css': 'text/css', '.csv': 'text/csv', '.txt': 'text/plain', '.png': 'image/png' };
let url = live ? site.replace(/\/$/, '') + '/app.html' : '', server;
if (!live) {
  const packed = new Map(); // compressed like GitHub Pages does
  server = createServer((q, r) => {
    const f = normalize(join(site, decodeURIComponent(new URL(q.url, 'http://x').pathname)));
    if (!existsSync(f) || statSync(f).isDirectory()) { r.writeHead(404); return r.end(); }
    if (!packed.has(f)) packed.set(f, gzipSync(readFileSync(f)));
    r.writeHead(200, { 'content-type': TYPES[extname(f)] || 'application/octet-stream', 'cache-control': 'max-age=600', 'content-encoding': 'gzip' });
    r.end(packed.get(f));
  }).listen(0, '127.0.0.1');
  await new Promise((ok) => server.once('listening', ok));
  url = `http://127.0.0.1:${server.address().port}/app.html`;
}

// Runs before the page's own code: notes when the app says it is open (its web_open event) and when nothing is on screen.
function watch() {
  const w = window.speed = { blank: 0, ready: 0, longest: 0 };
  let last = performance.now();
  try { new PerformanceObserver((l) => l.getEntries().forEach((e) => { w.longest = Math.max(w.longest, e.duration); })).observe({ type: 'longtask', buffered: true }); } catch (e) {}
  setInterval(() => {
    const now = performance.now(), l = document.getElementById('loading'), painted = performance.getEntriesByName('first-contentful-paint').length;
    if (!w.ready && (window.dataLayer || []).some((a) => a[0] === 'event' && a[1] === 'web_open')) w.ready = now;
    if (!w.ready && painted && !(l && l.offsetWidth && getComputedStyle(l).opacity > 0.9)) w.blank += now - last;
    last = now;
  }, 50);
}

const browser = await puppeteer.launch({ executablePath: process.env.CHROME || '/usr/bin/google-chrome', args: ['--no-sandbox', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
const NETS = { 'slow 4G': { download: 1.6e6 / 8, upload: 0.75e6 / 8, latency: 150 }, 'good 4G': { download: 9e6 / 8, upload: 1.5e6 / 8, latency: 60 } };
const out = [], bad = [];
await Promise.all(Object.entries(NETS).map(async ([net, speed]) => {
  const context = await browser.createBrowserContext(), page = await context.newPage();
  page.on('pageerror', (e) => bad.push(`${net}: ${e.message}`));
  const cdp = await page.createCDPSession();
  await cdp.send('Network.enable');
  await cdp.send('Network.setBlockedURLs', { urls: ['*googletagmanager.com*', '*google-analytics.com*'] }); // test visits don't count as learners
  await page.setViewport({ width: 360, height: 740, deviceScaleFactor: 2, isMobile: true, hasTouch: true });
  await page.evaluateOnNewDocument(watch);
  await page.emulateNetworkConditions(speed);
  await page.emulateCPUThrottling(4);
  for (const visit of ['first', 'again']) {
    const name = join(shots, `${live ? 'live-' : ''}${net.replace(' ', '-')}-${visit}`);
    await page.goto(url, { waitUntil: 'domcontentloaded', timeout: 60_000 });
    if (visit === 'first') { await new Promise((r) => setTimeout(r, 5000)); await page.screenshot({ path: `${name}-1-loading.png` }); }
    const ok = await page.waitForFunction(() => window.speed.ready && !document.getElementById('loading'), { timeout: 120_000, polling: 100 }).catch(() => null);
    if (!ok) bad.push(`${net}, ${visit} visit: the app didn't start`);
    await page.screenshot({ path: `${name}-2-open.png` });
    await new Promise((r) => setTimeout(r, 2000));
    await page.screenshot({ path: `${name}-3-later.png` });
    const m = await page.evaluate(() => ({ ...window.speed, paint: performance.getEntriesByName('first-contentful-paint')[0]?.startTime ?? 0, last: Math.max(...performance.getEntriesByType('resource').filter((r) => r.startTime < window.speed.ready).map((r) => r.responseEnd)) }));
    if (m.blank > 300) bad.push(`${net}, ${visit} visit: an empty page for ${(m.blank / 1000).toFixed(1)} s`);
    out.push(`| ${net} | ${visit} | ${[m.paint, m.blank, m.last, m.ready, m.longest].map((x) => (x / 1000).toFixed(1)).join(' | ')} |`);
  }
  await context.close();
}));
await browser.close(); server?.close();
const table = [`| Network | Visit | First paint (s) | Empty page (s) | Downloads done (s) | App open (s) | Longest freeze (s) |`, '|---|---|---|---|---|---|---|', ...out.sort()].join('\n');
console.log(table);
if (process.env.GITHUB_STEP_SUMMARY) appendFileSync(process.env.GITHUB_STEP_SUMMARY, `### ${live ? 'Live now' : 'This build'}: opening the web app on a cheap phone\n${table}\n`);
bad.forEach((b) => console.log((live ? 'note: ' : '::error::') + b));
process.exit(bad.length && !live ? 1 : 0);
