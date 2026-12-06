// ACalculator web engine: a JavaScript copy of the Android app's engine
// (Tokenizer.kt, Parser.kt, Evaluator.kt, NumberFormatter.kt), so both apps give the same answers.
// Text goes in, an answer comes out: tokenize → parse → evaluate.
// Uses decimal.js (loaded before this file) for exact decimals, like BigDecimal in Kotlin.

// ---------- Numbers set up like the Kotlin code ----------

// MC in Kotlin: 34 significant digits, round half to even
const D = Decimal.clone({ precision: 34, rounding: Decimal.ROUND_HALF_EVEN, toExpPos: 9e15, toExpNeg: -9e15 });

const PI = new D('3.141592653589793238462643383279503');
const E = new D('2.718281828459045235360287471352662');
const MAX_LENGTH = 1000;      // longest expression accepted, in characters
const MAX_DEPTH = 100;        // deepest bracket nesting
const MAX_EXACT_POWER = 999999;
const MAX_EXPONENT = 9999;    // answers up to about 10^9999
const MAX_FACTORIAL = 1000;
const STATISTICS = new Set(['mean', 'sum', 'sx', 'σx']);

// Every way a calculation can fail (CalcError.kt), with the message the screen shows
const ERRORS = {
  DIVIDE_BY_ZERO: "Can't divide by 0",
  INVALID_INPUT: 'Invalid input',
  TOO_LARGE: 'Number too large',
  SYNTAX: 'Format error',
};

// Thrown inside the engine and caught in evaluate(), so the page never crashes
class CalcError extends Error {
  constructor(code) { super(code); this.code = code; }
}
const fail = (code) => { throw new CalcError(code); };

// ---------- Step 1: Tokenizer — text into small pieces ----------

const FUNCTIONS = ['sin', 'cos', 'tan', 'asin', 'acos', 'atan', 'sinh', 'cosh', 'tanh',
  'asinh', 'acosh', 'atanh', 'ln', 'log', 'sqrt', 'cbrt', 'abs', 'exp', 'mean', 'sum', 'sx', 'σx'];
const INVERTIBLE = new Set(['sin', 'cos', 'tan', 'sinh', 'cosh', 'tanh']);
const INVERSE = '⁻¹';
// Every word we understand, longest first, so "sinh" wins over "sin" and "exp" over "e"
const WORDS = [...FUNCTIONS, 'mod', 'Ans', 'ans', 'pi', 'e', 'C', 'P'].sort((a, b) => b.length - a.length);

const isDigitChar = (c) => c >= '0' && c <= '9';
const isLetter = (c) => /\p{L}/u.test(c);

function tokenize(text) {
  const tokens = [];
  let i = 0;
  while (i < text.length) {
    const c = text[i];
    if (/\s/.test(c)) i++;
    else if (c === '#') i = readStoredAnswer(text, i, tokens);
    else if (isDigitChar(c) || c === '.') i = readNumber(text, i, tokens);
    else if (c === '+') { tokens.push({ t: 'op', v: '+' }); i++; }
    else if (c === '-' || c === '−') { tokens.push({ t: 'op', v: '-' }); i++; }
    else if (c === '*' || c === '×' || c === '·') { tokens.push({ t: 'op', v: '*' }); i++; }
    else if (c === '/' || c === '÷') { tokens.push({ t: 'op', v: '/' }); i++; }
    else if (c === '^') { tokens.push({ t: 'op', v: '^' }); i++; }
    else if (c === '(') { tokens.push({ t: 'lparen' }); i++; }
    else if (c === ')') { tokens.push({ t: 'rparen' }); i++; }
    else if (c === ',') { tokens.push({ t: 'comma' }); i++; }
    else if (c === '!') { tokens.push({ t: 'postfix', v: 'FACTORIAL' }); i++; }
    else if (c === '%') { tokens.push({ t: 'postfix', v: 'PERCENT' }); i++; }
    else if (c === '²') { tokens.push({ t: 'postfix', v: 'SQUARE' }); i++; }
    else if (c === '³') { tokens.push({ t: 'postfix', v: 'CUBE' }); i++; }
    else if (text.startsWith(INVERSE, i)) { tokens.push({ t: 'postfix', v: 'RECIPROCAL' }); i += INVERSE.length; }
    else if (c === '√') { tokens.push({ t: 'sqrt' }); i++; }
    else if (c === '∛') { tokens.push({ t: 'cbrt' }); i++; }
    else if (c === 'π') { tokens.push({ t: 'const', v: 'pi' }); i++; }
    else if (isLetter(c)) i = readWord(text, i, tokens);
    else fail('SYNTAX'); // a character we don't understand
  }
  return tokens;
}

