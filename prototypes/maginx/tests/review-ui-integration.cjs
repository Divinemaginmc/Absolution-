// Trusted local prototype only; packaged Chromium runs without its OS sandbox.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { pathToFileURL } = require('node:url');
const { chromium } = require('playwright-core');
const packaged = require('@sparticuz/chromium');
const root = path.resolve(__dirname, '..');

(async () => {
  const args = packaged.args.filter(arg => !['--disable-web-security', '--allow-running-insecure-content', '--disable-site-isolation-trials', '--single-process'].includes(arg));
  const browser = await chromium.launch({executablePath: process.env.CHROMIUM_PATH || await packaged.executablePath(), headless:true, args});
  try {
    const context = await browser.newContext({viewport:{width:390, height:844}, acceptDownloads:true});
    await context.route(/^https?:/, route => route.abort());
    const page = await context.newPage();
    await page.goto(pathToFileURL(path.join(root, 'index.html')).href);
    await page.locator('#build-brief').fill('Keep the original idea.');
    await page.locator('#review-file').setInputFiles({name:'example.html', mimeType:'text/html', buffer:Buffer.from('<!doctype html><html lang="en"><head><title>Example</title></head><body><h1>Example</h1><script>throw Error("must not execute")</script></body></html>')});
    await page.locator('#manual-review-title').waitFor({state:'visible'});
    await page.locator('[data-review-check="Design and original brief"]').selectOption({label:'Needs work (my assessment)'});
    await page.locator('#revision-request').fill('Keep colours.\n  Improve the menu.');
    const width = await page.evaluate(() => ({client:document.documentElement.clientWidth, scroll:document.documentElement.scrollWidth}));
    assert.ok(width.scroll <= width.client + 1, `prototype overflows phone viewport: ${JSON.stringify(width)}`);
    const [download] = await Promise.all([page.waitForEvent('download'), page.locator('#download-review').click()]);
    const note = fs.readFileSync(await download.path(), 'utf8');
    assert.match(note, /Keep the original idea\./);
    assert.match(note, /Design and original brief: Needs work \(my assessment\)/);
    assert.match(note, /Keep colours\.\n  Improve the menu\./);
    assert.match(note, /user-reported, not verified/);
    await page.locator('#review-file').setInputFiles({name:'new.html', mimeType:'text/html', buffer:Buffer.from('<h1>New</h1>')});
    assert.equal(await page.locator('#revision-request').inputValue(), '');
    assert.equal(await page.locator('[data-review-check="Design and original brief"]').inputValue(), 'Not reviewed');
    await context.close();
    console.log('Mobile-width review handoff integration passed (not an Android device test).');
  } finally { await browser.close(); }
})().catch(error => { console.error(error); process.exitCode = 1; });
