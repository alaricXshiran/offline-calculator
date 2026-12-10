// Sets VERSION in docs/app/sw.js to a fingerprint of every file the service worker saves.
// Run after changing any web app file:   node scripts/stamp-sw.js
// Then phones and computers pick up the new version on their next visit.
const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');

const APP = path.join(__dirname, '..', 'docs', 'app');
const SW = path.join(APP, 'sw.js');
const PATTERN = /const VERSION = 'acalc-([0-9a-f]+)';/;

// The fingerprint covers the files in FILES and sw.js itself (minus its own VERSION line)
function fingerprint(swSource) {
  const files = [...swSource.match(/const FILES = \[([\s\S]*?)\];/)[1].matchAll(/'([^']+)'/g)]
    .map((m) => m[1])
    .filter((file) => file !== './'); // the same file as index.html
  // Windows checkouts may have \r\n line endings and Linux ones \n: hash text the same either way
  const normalize = (text) => text.replace(/\r\n/g, '\n');
  const hash = crypto.createHash('sha256');
  hash.update(normalize(swSource.replace(PATTERN, '')));
  for (const file of files) {
    hash.update(file);
    const bytes = fs.readFileSync(path.join(APP, file));
    hash.update(file.endsWith('.png') ? bytes : normalize(bytes.toString('utf8')));
  }
  return hash.digest('hex').slice(0, 12);
}

function currentStamp(swSource) {
  return swSource.match(PATTERN)[1];
}

if (require.main === module) {
  const source = fs.readFileSync(SW, 'utf8');
  const stamp = fingerprint(source);
  if (stamp === currentStamp(source)) {
    console.log(`sw.js is up to date (acalc-${stamp})`);
  } else {
    fs.writeFileSync(SW, source.replace(PATTERN, `const VERSION = 'acalc-${stamp}';`));
    console.log(`sw.js VERSION set to acalc-${stamp}`);
  }
}

module.exports = { fingerprint, currentStamp, SW, APP };
