// The "brain" behind the keypad: what each key press does.
// A JavaScript copy of the Android app's Calculator.kt and ExpressionEditor.kt.

// ---------- ExpressionEditor: the tokens being typed, a cursor, and undo/redo ----------

class ExpressionEditor {
  constructor() {
    this.state = { tokens: [], cursor: 0 }; // cursor sits just BEFORE tokens[cursor]
    this.undoStack = [];
    this.redoStack = [];
  }
  get tokens() { return this.state.tokens; }
  get text() { return this.state.tokens.join(''); }
  get lastToken() { return this.state.tokens[this.state.cursor - 1]; } // token left of the cursor
  get nextToken() { return this.state.tokens[this.state.cursor]; }     // token right of the cursor
  get isEmpty() { return this.state.tokens.length === 0; }
  get canUndo() { return this.undoStack.length > 0; }
  get canRedo() { return this.redoStack.length > 0; }

  // Insert a token at the cursor (one key press = one token, so "sin(" deletes in one go)
  insert(token) {
    this.change(() => {
      const tokens = [...this.state.tokens];
      tokens.splice(this.state.cursor, 0, token);
      return { tokens, cursor: this.state.cursor + 1 };
    });
  }

  // Delete the token just before the cursor
  backspace() {
    if (this.state.cursor === 0) return;
    this.change(() => {
      const tokens = [...this.state.tokens];
      tokens.splice(this.state.cursor - 1, 1);
      return { tokens, cursor: this.state.cursor - 1 };
    });
  }

  // Replace everything (AC and "="), as one undoable step
  setTokens(newTokens) {
    if (JSON.stringify(newTokens) === JSON.stringify(this.state.tokens)) return; // nothing changed
    this.change(() => ({ tokens: [...newTokens], cursor: newTokens.length }));
  }
  clear() { this.setTokens([]); }

  // Load a saved expression when the page reopens; not an edit, so no undo step
  restore(saved) {
    this.state = { tokens: [...saved], cursor: saved.length };
    this.undoStack = [];
    this.redoStack = [];
  }

  // Moving the cursor isn't an edit, so it isn't undoable
  moveCursor(to) {
    this.state = { ...this.state, cursor: Math.max(0, Math.min(to, this.state.tokens.length)) };
  }

  undo() {
    if (!this.undoStack.length) return;
    this.redoStack.push(this.state);
    this.state = this.undoStack.pop();
  }
  redo() {
    if (!this.redoStack.length) return;
    this.undoStack.push(this.state);
    this.state = this.redoStack.pop();
  }

  // Every edit goes through here so it can be undone (up to 100 steps)
  change(edit) {
    this.undoStack.push(this.state);
    if (this.undoStack.length > 100) this.undoStack.shift();
    this.redoStack = [];
    this.state = edit();
  }
}

// ---------- Calculator: the keypad rules ----------

const BINARY_OPERATORS = new Set(['+', '−', '×', '÷', '^', ' mod ', 'C', 'P']);
const POSTFIX_KEYS = new Set(['%', '!', '²', '³', '⁻¹']);
const CONSTANT_KEYS = new Set(['π', 'e', 'Ans']);

const isDigitToken = (t) => t !== undefined && t.length === 1 && t >= '0' && t <= '9';
const isStoredAnswer = (t) => t !== undefined && t.startsWith('#');
const opensGroup = (t) => t !== undefined && t.endsWith('(');          // "(", "sin(", "10^(" …
// Does this token finish a value, so an operator or ")" can come next?
const endsValue = (t) => t !== undefined &&
  (isDigitToken(t) || t === '.' || t === ')' || isStoredAnswer(t) || POSTFIX_KEYS.has(t) || CONSTANT_KEYS.has(t));

// The answer as exact text, e.g. "0.3333…" or "1.5E+300" for huge numbers (keeps it short)
const storedAnswerText = (v) => (Math.abs(v.e) > 30 ? v.toExponential().replace('e', 'E') : v.toFixed());

