// Checks that the web engine gives the same answers as the Android app.
// The cases are read straight out of the Kotlin unit tests, so adding a case there tests both apps.
// Run: node --test tests/web
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { loadApp } = require('./load');

const app = loadApp();
const D = app('D');
const evaluateExpression = app('evaluateExpression');
const formatResult = app('formatResult');
const formatExpression = app('formatExpression');
const toFraction = app('toFraction');
const formatFraction = app('formatFraction');

const KOTLIN_TESTS = path.join(__dirname, '..', '..', 'app', 'src', 'test', 'java', 'com', 'alaricshiran', 'calculator', 'engine');
const read = (file) => fs.readFileSync(path.join(KOTLIN_TESTS, file), 'utf8');

// Same as calc() in the Kotlin tests: the answer as the screen shows it, or the error's name
function calc(expression, mode = 'DEG') {
  const r = evaluateExpression(expression, mode);
  return r.error ?? formatResult(r.value);
}
function fraction(expression) {
  const f = toFraction(evaluateExpression(expression).value);
  return f ? formatFraction(f) : 'none';
}

// Every assertEquals("expected", helper("input"...)) line in a Kotlin file
function cases(source, helper, extra = '') {
  const pattern = new RegExp(`assertEquals\\("([^"]*)", ${helper}\\("([^"]*)"${extra}\\)\\)`, 'g');
  return [...source.matchAll(pattern)];
}

for (const file of ['MathEngineTest.kt', 'ExamFeaturesTest.kt']) {
  test(`calc() cases from ${file}`, () => {
    const found = cases(read(file), 'calc', '(?:, AngleMode\\.(RAD|DEG))?');
    assert.ok(found.length > 10, `expected to find calc() cases in ${file}: has the Kotlin test format changed?`);
    for (const [, expected, input, mode] of found) {
      assert.equal(calc(input, mode || 'DEG'), expected, `calc("${input}")`);
    }
  });
}

test('fraction() cases from ExamFeaturesTest.kt', () => {
  const found = cases(read('ExamFeaturesTest.kt'), 'fraction');
  assert.ok(found.length > 3);
  for (const [, expected, input] of found) assert.equal(fraction(input), expected, `fraction("${input}")`);
});

test('result() cases from NumberFormatterTest.kt (US format only)', () => {
  const found = cases(read('NumberFormatterTest.kt'), 'result');
  assert.ok(found.length > 3);
  for (const [, expected, input] of found) assert.equal(formatResult(new D(input)), expected, `result("${input}")`);
});

test('formatExpression() cases from NumberFormatterTest.kt (US format only)', () => {
  const found = cases(read('NumberFormatterTest.kt'), 'NumberFormatter\\.formatExpression', ', us');
  assert.ok(found.length > 3);
  for (const [, expected, input] of found) assert.equal(formatExpression(input), expected, `formatExpression("${input}")`);
});