// Reads 12, 3.5, .5, 5. and scientific notation like 2E5 or 1.5E−3
function readNumber(text, start, tokens) {
  let i = start;
  while (i < text.length && (isDigitChar(text[i]) || text[i] === '.')) i++;
  let literal = text.substring(start, i);
  if (literal === '.' || literal.split('.').length > 2) fail('SYNTAX');
  if (text[i] === 'E') {
    let j = i + 1;
    let sign = '';
    if (j < text.length && '+-−'.includes(text[j])) { if (text[j] !== '+') sign = '-'; j++; }
    const digitsStart = j;
    while (j < text.length && isDigitChar(text[j])) j++;
    if (j === digitsStart) fail('SYNTAX'); // "2E" with no power after it
    literal += 'E' + sign + text.substring(digitsStart, j);
    i = j;
  }
  tokens.push({ t: 'num', v: parseDecimal(literal) });
  return i;
}

// A stored answer written as #<number>; — used after "=" so no precision is lost
function readStoredAnswer(text, start, tokens) {
  const end = text.indexOf(';', start);
  if (end < 0) fail('SYNTAX');
  tokens.push({ t: 'num', v: parseDecimal(text.substring(start + 1, end)) });
  return end + 1;
}

// Reads names like sin, ln, mod, e, Ans (and sin⁻¹ → asin)
function readWord(text, start, tokens) {
  const word = WORDS.find((w) => text.startsWith(w, start));
  if (!word) fail('SYNTAX');
  let i = start + word.length;
  let name = word;
  if (INVERTIBLE.has(name) && text.startsWith(INVERSE, i)) { name = 'a' + name; i += INVERSE.length; }
  if (name === 'e' || name === 'pi') tokens.push({ t: 'const', v: name });
  else if (name === 'Ans' || name === 'ans') tokens.push({ t: 'const', v: 'ans' });
  else if (name === 'mod' || name === 'C' || name === 'P') tokens.push({ t: 'op', v: name });
  else tokens.push({ t: 'func', v: name });
  return i;
}

function parseDecimal(literal) {
  // A leading "." is fine in Kotlin's BigDecimal (".5"); a trailing one too ("5.")
  const fixed = literal.replace(/^\./, '0.').replace(/\.(?=E|$)/, '');
  try { return new D(fixed); } catch { return fail('SYNTAX'); }
}

// ---------- Step 2: Parser — pieces into a tree (order of operations) ----------
// Lowest to highest: + −   then × ÷ mod (and 2π)   then nCr nPr   then −x   then x^y   then x! x%   then numbers/(…)

