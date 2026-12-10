// Connects the page to the Calculator: button taps in, display text out.
// Like CalculatorScreen.kt and CalculatorViewModel.kt in the Android app.

const calc = new Calculator();

// Screen settings (the Calculator itself doesn't need these)
const ui = {
  advanced: false,     // Simple or Advanced mode
  second: false,       // 2nd key is on: scientific keys show their second function
  fractions: false,    // S⇔D is on: answers show as fractions when possible
};

// Every key press goes through here: press it, save a finished "=" to the history,
// keep the unfinished calculation (so closing the page loses nothing), then redraw
function pressKey(key) {
  calc.press(key);
  const done = calc.takeCompleted();
  if (done) History.add(done);
  saveDraft();
  render();
  // Screen readers: say the answer after "=", or what went wrong (the keys already say their own names)
  if (done) announce('equals ' + answerText(done.result));
  else if (calc.error) announce(ERRORS[calc.error]);
  else if (key.type === 'clear') announce('Cleared');
}

// Puts text in the hidden live region, which screen readers read aloud
const announcer = document.getElementById('announce');
function announce(message) {
  announcer.textContent = '';
  requestAnimationFrame(() => { announcer.textContent = message.replace(/−/g, 'minus '); });
}

// ---------- Remembering settings between visits ----------
// localStorage keeps small bits of text on this device. Wrapped in try/catch because
// some browsers (e.g. private mode) refuse it, and the calculator must still work.
function loadSettings() {
  try {
    const saved = JSON.parse(localStorage.getItem('acalc-settings') || '{}');
    ui.advanced = saved.advanced === true;
    calc.angleMode = saved.angle === 'RAD' ? 'RAD' : 'DEG';
  } catch { /* nothing saved, or storage blocked: use the defaults */ }
}
function saveDraft() {
  try { localStorage.setItem('acalc-draft', JSON.stringify(calc.editor.tokens)); } catch { /* not saved */ }
}
function loadDraft() {
  try {
    const tokens = JSON.parse(localStorage.getItem('acalc-draft') || '[]');
    if (Array.isArray(tokens) && tokens.every((t) => typeof t === 'string')) calc.restore(tokens);
  } catch { /* nothing saved, or it was damaged: start empty */ }
}
function saveSettings() {
  try {
    localStorage.setItem('acalc-settings', JSON.stringify({ advanced: ui.advanced, angle: calc.angleMode }));
  } catch { /* storage blocked: settings just won't be remembered */ }
}

// ---------- The scientific keys (scientificRows() in CalculatorScreen.kt) ----------
// Each entry: [normal key, 2nd key]. A key is [label, type, value].
const SCIENTIFIC = [
  [['2nd', 'second']],
  [['sin', 'function', 'sin('], ['sin⁻¹', 'function', 'sin⁻¹(']],
  [['cos', 'function', 'cos('], ['cos⁻¹', 'function', 'cos⁻¹(']],
  [['tan', 'function', 'tan('], ['tan⁻¹', 'function', 'tan⁻¹(']],
  [['π', 'constant', 'π']],

  [['ln', 'function', 'ln('], ['eˣ', 'function', 'e^(']],
  [['log', 'function', 'log('], ['10ˣ', 'function', '10^(']],
  [['√', 'prefix', '√'], ['∛', 'prefix', '∛']],
  [['xʸ', 'operator', '^'], ['mod', 'operator', ' mod ']],
  [['e', 'constant', 'e'], ['|x|', 'function', 'abs(']],

  [['x²', 'postfix', '²'], ['1/x', 'postfix', '⁻¹']],
  [['x!', 'postfix', '!'], ['x³', 'postfix', '³']],
  [['(', 'open']],
  [[')', 'close']],
  [['Ans', 'constant', 'Ans']],

  [['nCr', 'operator', 'C'], ['nPr', 'operator', 'P']],
  [['x̄', 'function', 'mean('], ['σx', 'function', 'σx(']],
  [['sx', 'function', 'sx('], ['Σx', 'function', 'sum(']],
  [[',', 'comma']],
  [['S⇔D', 'fraction']],
];

