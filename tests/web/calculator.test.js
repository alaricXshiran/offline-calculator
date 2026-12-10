// What each key press does on the web keypad: a copy of CalculatorTest.kt, AdvancedCalculatorTest.kt
// and ExpressionEditorTest.kt (minus paste, which only the Android app has).
// Run: node --test "tests/web/*.test.js"
const test = require('node:test');
const assert = require('node:assert/strict');
const { loadApp } = require('./load');

const app = loadApp();
const Calculator = app('Calculator');
const ExpressionEditor = app('ExpressionEditor');
const formatExpression = app('formatExpression');
const formatResult = app('formatResult');

// Types keys from a string. ( or ) = the smart bracket key, C = AC, < = backspace
function type(calc, keys) {
  for (const c of keys) {
    if (c >= '0' && c <= '9') calc.press({ type: 'digit', value: c });
    else if (c === '.') calc.press({ type: 'decimal' });
    else if ('+−×÷^'.includes(c)) calc.press({ type: 'operator', value: c });
    else if (c === '%') calc.press({ type: 'percent' });
    else if (c === '(' || c === ')') calc.press({ type: 'brackets' });
    else if (c === '=') calc.press({ type: 'equals' });
    else if (c === 'C') calc.press({ type: 'clear' });
    else if (c === '<') calc.press({ type: 'backspace' });
    else throw new Error(`No key for '${c}'`);
  }
}
const screen = (calc) => formatExpression(calc.editor.text);
const previewText = (calc) => { const p = calc.preview(); return p ? formatResult(p) : ''; };
const fresh = (keys = '') => { const calc = new Calculator(); type(calc, keys); return calc; };

// ---------- Simple mode (CalculatorTest.kt) ----------

test('typing shows a live preview', () => {
  const calc = fresh('12+7×3');
  assert.equal(screen(calc), '12+7×3');
  assert.equal(previewText(calc), '33');
});

test('equals shows the answer and the calculation above', () => {
  const calc = fresh('12+7×3=');
  assert.equal(screen(calc), '33');
  assert.equal(calc.previousExpression, '12+7×3');
  assert.equal(previewText(calc), '');
});

test('after equals a digit starts fresh but an operator continues', () => {
  const calc = fresh('2+3=4');
  assert.equal(screen(calc), '4');
  type(calc, 'C2+3=+6');
  assert.equal(screen(calc), '5+6');
  assert.equal(previewText(calc), '11');
});

test('answers keep full precision', () => assert.equal(screen(fresh('1÷3=×3=')), '1'));
test('another operator replaces the last one', () => assert.equal(screen(fresh('5+×')), '5×'));
test('negative numbers after times', () => assert.equal(screen(fresh('5×−2=')), '−10'));

test('only minus is allowed at the start', () => {
  const calc = fresh('×+');
  assert.equal(screen(calc), '');
  type(calc, '−5');
  assert.equal(screen(calc), '−5');
});

test('decimal point rules', () => {
  const calc = fresh('.');
  assert.equal(screen(calc), '0.');
  type(calc, 'C1..5');
  assert.equal(screen(calc), '1.5');
  type(calc, '.');
  assert.equal(screen(calc), '1.5');
});

test('smart bracket key', () => {
  const calc = fresh('2(3+4)=');
  assert.equal(screen(calc), '14');
  assert.equal(calc.previousExpression, '2(3+4)');
});

test('missing bracket is closed on equals', () => {
  const calc = fresh('2×(3+4=');
  assert.equal(screen(calc), '14');
  assert.equal(calc.previousExpression, '2×(3+4)');
});

test('phone-style percent', () => assert.equal(screen(fresh('50+10%=')), '55'));

test('errors are shown and the expression is kept', () => {
  const calc = fresh('8÷0=');
  assert.equal(calc.error, 'DIVIDE_BY_ZERO');
  assert.equal(screen(calc), '8÷0');
  type(calc, '<2');
  assert.equal(calc.error, null);
  assert.equal(previewText(calc), '4');
});

test('backspace and clear', () => {
  const calc = fresh('123<');
  assert.equal(screen(calc), '12');
  type(calc, 'C');
  assert.equal(screen(calc), '');
});

test('a restored draft can be continued', () => {
  const calc = new Calculator();
  calc.restore(['1', '2', '+']);
  type(calc, '3=');
  assert.equal(screen(calc), '15');
});

test('very long input is capped', () => {
  const calc = new Calculator();
  for (let i = 0; i < 1200; i++) calc.press({ type: 'digit', value: '9' });
  assert.equal(calc.editor.text.length, 1000);
});

// ---------- Advanced mode (AdvancedCalculatorTest.kt) ----------

test('functions and constants', () => {
  const calc = new Calculator();
  calc.press({ type: 'function', value: 'sin(' });
  type(calc, '30');
  assert.equal(screen(calc), 'sin(30');
  assert.equal(previewText(calc), '0.5');
  type(calc, '=');
  assert.equal(screen(calc), '0.5');
  assert.equal(calc.previousExpression, 'sin(30)');
});