function parse(tokens) {
  let pos = 0;
  let depth = 0;
  const peek = () => tokens[pos];
  const isOp = (t, ...symbols) => t && t.t === 'op' && symbols.includes(t.v);
  // Tokens that can start a value, for implicit multiplication like 3(4+1)
  const startsValue = (t) => ['num', 'const', 'lparen', 'func', 'sqrt', 'cbrt'].includes(t.t);

  function additive() {
    let left = multiplicative();
    while (isOp(peek(), '+', '-')) { const op = tokens[pos++].v; left = { n: 'bin', op, left, right: multiplicative() }; }
    return left;
  }
  function multiplicative() {
    let left = combination();
    for (;;) {
      const t = peek();
      if (isOp(t, '*', '/', 'mod')) { pos++; left = { n: 'bin', op: t.v, left, right: combination() }; }
      else if (t && startsValue(t)) left = { n: 'bin', op: '*', left, right: combination() };
      else return left;
    }
  }
  function combination() {
    let left = unary();
    while (isOp(peek(), 'C', 'P')) { const op = tokens[pos++].v; left = { n: 'bin', op, left, right: unary() }; }
    return left;
  }
  function unary() {
    const t = peek();
    if (isOp(t, '-', '+')) { pos++; const operand = unary(); return t.v === '-' ? { n: 'neg', operand } : operand; }
    return power();
  }
  function power() {
    const base = postfix();
    if (isOp(peek(), '^')) { pos++; return { n: 'bin', op: '^', left: base, right: unary() }; } // right to left
    return base;
  }
  function postfix() {
    let node = primary();
    while (peek() && peek().t === 'postfix') node = { n: 'post', kind: tokens[pos++].v, operand: node };
    return node;
  }
  function primary() {
    const t = peek();
    if (!t) fail('SYNTAX'); // ended too early, e.g. "5+"
    pos++;
    switch (t.t) {
      case 'num': return { n: 'num', v: t.v };
      case 'const': return { n: 'const', v: t.v };
      case 'lparen': return group();
      case 'func':
        if (!peek() || peek().t !== 'lparen') fail('SYNTAX'); // "sin" needs "("
        pos++;
        return { n: 'call', name: t.v, args: argumentsList() };
      case 'sqrt': return { n: 'call', name: 'sqrt', args: [unary()] };
      case 'cbrt': return { n: 'call', name: 'cbrt', args: [unary()] };
      default: return fail('SYNTAX');
    }
  }
  // After "(": a missing ")" at the very end is closed automatically
  function group() {
    if (++depth > MAX_DEPTH) fail('SYNTAX');
    const inner = additive();
    closeGroup();
    depth--;
    return inner;
  }
  function argumentsList() {
    if (++depth > MAX_DEPTH) fail('SYNTAX');
    const args = [additive()];
    while (peek() && peek().t === 'comma') { pos++; args.push(additive()); }
    closeGroup();
    depth--;
    return args;
  }
  function closeGroup() {
    const t = peek();
    if (!t) return;                 // end of input: auto-close
    if (t.t === 'rparen') pos++;
    else fail('SYNTAX');            // e.g. a comma inside plain brackets
  }

  if (tokens.length === 0) fail('SYNTAX');
  const tree = additive();
  if (pos < tokens.length) fail('SYNTAX'); // leftovers, e.g. an extra ")"
  return tree;
}

// ---------- Step 3: Evaluator — work out the tree ----------

const DEG_TO_RAD = 0.017453292519943295; // same constants Java's Math.toRadians/toDegrees use
const RAD_TO_DEG = 57.29577951308232;