// What screen readers say for each scientific key, and its computer-keyboard shortcut (see KEYBOARD below)
const SPOKEN = {
  '2nd': ['second function', ''], 'sin': ['sine', 's'], 'sin⁻¹': ['inverse sine', 'S'],
  'cos': ['cosine', 'c'], 'cos⁻¹': ['inverse cosine', 'C'], 'tan': ['tangent', 't'], 'tan⁻¹': ['inverse tangent', 'T'],
  'π': ['pi', 'p'], 'ln': ['natural log', 'l'], 'eˣ': ['e to the power', 'L'], 'log': ['log', 'g'],
  '10ˣ': ['ten to the power', 'G'], '√': ['square root', 'r'], '∛': ['cube root', 'R'], 'xʸ': ['power', '^'],
  'mod': ['mod', 'm'], 'e': ['e', 'e'], '|x|': ['absolute value', 'a'], 'x²': ['squared', ''],
  '1/x': ['reciprocal', ''], 'x!': ['factorial', '!'], 'x³': ['cubed', ''], '(': ['open bracket', '('],
  ')': ['close bracket', ')'], 'Ans': ['previous answer', 'A'], 'nCr': ['combinations', ''],
  'nPr': ['permutations', ''], 'x̄': ['mean', ''], 'σx': ['population standard deviation', ''],
  'sx': ['sample standard deviation', ''], 'Σx': ['sum', ''], ',': ['comma', ','], 'S⇔D': ['show as fraction', 'f'],
};

// Builds the 20 scientific buttons once; drawScientific() updates their labels
const scientificPanel = document.getElementById('scientific');
const scientificButtons = SCIENTIFIC.map((choices, index) => {
  const button = document.createElement('button');
  button.className = 'k fn';
  button.dataset.index = index;
  scientificPanel.appendChild(button);
  return button;
});
function drawScientific() {
  SCIENTIFIC.forEach((choices, index) => {
    const [label, type] = (ui.second && choices[1]) || choices[0]; // 2nd version if there is one
    const button = scientificButtons[index];
    button.textContent = label;
    const [spoken, shortcut] = SPOKEN[label] || [label, ''];
    button.setAttribute('aria-label', spoken);
    button.title = shortcut ? `${spoken} (key: ${shortcut})` : spoken; // tooltip on a computer
    // "2nd" and "S⇔D" light up while they're switched on
    const on = (type === 'second' && ui.second) || (type === 'fraction' && ui.fractions);
    button.classList.toggle('on', on);
    if (type === 'second' || type === 'fraction') button.setAttribute('aria-pressed', String(on));
    else button.removeAttribute('aria-pressed');
  });
}

scientificPanel.addEventListener('click', (event) => {
  const button = event.target.closest('button[data-index]');
  if (!button) return;
  const choices = SCIENTIFIC[button.dataset.index];
  pressScientific((ui.second && choices[1]) || choices[0]);
});

// A scientific key, from a tap or the computer keyboard
function pressScientific([, type, value]) {
  if (type === 'second') ui.second = !ui.second;
  else if (type === 'fraction') ui.fractions = !ui.fractions;
  else {
    // The 2nd key only applies to the next scientific key (like the Android app)
    if (['function', 'prefix', 'constant', 'postfix', 'operator'].includes(type)) ui.second = false;
    pressKey({ type, value });
    return;
  }
  render();
}

// ---------- The number pad and edit bar ----------

// Turns a button's data-key into the key object Calculator.press() expects
function keyFromName(name) {
  if (name >= '0' && name <= '9') return { type: 'digit', value: name };
  switch (name) {
    case '.': return { type: 'decimal' };
    case '+': case '−': case '×': case '÷': return { type: 'operator', value: name };
    case '%': return { type: 'percent' };
    case 'brackets': case 'open': case 'close': case 'backspace': case 'clear': case 'equals':
    case 'undo': case 'redo': case 'left': case 'right':
      return { type: name };
    default: return null;
  }
}

// One listener for the number pad and edit bar: find which button was tapped and press its key
document.querySelectorAll('.numbers, .editbar').forEach((area) => area.addEventListener('click', (event) => {
  const button = event.target.closest('button[data-key]');
  if (!button) return;
  const key = keyFromName(button.dataset.key);
  if (key) pressKey(key);
}));

// DEG / RAD switch
document.getElementById('angle').addEventListener('click', () => {
  calc.angleMode = calc.angleMode === 'DEG' ? 'RAD' : 'DEG';
  saveSettings();
  render();
});