test('2nd function: inverse sine', () => {
  const calc = new Calculator();
  calc.press({ type: 'function', value: 'sin⁻¹(' });
  type(calc, '0.5=');
  assert.equal(screen(calc), '30');
});

test('radians mode', () => {
  const calc = new Calculator();
  calc.angleMode = 'RAD';
  calc.press({ type: 'function', value: 'cos(' });
  calc.press({ type: 'constant', value: 'π' });
  type(calc, '=');
  assert.equal(screen(calc), '−1');
});

test('powers, roots and postfix keys', () => {
  const calc = fresh('2^10=');
  assert.equal(screen(calc), '1,024');
  calc.press({ type: 'prefix', value: '√' });
  type(calc, '16=');
  assert.equal(screen(calc), '4');
  type(calc, '5=');
  calc.press({ type: 'postfix', value: '²' });
  type(calc, '=');
  assert.equal(screen(calc), '25');
  type(calc, 'C5');
  calc.press({ type: 'postfix', value: '!' });
  type(calc, '=');
  assert.equal(screen(calc), '120');
});

test('postfix needs a number before it', () => {
  const calc = new Calculator();
  calc.press({ type: 'postfix', value: '!' });
  assert.equal(screen(calc), '');
});

test('explicit brackets', () => {
  const calc = new Calculator();
  calc.press({ type: 'close' }); // nothing to close: ignored
  calc.press({ type: 'open' });
  type(calc, '2+3');
  calc.press({ type: 'close' });
  type(calc, '×2=');
  assert.equal(screen(calc), '10');
});

test('mod operator', () => {
  const calc = fresh('17');
  calc.press({ type: 'operator', value: ' mod ' });
  type(calc, '5=');
  assert.equal(screen(calc), '2');
});

test('implicit multiplication with constants and 10ˣ', () => {
  const calc = fresh('2');
  calc.press({ type: 'constant', value: 'π' });
  assert.equal(previewText(calc), '6.28318530718');
  type(calc, 'C3');
  calc.press({ type: 'function', value: '10^(' });
  type(calc, '2');
  assert.equal(screen(calc), '3×10^(2');
  assert.equal(previewText(calc), '300');
});

test('edit in the middle with the cursor', () => {
  const calc = fresh('2×3');
  calc.press({ type: 'left' });
  calc.press({ type: 'left' });
  type(calc, '0');
  assert.equal(screen(calc), '20×3');
  assert.equal(previewText(calc), '60');
  calc.press({ type: 'move', value: 0 });
  type(calc, '−');
  assert.equal(screen(calc), '−20×3');
});

test('undo and redo', () => {
  const calc = fresh('12+3');
  calc.press({ type: 'undo' });
  assert.equal(screen(calc), '12+');
  calc.press({ type: 'redo' });
  assert.equal(screen(calc), '12+3');
  type(calc, '=');
  calc.press({ type: 'undo' });
  assert.equal(screen(calc), '12+3');
});

test('a loaded answer is not glued to new digits', () => {
  const calc = new Calculator();
  calc.load(['#84;']);
  type(calc, '5');
  assert.equal(screen(calc), '84×5');
});

test('a restored answer behaves like an answer', () => {
  const calc = new Calculator();
  calc.restore(['#84;']);
  type(calc, '5');
  assert.equal(screen(calc), '5');
});

test('a damaged restored answer is ignored, not half-loaded', () => {
  const calc = new Calculator();
  assert.throws(() => calc.restore(['#oops;']));
  assert.equal(calc.isShowingAnswer, false);
  assert.equal(calc.editor.text, '');
});

test('equals hands the calculation to the history once', () => {
  const calc = new Calculator();
  calc.press({ type: 'open' });
  type(calc, '2+3=');
  const done = calc.takeCompleted();
  assert.deepEqual([...done.tokens], ['(', '2', '+', '3', ')']);
  assert.equal(done.result.toString(), '5');
  assert.equal(calc.takeCompleted(), null);
});

// ---------- ExpressionEditor (ExpressionEditorTest.kt) ----------

test('editor: insert and delete in the middle', () => {
  const editor = new ExpressionEditor();
  ['2', '×', '3'].forEach((t) => editor.insert(t));
  editor.moveCursor(1);
  editor.insert('0');
  assert.equal(editor.text, '20×3');
  editor.backspace();
  assert.equal(editor.text, '2×3');
});

test('editor: undo and redo', () => {
  const editor = new ExpressionEditor();
  editor.insert('5');
  editor.insert('+');
  editor.undo();
  assert.equal(editor.text, '5');
  editor.redo();
  assert.equal(editor.text, '5+');
});

test('editor: a new edit clears redo', () => {
  const editor = new ExpressionEditor();
  editor.insert('1');
  editor.undo();
  editor.insert('2');
  editor.redo();
  assert.equal(editor.text, '2');
});