function makeEvaluator(angleMode, ans) {
  // Rough size of a number in digits, without overflowing
  const log10Abs = (x) => { const d = Math.abs(x.toNumber()); return isFinite(d) && d > 0 ? Math.log10(d) : x.e; };

  // Answers from Math.sin etc. keep only the ~15 digits a double really has
  function fromDouble(d) {
    if (Number.isNaN(d)) fail('INVALID_INPUT');
    if (!isFinite(d)) fail('TOO_LARGE');
    return new D(d.toPrecision(15));
  }
  const trig = (v) => (Math.abs(v) < 1e-15 ? new D(0) : fromDouble(v)); // sin(180°) shows as 0, not 1.2E−16
  const toRadians = (x) => (angleMode === 'DEG' ? x.mod(360).toNumber() * DEG_TO_RAD : x.toNumber());
  const fromAngle = (r) => fromDouble(angleMode === 'DEG' ? r * RAD_TO_DEG : r);

  // Stops answers with more than 10,000 digits; treats unimaginably tiny answers as 0
  function checkRange(x) {
    if (x.isZero()) return x;
    if (x.e > MAX_EXPONENT) fail('TOO_LARGE');
    if (x.e < -MAX_EXPONENT) return new D(0);
    return x;
  }

  function evaluate(node) {
    switch (node.n) {
      case 'num': return checkRange(node.v);
      case 'const': return checkRange(node.v === 'pi' ? PI : node.v === 'e' ? E : ans);
      case 'neg': return checkRange(evaluate(node.operand).neg());
      case 'bin': return checkRange(binary(node));
      case 'post': return checkRange(postfix(node.kind, evaluate(node.operand)));
      case 'call': return checkRange(call(node.name, node.args.map(evaluate)));
      default: return fail('SYNTAX');
    }
  }

  function binary(node) {
    // Phone-style percent: 50 + 10% means 50 + (10% of 50) = 55
    const right = node.right;
    if ((node.op === '+' || node.op === '-') && right.n === 'post' && right.kind === 'PERCENT') {
      const base = evaluate(node.left);
      const share = base.times(evaluate(right.operand)).div(100);
      return node.op === '+' ? base.plus(share) : base.minus(share);
    }
    const a = evaluate(node.left);
    const b = evaluate(right);
    switch (node.op) {
      case '+': return a.plus(b);
      case '-': return a.minus(b);
      case '*': return a.times(b);
      case '/': if (b.isZero()) fail('DIVIDE_BY_ZERO'); return a.div(b);
      case 'mod': return mod(a, b);
      case '^': return power(a, b);
      case 'C': case 'P': return combinations(node.op, a, b);
      default: return fail('SYNTAX');
    }
  }

  // The answer takes the sign of the divisor: −7 mod 3 = 2
  function mod(a, b) {
    if (b.isZero()) fail('DIVIDE_BY_ZERO');
    const r = a.mod(b); // decimal.js mod keeps the sign of a, like Kotlin's remainder
    return !r.isZero() && r.isNeg() !== b.isNeg() ? r.plus(b) : r;
  }

  function power(base, exponent) {
    const isInt = exponent.isInteger() && exponent.abs().lte(2147483647);
    const n = isInt ? exponent.toNumber() : null;
    if (n !== null && Math.abs(n) <= MAX_EXACT_POWER) {
      if (base.isZero()) {
        if (n < 0) fail('DIVIDE_BY_ZERO');
        return new D(n === 0 ? 1 : 0);
      }
      // Check the size BEFORE working it out, so 9^999999 can't freeze the page
      const digits = log10Abs(base) * n;
      if (digits > MAX_EXPONENT) fail('TOO_LARGE');
      if (digits < -MAX_EXPONENT) return new D(0);
      return n >= 0 ? base.pow(n) : new D(1).div(base.pow(-n));
    }
    // Fractional or enormous powers: normal (double) maths
    if (base.isNeg() && !exponent.isInteger()) fail('INVALID_INPUT'); // (−8)^0.5 has no real answer
    if (base.isZero() && exponent.isNeg()) fail('DIVIDE_BY_ZERO');
    return fromDouble(Math.pow(base.toNumber(), exponent.toNumber()));
  }

  function postfix(kind, x) {
    switch (kind) {
      case 'PERCENT': return x.div(100);
      case 'SQUARE': return power(x, new D(2));
      case 'CUBE': return power(x, new D(3));
      case 'RECIPROCAL': if (x.isZero()) fail('DIVIDE_BY_ZERO'); return new D(1).div(x);
      case 'FACTORIAL': return factorial(x);
      default: return fail('SYNTAX');
    }
  }

  // Exact whole-number maths with BigInt, then rounded to 34 digits
  const fromBigInt = (n) => new D(n.toString()).toSignificantDigits(34, Decimal.ROUND_HALF_EVEN);

  function factorial(x) {
    if (x.isNeg() || !x.isInteger()) fail('INVALID_INPUT'); // only 0, 1, 2, …
    if (x.gt(MAX_FACTORIAL)) fail('TOO_LARGE');
    let result = 1n;
    for (let i = 2n; i <= BigInt(x.toNumber()); i++) result *= i;
    return fromBigInt(result);
  }

  // nCr = ways to choose r of n; nPr = ways to arrange r of n
  function combinations(op, n, r) {
    if (!n.isInteger() || !r.isInteger() || n.isNeg() || r.isNeg() || r.gt(n)) fail('INVALID_INPUT');
    if (n.gt(MAX_FACTORIAL)) fail('TOO_LARGE');
    const total = BigInt(n.toNumber());
    const chosen = BigInt(r.toNumber());
    let result = 1n;
    if (op === 'P') {
      for (let i = total - chosen + 1n; i <= total; i++) result *= i;
    } else {
      const k = chosen < total - chosen ? chosen : total - chosen;
      for (let i = 1n; i <= k; i++) result = (result * (total - k + i)) / i; // divides exactly every step
    }
    return fromBigInt(result);
  }

  // mean, sum, sx (sample) and σx (population) standard deviation
  function statistics(name, values) {
    const sum = values.reduce((total, v) => total.plus(v), new D(0));
    if (name === 'sum') return sum;
    const mean = sum.div(values.length);
    if (name === 'mean') return mean;
    if (name === 'sx' && values.length < 2) fail('INVALID_INPUT');
    const squares = values.reduce((total, v) => { const d = v.minus(mean); return total.plus(d.times(d)); }, new D(0));
    const divisor = name === 'sx' ? values.length - 1 : values.length;
    return fromDouble(Math.sqrt(squares.div(divisor).toNumber()));
  }

  function call(name, args) {
    if (STATISTICS.has(name)) return statistics(name, args);
    if (args.length !== 1) fail('SYNTAX'); // e.g. sin(1,2)
    const x = args[0];
    const d = x.toNumber();
    switch (name) {
      case 'sqrt': if (x.isNeg()) fail('INVALID_INPUT'); return fromDouble(Math.sqrt(d));
      case 'cbrt': return fromDouble(Math.cbrt(d));
      case 'abs': return x.abs();
      case 'sin': return trig(Math.sin(toRadians(x)));
      case 'cos': return trig(Math.cos(toRadians(x)));
      case 'tan': {
        // tan(90°), tan(270°), … don't exist
        if (angleMode === 'DEG' && x.minus(90).mod(180).isZero()) fail('INVALID_INPUT');
        const t = Math.tan(toRadians(x));
        if (Math.abs(t) > 1e15) fail('INVALID_INPUT');
        return trig(t);
      }
      case 'asin': if (Math.abs(d) > 1) fail('INVALID_INPUT'); return fromAngle(Math.asin(d));
      case 'acos': if (Math.abs(d) > 1) fail('INVALID_INPUT'); return fromAngle(Math.acos(d));
      case 'atan': return fromAngle(Math.atan(d));
      case 'sinh': return fromDouble(Math.sinh(d));
      case 'cosh': return fromDouble(Math.cosh(d));
      case 'tanh': return fromDouble(Math.tanh(d));
      case 'asinh': return fromDouble(Math.sign(d) * Math.log(Math.abs(d) + Math.sqrt(d * d + 1)));
      case 'acosh': if (d < 1) fail('INVALID_INPUT'); return fromDouble(Math.log(d + Math.sqrt(d * d - 1)));
      case 'atanh': if (Math.abs(d) >= 1) fail('INVALID_INPUT'); return fromDouble(0.5 * Math.log((1 + d) / (1 - d)));
      case 'ln': if (x.lte(0)) fail('INVALID_INPUT'); return fromDouble(Math.log(d));
      case 'log': if (x.lte(0)) fail('INVALID_INPUT'); return fromDouble(Math.log10(d));
      case 'exp': return fromDouble(Math.exp(d));
      default: return fail('SYNTAX');
    }
  }

  return evaluate;
}