class Calculator {
  constructor() {
    this.editor = new ExpressionEditor();
    this.angleMode = 'DEG';
    this.previousExpression = ''; // shown small above, after "="
    this.error = null;            // e.g. 'DIVIDE_BY_ZERO'; cleared by the next key press
    this.isShowingAnswer = false; // true right after "="
    this.ans = new D(0);          // the last answer, for the Ans key
    this.completed = null;        // the last finished calculation, for the history
  }
  get cursor() { return this.editor.state.cursor; }
  get answer() { return this.isShowingAnswer ? this.ans : null; } // for the S⇔D key and the big answer line
  get canUndo() { return this.editor.canUndo; }
  get canRedo() { return this.editor.canRedo; }

  // The finished calculation from the last "=", once (the history saves it)
  takeCompleted() { const done = this.completed; this.completed = null; return done; }

  // Bring back an unfinished calculation saved when the page was closed
  // Throws (and changes nothing) if the saved text is damaged.
  restore(tokens) {
    const showingAnswer = tokens.length === 1 && isStoredAnswer(tokens[0]);
    const ans = showingAnswer ? new D(tokens[0].slice(1, -1)) : this.ans; // "#84;" → 84; throws if damaged
    this.editor.restore(tokens);
    this.isShowingAnswer = showingAnswer;
    this.ans = ans;
  }

  // Load a calculation from the history so it can be edited (undo brings back what was there)
  load(tokens) {
    this.editor.setTokens(tokens);
    this.previousExpression = '';
    this.isShowingAnswer = false;
    this.error = null;
  }

  // Simple mode always types at the end
  moveCursorToEnd() { this.editor.moveCursor(this.editor.tokens.length); }

  // key is an object like { type: 'digit', value: '7' } — see app.js
  press(key) {
    this.error = null;
    const last = () => this.editor.lastToken;
    switch (key.type) {
      case 'digit': this.startFreshIfShowingAnswer(); this.insertNumberPart(key.value); break;
      case 'decimal': this.startFreshIfShowingAnswer(); this.insertDecimal(); break;
      case 'operator': this.continueFromAnswer(); this.insertOperator(key.value); break;
      case 'percent': this.continueFromAnswer(); if (endsValue(last())) this.insert('%'); break;
      case 'postfix': this.continueFromAnswer(); if (endsValue(last())) this.insert(key.value); break;
      case 'brackets': this.startFreshIfShowingAnswer(); this.insertSmartBracket(); break;
      case 'open': this.startFreshIfShowingAnswer(); this.insert('('); break;
      case 'close': this.continueFromAnswer(); if (this.openBrackets() > 0 && endsValue(last())) this.insert(')'); break;
      case 'comma': this.continueFromAnswer(); if (this.openBrackets() > 0 && endsValue(last())) this.insert(','); break;
      case 'function': case 'prefix': case 'constant': this.startFreshIfShowingAnswer(); this.insertValueStart(key.value); break;
      case 'backspace': this.continueFromAnswer(); this.editor.backspace(); break;
      case 'clear': this.editor.clear(); this.previousExpression = ''; this.isShowingAnswer = false; break;
      case 'equals': this.equals(); break;
      case 'undo': this.editor.undo(); this.afterHistoryJump(); break;
      case 'redo': this.editor.redo(); this.afterHistoryJump(); break;
      case 'left': this.continueFromAnswer(); this.editor.moveCursor(this.cursor - 1); break;
      case 'right': this.continueFromAnswer(); this.editor.moveCursor(this.cursor + 1); break;
      case 'move': this.continueFromAnswer(); this.editor.moveCursor(key.value); break; // tap on the display
      default: break;
    }
  }

  // Live answer while typing; null when there's nothing useful to show
  preview() {
    const ed = this.editor;
    if (ed.isEmpty || this.isShowingAnswer) return null;
    if (ed.tokens.every((t) => isDigitToken(t) || t === '.' || isStoredAnswer(t))) return null; // just a number
    const result = evaluateExpression(ed.text, this.angleMode, this.ans);
    return result.value ?? null;
  }

  equals() {
    const text = this.editor.text;
    if (!text || this.isShowingAnswer) return;
    const result = evaluateExpression(text, this.angleMode, this.ans);
    if (result.error) { this.error = result.error; return; }
    // Close any open brackets so the history shows a complete calculation
    const finished = [...this.editor.tokens, ...Array(Math.max(0, this.openBrackets(this.editor.tokens))).fill(')')];
    this.previousExpression = finished.join('');
    this.completed = { tokens: finished, result: result.value };
    this.ans = result.value;
    // Keep the full-precision answer so 1 ÷ 3 = then × 3 gives exactly 1
    this.editor.setTokens(['#' + storedAnswerText(result.value) + ';']);
    this.isShowingAnswer = true;
  }

