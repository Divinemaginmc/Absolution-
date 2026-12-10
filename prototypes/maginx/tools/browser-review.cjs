#!/usr/bin/env node
/* Local review for trusted HTML only. This is not a sandbox or a security scanner. */
const fs = require('node:fs/promises');
const path = require('node:path');
const { chromium } = require('playwright-core');
const packaged = require('@sparticuz/chromium');

async function main() {
  const args = process.argv.slice(2);
  if (!args.includes('--trusted') || !args.includes('--out')) {
    throw Error('Usage: node tools/browser-review.cjs FILE.html --out NEW_DIRECTORY --trusted [--enable-js] [--brief BRIEF.txt]\nOnly use trusted files. Chromium is not a security sandbox. --enable-js executes the file and can access local/network resources.');
  }
  const value = option => { const i = args.indexOf(option); if (i < 0) return null; if (!args[i+1] || args[i+1].startsWith('--')) throw Error(`${option} requires a value`); return args[i+1]; };
  const input = args[0];
  if (!input || input.startsWith('--') || !/\.html?$/i.test(input)) throw Error('Choose a .html or .htm input file.');
  const output = value('--out');
  const briefPath = value('--brief');
  const js = args.includes('--enable-js');
  const allowed = new Set(['--trusted', '--enable-js', '--out', '--brief']);
  for (let i = 1; i < args.length; i++) {
    if (!allowed.has(args[i])) throw Error(`Unknown argument: ${args[i]}`);
    if (args[i] === '--out' || args[i] === '--brief') i++;
  }
  const file = await fs.readFile(input);
  if (!file.length || file.length > 2 * 1024 * 1024) throw Error('Input must be non-empty and at most 2 MB.');
  const originalBrief = briefPath ? await fs.readFile(briefPath, 'utf8') : null;
  // A new directory prevents silently overwriting prior runs or source files.
  await fs.mkdir(output);
  const html = file.toString('utf8');
  console.error('Preparing Chromium...');
  const executablePath = process.env.CHROMIUM_PATH || await packaged.executablePath();
  console.error('Launching Chromium...');
  // The bundled serverless Chromium requires no-sandbox; only review trusted inputs.
  const argsForBrowser = packaged.args.filter(arg => !['--disable-web-security', '--allow-running-insecure-content', '--disable-site-isolation-trials', '--single-process'].includes(arg));
  const browser = await chromium.launch({executablePath, headless:true, args: argsForBrowser});
  const report = {file:path.basename(input), javascriptEnabled:js, networkPolicy:'Offline mode, request interception and restrictive CSP; not a security boundary.', limitations:['Review trusted HTML only.', 'External resources and navigation are blocked; this can change appearance and behavior.', 'Screenshots and heuristics do not prove accessibility, correctness, security or functioning interactions.', 'No automated visual comparison or AI revision was performed.'], views:[]};
  try {
    for (const [name, width, height] of [['phone', 390, 844], ['desktop', 1280, 800]]) {
      console.error(`Reviewing ${name} viewport...`);
      const context = await browser.newContext({viewport:{width,height}, deviceScaleFactor:1, javaScriptEnabled:js, serviceWorkers:'block', acceptDownloads:false, offline:true, reducedMotion:'reduce'});
      const blocked = [];
      await context.route('**/*', route => { blocked.push(route.request().url()); return route.abort(); });
      const page = await context.newPage();
      const errors = [];
      page.on('pageerror', err => errors.push(String(err.message).slice(0,300)));
      // The policy applies before page content is parsed; original bytes are not modified on disk.
      const csp = `<meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src data:; style-src 'unsafe-inline'; font-src data:; script-src ${js ? "'unsafe-inline'" : "'none'"}; connect-src 'none'; form-action 'none'; base-uri 'none'; frame-src 'none'">`;
      const content = /<head(?:\s[^>]*)?>/i.test(html)
        ? html.replace(/<head(?:\s[^>]*)?>/i, match => match + csp)
        : html.replace(/^(\s*<!doctype[^>]*>)?/i, match => match + csp);
      console.error('Rendering document...');
      await page.setContent(content, {waitUntil:'load', timeout:15000});
      const dimensions = await page.evaluate(() => ({width:document.documentElement.scrollWidth, height:document.documentElement.scrollHeight}));
      if (dimensions.width > 5000 || dimensions.height > 20000) throw Error('Page exceeds the screenshot size limit (5000 × 20000 CSS pixels).');
      console.error('Taking screenshot...');
      await page.screenshot({path:path.join(output,`${name}.png`), fullPage:true, timeout:15000, animations:'disabled'});
      console.error('Measuring layout...');
      const measurements = await page.evaluate(() => {
        const doc = document.documentElement;
        const fields = [...document.querySelectorAll('input:not([type=hidden]):not([type=submit]):not([type=button]):not([type=reset]), select, textarea')];
        return {
          title: document.title,
          language: doc.lang || '',
          headingCount: document.querySelectorAll('h1').length,
          viewportWidth: innerWidth,
          documentWidth: doc.scrollWidth,
          horizontalOverflow: doc.scrollWidth > innerWidth + 1,
          missingImageAlt: [...document.images].filter(x => !x.hasAttribute('alt')).length,
          potentiallyUnlabeledFields: fields.filter(x => !x.labels?.length && !x.getAttribute('aria-label') && !x.getAttribute('aria-labelledby')).length,
          brokenImages: [...document.images].filter(x => x.currentSrc && !x.naturalWidth).length
        };
      });
      report.views.push({name, width, height, screenshot:`${name}.png`, measurements, blockedRequests:blocked.length, pageErrors:errors});
      await context.close();
    }
    await fs.writeFile(path.join(output,'report.json'), JSON.stringify(report,null,2) + '\n');
    const notes = ['MAGIN X browser review handoff', '', 'ORIGINAL BRIEF (unchanged):', originalBrief === null ? '(No brief provided)' : originalBrief, '', 'BROWSER MEASUREMENTS:', ...report.views.map(v => `- ${v.name}: ${v.width}px; page width ${v.measurements.documentWidth}px; horizontal overflow ${v.measurements.horizontalOverflow}; images missing alt ${v.measurements.missingImageAlt}; potentially unlabeled fields ${v.measurements.potentiallyUnlabeledFields}; blocked requests ${v.blockedRequests}; JavaScript errors ${v.pageErrors.length}`), '', 'Inspect screenshots and test intended actions separately. JavaScript ' + (js ? 'was enabled for this trusted file.' : 'was disabled.'), ...report.limitations, '', 'No automatic revision was made.'].join('\n');
    await fs.writeFile(path.join(output,'revision-handoff.txt'), notes);
    console.log(`Review saved to ${output}. Inspect screenshots and limitations in report.json.`);
  } finally { await browser.close(); }
}
main().catch(error => { console.error(error.message); process.exitCode=1; });