// The one function the rest of the page calls: text in, { value } or { error } out
function evaluateExpression(expression, angleMode = 'DEG', ans = new D(0)) {
  try {
    if (expression.length > MAX_LENGTH) fail('SYNTAX');
    const tree = parse(tokenize(expression));
    return { value: makeEvaluator(angleMode, ans)(tree) };
  } catch (e) {
    if (e instanceof CalcError) return { error: e.code };
    throw e; // a real bug: let it show in the console
  }
}

// ---------- NumberFormatter: numbers into screen text ----------

const DISPLAY_DIGITS = 12;
const MINUS = '−';

// "1234567" → "1,234,567"
function groupThousands(digits) {
  return digits.replace(/\B(?=(\d{3})+(?!\d))/g, ',');
}

// An answer rounded to 12 digits; very big or small numbers use E notation (1.5E15)
function formatResult(value) {
  if (value.isZero()) return '0';
  const rounded = value.toSignificantDigits(DISPLAY_DIGITS, Decimal.ROUND_HALF_UP);
  const exponent = rounded.e;
  let text;
  if (exponent >= DISPLAY_DIGITS || exponent < -6) {
    const mantissa = rounded.abs().toExponential().split('e')[0]; // "1.5e+15" → "1.5"
    text = mantissa + 'E' + (exponent < 0 ? MINUS + -exponent : exponent);
  } else {
    const [whole, fraction] = rounded.abs().toFixed().split('.');
    text = groupThousands(whole) + (fraction ? '.' + fraction : '');
  }
  return value.isNeg() ? MINUS + text : text;
}