// Simple / Advanced switch
function setAdvanced(on) {
  ui.advanced = on;
  ui.second = false;
  if (!on) calc.moveCursorToEnd(); // Simple mode always types at the end
  saveSettings();
  render();
}
document.getElementById('mode-simple').addEventListener('click', () => setAdvanced(false));
document.getElementById('mode-advanced').addEventListener('click', () => setAdvanced(true));

// ---------- The display ----------

const previousLine = document.getElementById('previous');
const expressionLine = document.getElementById('expression');
const resultLine = document.getElementById('result');
let boundaryOffsets = [0]; // screen position of every gap between tokens, for the cursor and taps

// An answer as text: a fraction when S⇔D is on and one fits, otherwise a decimal
function answerText(value) {
  if (ui.fractions) {
    const fraction = toFraction(value);
    if (fraction) return formatFraction(fraction);
  }
  return formatResult(value);
}

// Long expressions get smaller text so more fits (same sizes as the Android app)
function expressionSize(text) {
  let rem = text.length <= 9 ? 3.5 : text.length <= 14 ? 2.75 : text.length <= 20 ? 2.25 : 1.9;
  if (ui.advanced) rem = Math.min(rem, 2.75);
  return rem + 'rem';
}

// Redraws everything from the calculator's state after every key press
function render() {
  document.body.classList.toggle('advanced', ui.advanced);
  document.getElementById('mode-simple').setAttribute('aria-pressed', String(!ui.advanced));
  document.getElementById('mode-advanced').setAttribute('aria-pressed', String(ui.advanced));
  document.getElementById('angle').textContent = calc.angleMode;
  document.querySelector('[data-key="undo"]').disabled = !calc.canUndo;
  document.querySelector('[data-key="redo"]').disabled = !calc.canRedo;
  drawScientific();

  // Work out where each gap between tokens lands on screen ("1234" shows as "1,234")
  const formatted = formatExpressionWithOffsets(calc.editor.text);
  let text = formatted.text;
  boundaryOffsets = [formatted.offsets[0]];
  let raw = 0;
  for (const token of calc.editor.tokens) { raw += token.length; boundaryOffsets.push(formatted.offsets[raw]); }
  // After "=", the big line shows the answer (as a fraction if S⇔D is on)
  if (calc.answer) { text = answerText(calc.answer); boundaryOffsets = [0, text.length]; }

  previousLine.textContent = calc.previousExpression ? formatExpression(calc.previousExpression) + ' =' : '';
  expressionLine.style.fontSize = expressionSize(text);
  expressionLine.replaceChildren(); // empty it, then add the text (and the cursor in Advanced mode)
  if (ui.advanced && text) {
    const at = boundaryOffsets[Math.min(calc.cursor, boundaryOffsets.length - 1)];
    const cursor = document.createElement('span');
    cursor.className = 'cursor';
    expressionLine.append(text.slice(0, at), cursor, text.slice(at));
  } else {
    expressionLine.append(text || '0');
  }

  // Bottom line: the error message in red, or the live answer while typing
  const preview = calc.error ? null : calc.preview();
  resultLine.textContent = calc.error ? ERRORS[calc.error] : preview ? answerText(preview) : '';
  resultLine.classList.toggle('error', Boolean(calc.error));

  // Keep the end of a long calculation in view (in Simple mode, where you always type at the end)
  if (!ui.advanced) expressionLine.scrollLeft = expressionLine.scrollWidth;
}

// Advanced mode: tap the calculation to move the cursor to the nearest gap
expressionLine.addEventListener('click', (event) => {
  if (!ui.advanced || calc.answer || !calc.editor.tokens.length) return;
  const tapped = characterAt(event.clientX, event.clientY);
  if (tapped === null) return;
  let nearest = 0; // which gap is closest to the tapped character position
  boundaryOffsets.forEach((offset, gap) => { if (Math.abs(offset - tapped) < Math.abs(boundaryOffsets[nearest] - tapped)) nearest = gap; });
  pressKey({ type: 'move', value: nearest });
});