  // After "=", a digit starts a new calculation…
  startFreshIfShowingAnswer() {
    if (!this.isShowingAnswer) return;
    this.editor.clear();
    this.previousExpression = '';
    this.isShowingAnswer = false;
  }
  // …but an operator continues from the answer: "= 84", then "+ 6" → "84+6"
  continueFromAnswer() {
    if (!this.isShowingAnswer) return;
    this.previousExpression = '';
    this.isShowingAnswer = false;
  }
  afterHistoryJump() { this.previousExpression = ''; this.isShowingAnswer = false; }

  insert(token) {
    if (this.editor.text.length + token.length > MAX_LENGTH) return; // long enough already
    this.editor.insert(token);
  }

  // A digit — never glued onto a stored answer ("84" then 5 → "84×5", not "845")
  insertNumberPart(token) {
    if (isStoredAnswer(this.editor.lastToken)) this.insert('×');
    this.insert(token);
    this.separateFromNext();
  }

  // Functions, √, π, e, Ans: a value that starts here ("2" then 10ˣ → "2×10^(")
  insertValueStart(token) {
    const last = this.editor.lastToken;
    const startsWithDigit = token[0] >= '0' && token[0] <= '9';
    if (startsWithDigit && (isDigitToken(last) || last === '.' || isStoredAnswer(last))) this.insert('×');
    this.insert(token);
    if (startsWithDigit) this.separateFromNext();
  }

  // If the token after the cursor also starts with a number, put × between them
  separateFromNext() {
    const next = this.editor.nextToken;
    if (next && next.length > 1 && ((next[0] >= '0' && next[0] <= '9') || next[0] === '#')) {
      this.insert('×');
      this.editor.moveCursor(this.cursor - 1);
    }
  }

  insertDecimal() {
    const last = this.editor.lastToken;
    if (isDigitToken(last)) { if (!this.currentNumberHasDecimal()) this.insert('.'); }
    else if (isStoredAnswer(last)) { this.insert('×'); this.insert('0'); this.insert('.'); }
    else if (last === undefined || BINARY_OPERATORS.has(last) || opensGroup(last)) { this.insert('0'); this.insert('.'); }
    // after ")" or "." a decimal point makes no sense: ignore it
  }

  insertOperator(symbol) {
    const last = this.editor.lastToken;
    if (last === undefined || opensGroup(last)) {
      if (symbol === '−') this.insert(symbol); // only a minus at the start (a negative number)
    } else if (BINARY_OPERATORS.has(last)) {
      if (symbol === last) return;
      if (symbol === '−' && last !== '+' && last !== '−') {
        this.insert(symbol); // a negative number after × ÷ ^, like 5×−2
      } else {
        // Swap the operator(s) at the end: "5+" then "×" → "5×"
        while (BINARY_OPERATORS.has(this.editor.lastToken)) this.editor.backspace();
        const before = this.editor.lastToken;
        if (before !== undefined && !opensGroup(before)) this.insert(symbol);
        else if (symbol === '−') this.insert(symbol);
      }
    } else {
      this.insert(symbol);
    }
  }

  // One key for both brackets: closes one if it can, otherwise opens one
  insertSmartBracket() {
    if (this.openBrackets() > 0 && endsValue(this.editor.lastToken)) this.insert(')');
    else this.insert('(');
  }

  // How many "(" before the cursor are still waiting for their ")"
  openBrackets(tokens = this.editor.tokens.slice(0, this.cursor)) {
    const text = tokens.join('');
    return (text.match(/\(/g) || []).length - (text.match(/\)/g) || []).length;
  }

  currentNumberHasDecimal() {
    for (let i = this.cursor - 1; i >= 0 && (isDigitToken(this.editor.tokens[i]) || this.editor.tokens[i] === '.'); i--) {
      if (this.editor.tokens[i] === '.') return true;
    }
    return false;
  }
}

// Lets Node.js load this file for testing
if (typeof module !== 'undefined') module.exports = { Calculator };