// What the user typed, made readable: "1234.5×#84;" → "1,234.5×84"
function formatExpression(raw) {
  return formatExpressionWithOffsets(raw).text;
}

// The display text plus, for every position in the raw text, where it lands on screen.
// The cursor needs this, because "1234" shows as "1,234" (one character longer).
function formatExpressionWithOffsets(raw) {
  let out = '';
  const offsets = new Array(raw.length + 1).fill(0);
  let i = 0;
  while (i < raw.length) {
    const c = raw[i];
    if (c === '#') { // a stored answer from "=": show it rounded, like the answer line
      const end = raw.indexOf(';', i);
      const stop = end >= 0 ? end + 1 : raw.length;
      for (let k = i; k < stop; k++) offsets[k] = out.length;
      try { out += formatResult(new D(raw.substring(i + 1, end >= 0 ? end : raw.length))); } catch { out += '?'; }
      i = stop;
    } else if (isDigitChar(c) || c === '.') { // a typed number: add thousands separators, keep "2.50" as typed
      let j = i;
      while (j < raw.length && (isDigitChar(raw[j]) || raw[j] === '.')) j++;
      const dot = raw.indexOf('.', i);
      const intLength = (dot >= i && dot < j ? dot : j) - i;
      for (let k = i; k < j; k++) {
        const pos = k - i;
        if (pos > 0 && pos < intLength && (intLength - pos) % 3 === 0) out += ',';
        offsets[k] = out.length; // the gap before this character sits after any comma
        out += raw[k];
      }
      i = j;
    } else {
      offsets[i] = out.length;
      out += c === '-' ? MINUS : c === '*' ? '×' : c === '/' ? '÷' : c;
      i++;
    }
  }
  offsets[raw.length] = out.length;
  return { text: out, offsets };
}

// ---------- Fractions (Fractions.kt): the S⇔D key turns 0.5 into 1/2 ----------
// Uses continued fractions. Numbers that aren't simple fractions (π, √2) give null.

function toFraction(x) {
  if (x.isZero()) return { numerator: 0n, denominator: 1n };
  const target = x.abs();
  const tolerance = D.max(target, 1).times('1E-20');
  const bigOf = (d) => BigInt(d.toFixed(0));
  let h0 = 0n, h1 = 1n, k0 = 1n, k1 = 0n;
  let value = target;
  for (let step = 0; step < 80; step++) {
    const a = value.floor();                      // whole-number part
    const h2 = bigOf(a) * h1 + h0;
    const k2 = bigOf(a) * k1 + k0;
    if (k2 > 1000000000n) return null;            // denominator too big: not a "simple" fraction
    h0 = h1; h1 = h2; k0 = k1; k1 = k2;
    const approximation = new D(h1.toString()).div(k1.toString());
    if (approximation.minus(target).abs().lte(tolerance)) {
      return { numerator: x.isNeg() ? -h1 : h1, denominator: k1 };
    }
    const remainder = value.minus(a);
    if (remainder.isZero()) return null;
    value = new D(1).div(remainder);
  }
  return null;
}

// "7/2", "−1/3", or just "5" when the denominator is 1
function formatFraction(f) {
  const sign = f.numerator < 0n ? MINUS : '';
  const top = groupThousands((f.numerator < 0n ? -f.numerator : f.numerator).toString());
  return f.denominator === 1n ? sign + top : sign + top + '/' + groupThousands(f.denominator.toString());
}

// Lets Node.js load this file for testing; in the browser these are just global functions
if (typeof module !== 'undefined') {
  module.exports = { D, ERRORS, evaluateExpression, formatResult, formatExpression, formatExpressionWithOffsets, toFraction, formatFraction, WORDS, FUNCTIONS, INVERTIBLE, INVERSE };
}
