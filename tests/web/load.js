// Loads the web app's scripts the way a browser does: all in one shared global scope,
// in the same order as index.html. Tests then read the functions and classes out of it.
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const APP = path.join(__dirname, '..', '..', 'docs', 'app');

function loadApp() {
  const context = vm.createContext({ console });
  for (const file of ['decimal.js', 'engine.js', 'calculator.js']) {
    vm.runInContext(fs.readFileSync(path.join(APP, file), 'utf8'), context, { filename: file });
  }
  // Top-level const/class names live in the script scope, so read them by evaluating their names
  return (name) => vm.runInContext(name, context);
}

module.exports = { loadApp, APP };