// Which character position (0 = before the first) is under the finger
function characterAt(x, y) {
  // Safari and Chrome have caretRangeFromPoint; Firefox has caretPositionFromPoint
  let position = null;
  if (document.caretRangeFromPoint) {
    const range = document.caretRangeFromPoint(x, y);
    if (range) position = { node: range.startContainer, offset: range.startOffset };
  } else if (document.caretPositionFromPoint) {
    const caret = document.caretPositionFromPoint(x, y);
    if (caret) position = { node: caret.offsetNode, offset: caret.offset };
  }
  if (!position || !expressionLine.contains(position.node)) return null;
  let count = 0; // add up the text before the tapped text piece (the cursor span has none)
  for (const node of expressionLine.childNodes) {
    if (node === position.node) return count + position.offset;
    count += node.textContent.length;
  }
  return null;
}

// ---------- Keyboard on a computer ----------
const KEYBOARD = { '+': '+', '-': '−', '*': '×', '/': '÷', '.': '.', '%': '%', '(': 'open', ')': 'close',
  Enter: 'equals', '=': 'equals', Backspace: 'backspace', Escape: 'clear', Delete: 'clear',
  ArrowLeft: 'left', ArrowRight: 'right' };
// Advanced mode only: letters for the scientific keys (capital = the 2nd function), shown in each key's tooltip
const SCIENTIFIC_KEYBOARD = Object.fromEntries(Object.entries(SPOKEN)
  .filter(([label, [, shortcut]]) => shortcut && !'()'.includes(shortcut))
  .map(([label, [, shortcut]]) => [shortcut, label]));
// The scientific key (as [label, type, value]) with this label
function scientificKey(label) {
  for (const choices of SCIENTIFIC) for (const key of choices) if (key[0] === label) return key;
  return null;
}
document.addEventListener('keydown', (event) => {
  if (History.isOpen) { if (event.key === 'Escape') History.close(); return; } // typing in the search box
  if (event.ctrlKey || event.metaKey || event.altKey) {
    // Ctrl+Z to undo; Ctrl+Y or Ctrl+Shift+Z to redo
    const k = event.key.toLowerCase();
    if (k === 'z' || k === 'y') { event.preventDefault(); pressKey({ type: k === 'z' && !event.shiftKey ? 'undo' : 'redo' }); }
    return;
  }
  if (ui.advanced && SCIENTIFIC_KEYBOARD[event.key]) {
    event.preventDefault();
    ui.second = false; // the letter already says which function: lowercase normal, capital 2nd
    pressScientific(scientificKey(SCIENTIFIC_KEYBOARD[event.key]));
    return;
  }
  const name = event.key.length === 1 && event.key >= '0' && event.key <= '9' ? event.key : KEYBOARD[event.key];
  if (!name) return;
  event.preventDefault(); // stop "/" opening quick find, Enter re-clicking a button, etc.
  if ((name === 'left' || name === 'right') && !ui.advanced) return; // no cursor in Simple mode
  pressKey(keyFromName(name));
});

// Tapping a calculation in the history puts it back on the display to edit
History.onUse = (tokens) => {
  calc.load(tokens);
  saveDraft();
  render();
};

// ---------- Works offline, and the iPhone install tip ----------

// The service worker (sw.js) keeps a copy of every file, so the app opens with no internet.
// It only works on a real web address (https or localhost), not when opening the file directly.
if ('serviceWorker' in navigator && location.protocol !== 'file:') {
  navigator.serviceWorker.register('sw.js').catch(() => { /* offline copy not available; the page still works */ });
}

// On iPhone/iPad Safari, show once how to add it to the Home Screen.
// Not shown if it's already opened from the Home Screen (standalone).
(function installTip() {
  const tip = document.getElementById('install-tip');
  const isApple = /iPhone|iPad|iPod/.test(navigator.userAgent) ||
    (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1); // iPads say "Mac" but have touch
  const installed = navigator.standalone === true || matchMedia('(display-mode: standalone)').matches;
  let seen = false;
  try { seen = localStorage.getItem('acalc-install-tip') === 'seen'; } catch { /* show it */ }
  if (!isApple || installed || seen) return;
  tip.hidden = false;
  document.getElementById('install-tip-close').addEventListener('click', () => {
    tip.hidden = true;
    try { localStorage.setItem('acalc-install-tip', 'seen'); } catch { /* it may show again next time */ }
  });
})();

loadSettings();
loadDraft();
render(); // draw everything once at the start
