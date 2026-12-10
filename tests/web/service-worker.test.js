// Guards the offline copy: every file the app needs is saved, and VERSION changes when files change
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { fingerprint, currentStamp, SW, APP } = require('../../scripts/stamp-sw');

const source = fs.readFileSync(SW, 'utf8');
const saved = new Set([...source.match(/const FILES = \[([\s\S]*?)\];/)[1].matchAll(/'([^']+)'/g)].map((m) => m[1]));

test('sw.js VERSION matches the files (run `node scripts/stamp-sw.js` after changing the web app)', () => {
  assert.equal(currentStamp(source), fingerprint(source));
});

test('every file the page loads is in the offline copy', () => {
  const html = fs.readFileSync(path.join(APP, 'index.html'), 'utf8');
  const manifest = JSON.parse(fs.readFileSync(path.join(APP, 'manifest.webmanifest'), 'utf8'));
  const used = [
    ...[...html.matchAll(/(?:src|href)="([^"]+)"/g)].map((m) => m[1]).filter((u) => !/^(https?:|#|\.\.)/.test(u)),
    ...manifest.icons.map((icon) => icon.src),
  ];
  for (const file of used) assert.ok(saved.has(file), `${file} is used by the page but missing from FILES in sw.js`);
});

test('every file in the offline copy exists', () => {
  for (const file of saved) if (file !== './') assert.ok(fs.existsSync(path.join(APP, file)), `${file} is in FILES but doesn't exist`);
});
