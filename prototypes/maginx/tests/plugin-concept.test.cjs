const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { JSDOM } = require('jsdom');
test('plugin concept is clearly a mock and supports mobile-friendly navigation and search', () => {
 const html=fs.readFileSync(path.join(__dirname,'../plugin-concept/index.html'),'utf8');
 const dom=new JSDOM(html,{runScripts:'dangerously'}), d=dom.window.document;
 assert.match(d.body.textContent,/Concept only/); assert.equal(d.querySelectorAll('[data-tab]').length,5);
 d.querySelector('[data-tab="Discover"]').click(); assert.equal(d.querySelector('#heading').textContent,'Discover');
 let s=d.querySelector('#search'); s.value='creative'; s.dispatchEvent(new dom.window.Event('input')); assert.match(d.querySelector('#list').textContent,/Creative Studio/); assert.doesNotMatch(d.querySelector('#list').textContent,/Filesystem/);
 s.value='none'; s.dispatchEvent(new dom.window.Event('input')); assert.match(d.querySelector('#list').textContent,/No sample items/);
 dom.window.close();
});

test('all additional plugin screens have honest preview controls and matching navigation', () => {
  const html=fs.readFileSync(path.join(__dirname,'../plugin-concept/screens.html'),'utf8');
  for (const screen of ['detail','skills','add','codex']) {
    const dom=new JSDOM(html,{url:`https://example.test/screens.html?screen=${screen}`,runScripts:'dangerously'}), d=dom.window.document;
    assert.match(d.querySelector('main').textContent,/Concept only/);
    assert.ok(d.querySelector('#screen').textContent.trim().length > 100);
    if (screen !== 'detail') assert.equal(d.querySelector('[aria-current="page"]').dataset.section,screen);
    if (screen === 'skills') { const b=d.querySelector('.toggle'); b.click(); assert.equal(b.getAttribute('aria-pressed'),'false'); }
    if (screen === 'add') { d.querySelector('[data-example]').click(); assert.equal(d.querySelector('#source').value,'https://mcp.deepwiki.com/mcp'); assert.equal(d.querySelector('.action').disabled,true); }
    if (screen === 'codex') assert.match(d.querySelector('#screen').textContent,/managed under Skills/);
    dom.window.close();
  }
});
