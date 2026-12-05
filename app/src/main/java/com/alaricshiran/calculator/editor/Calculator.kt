package com.alaricshiran.calculator.editor

import com.alaricshiran.calculator.engine.AngleMode
import com.alaricshiran.calculator.engine.CalcError
import com.alaricshiran.calculator.engine.CalcResult
import com.alaricshiran.calculator.engine.MathEngine
import com.alaricshiran.calculator.engine.Tokenizer
import java.math.BigDecimal

// A finished calculation, handed to the history after "="
data class CompletedCalculation(val tokens: List<String>, val result: BigDecimal)

// The "brain" behind the keypad: decides what each key press does.
// Plain Kotlin (no Android), so every rule here is covered by unit tests.
class Calculator(private val engine: MathEngine = MathEngine()) {

    val editor = ExpressionEditor()
    var angleMode = AngleMode.DEG

    // The last calculation, e.g. "12+7×3", shown small above the answer after "="
    var previousExpression: String = ""
        private set

    // Set when "=" (or paste) fails, e.g. "Can't divide by 0"; cleared by the next key press
    var error: CalcError? = null
        private set

    // True right after "=", while the screen shows the answer
    var isShowingAnswer = false
        private set

    val cursor: Int get() = editor.state.cursor
    val answer: BigDecimal? get() = if (isShowingAnswer) ans else null // for the S⇔D (fraction) key
    val canUndo: Boolean get() = editor.canUndo
    val canRedo: Boolean get() = editor.canRedo

    private var ans: BigDecimal = BigDecimal.ZERO
    private var completed: CompletedCalculation? = null

    fun press(key: CalcKey) {
        error = null
        when (key) {
            is CalcKey.Digit -> { startFreshIfShowingAnswer(); insertNumberPart(key.digit.toString()) }
            CalcKey.Decimal -> { startFreshIfShowingAnswer(); insertDecimal() }
            is CalcKey.Operator -> { continueFromAnswer(); insertOperator(key.symbol) }
            CalcKey.Percent -> { continueFromAnswer(); if (endsValue(editor.lastToken)) insert("%") }
            is CalcKey.Postfix -> { continueFromAnswer(); if (endsValue(editor.lastToken)) insert(key.symbol) }
            CalcKey.Brackets -> { startFreshIfShowingAnswer(); insertSmartBracket() }
            CalcKey.OpenBracket -> { startFreshIfShowingAnswer(); insert("(") }
            CalcKey.CloseBracket -> { continueFromAnswer(); if (openBrackets() > 0 && endsValue(editor.lastToken)) insert(")") }
            CalcKey.Comma -> { continueFromAnswer(); if (openBrackets() > 0 && endsValue(editor.lastToken)) insert(",") }
            is CalcKey.Function -> { startFreshIfShowingAnswer(); insertValueStart(key.token) }
            is CalcKey.Prefix -> { startFreshIfShowingAnswer(); insertValueStart(key.symbol) }
            is CalcKey.Constant -> { startFreshIfShowingAnswer(); insertValueStart(key.symbol) }
            CalcKey.Backspace -> { continueFromAnswer(); editor.backspace() }
            CalcKey.Clear -> { editor.clear(); previousExpression = ""; isShowingAnswer = false }
            CalcKey.Equals -> equals()
            CalcKey.Undo -> { editor.undo(); afterHistoryJump() }
            CalcKey.Redo -> { editor.redo(); afterHistoryJump() }
            CalcKey.CursorLeft -> { continueFromAnswer(); editor.moveCursor(cursor - 1) }
            CalcKey.CursorRight -> { continueFromAnswer(); editor.moveCursor(cursor + 1) }
            is CalcKey.MoveCursor -> { continueFromAnswer(); editor.moveCursor(key.position) }
        }
    }

    // Live answer while typing; null when there's nothing useful to show
    fun preview(): BigDecimal? {
        if (editor.isEmpty || isShowingAnswer) return null
        if (editor.tokens.all { isDigit(it) || it == "." || isStoredAnswer(it) }) return null // just a number
        return (engine.evaluate(editor.text, angleMode, ans) as? CalcResult.Value)?.number
    }

    // The finished calculation from the last "=", once (the history saves it)
    fun takeCompleted(): CompletedCalculation? = completed.also { completed = null }

    // Bring back an unfinished calculation saved when the app was closed
    fun restore(tokens: List<String>) {
        editor.restore(tokens)
        isShowingAnswer = tokens.size == 1 && isStoredAnswer(tokens[0])
    }

    // Load a calculation from the history so it can be edited (undo brings back what was there)
    fun load(tokens: List<String>) {
        editor.setTokens(tokens)
        previousExpression = ""
        isShowingAnswer = false
        error = null
    }

    // Simple mode always types at the end
    fun moveCursorToEnd() = editor.moveCursor(editor.tokens.size)

    // Paste text from another app. Accepted only if it's a valid calculation on its own.
    fun paste(text: String, decimalSeparator: Char, groupingSeparator: Char): Boolean {
        error = null
        val cleaned = cleanPasted(text, decimalSeparator, groupingSeparator)
        val valid = cleaned.isNotEmpty() && engine.evaluate(cleaned, angleMode, ans) is CalcResult.Value
        if (!valid) {
            error = CalcError.SYNTAX
            return false
        }
        startFreshIfShowingAnswer()
        splitIntoTokens(cleaned).forEach(::insert)
        return true
    }

    private fun equals() {
        val text = editor.text
        if (text.isEmpty() || isShowingAnswer) return
        when (val result = engine.evaluate(text, angleMode, ans)) {
            is CalcResult.Value -> {
                val finished = editor.tokens + List(openBrackets(editor.tokens)) { ")" } // close any open brackets
                previousExpression = finished.joinToString("")
                completed = CompletedCalculation(finished, result.number)
                ans = result.number
                // Keep the full-precision answer so 1 ÷ 3 = then × 3 gives exactly 1
                editor.setTokens(listOf("#${result.number};"))
                isShowingAnswer = true
            }
            is CalcResult.Error -> error = result.error
        }
    }

    // After "=", a digit starts a new calculation...
    private fun startFreshIfShowingAnswer() {
        if (!isShowingAnswer) return
        editor.clear()
        previousExpression = ""
        isShowingAnswer = false
    }

    // ...but an operator continues from the answer: "= 84", then "+ 6" → "84+6"
    private fun continueFromAnswer() {
        if (!isShowingAnswer) return
        previousExpression = ""
        isShowingAnswer = false
    }

    private fun afterHistoryJump() {
        previousExpression = ""
        isShowingAnswer = false
    }

    private fun insert(token: String) {
        if (editor.text.length + token.length > MathEngine.MAX_LENGTH) return // expression is long enough
        editor.insert(token)
    }

    // A digit or "." — never glued onto a stored answer or a token like "10^(" next to it
    private fun insertNumberPart(token: String) {
        if (isStoredAnswer(editor.lastToken)) insert("×") // "84" then 5 → "84×5", not "845"
        insert(token)
        separateFromNext()
    }

    // Functions, √, π, e, Ans: a value that starts here
    private fun insertValueStart(token: String) {
        val last = editor.lastToken
        // "2" then 10ˣ → "2×10^(" (otherwise it would read as 210)
        if (token[0] in '0'..'9' && (isDigit(last) || last == "." || isStoredAnswer(last))) insert("×")
        insert(token)
        if (token[0] in '0'..'9') separateFromNext()
    }

    // If the token after the cursor also starts with a number (like "10^(" or an answer), add × between
    private fun separateFromNext() {
        val next = editor.nextToken ?: return
        if (next.length > 1 && (next[0] in '0'..'9' || next[0] == '#')) {
            insert("×")
            editor.moveCursor(cursor - 1) // keep typing before the ×
        }
    }

    private fun insertDecimal() {
        val last = editor.lastToken
        when {
            isDigit(last) -> if (!currentNumberHasDecimal()) insert(".")
            isStoredAnswer(last) -> { insert("×"); insert("0"); insert(".") }
            last == null || last in BINARY_OPERATORS || opensGroup(last) -> { insert("0"); insert(".") }
            else -> Unit // after ")" or "." a decimal point makes no sense: ignore it
        }
    }

    private fun insertOperator(symbol: String) {
        val last = editor.lastToken
        when {
            // At the start, or right after "(", only a minus sign is allowed (a negative number)
            last == null || opensGroup(last) -> if (symbol == "−") insert(symbol)
            last in BINARY_OPERATORS -> {
                if (symbol == last) return
                if (symbol == "−" && last != "+" && last != "−") {
                    insert(symbol) // allow a negative number after × ÷ ^, like 5×−2
                } else {
                    // Swap the operator(s) at the end: "5+" then "×" → "5×"
                    while (editor.lastToken in BINARY_OPERATORS) editor.backspace()
                    val before = editor.lastToken
                    if (before != null && !opensGroup(before)) insert(symbol)
                    else if (symbol == "−") insert(symbol)
                }
            }
            else -> insert(symbol)
        }
    }

    // One key for both brackets: closes one if there's an open bracket to close, otherwise opens one
    private fun insertSmartBracket() {
        if (openBrackets() > 0 && endsValue(editor.lastToken)) insert(")") else insert("(")
    }

    // How many "(" before the cursor are still waiting for their ")"
    private fun openBrackets(tokens: List<String> = editor.tokens.take(cursor)): Int {
        val text = tokens.joinToString("")
        return text.count { it == '(' } - text.count { it == ')' }
    }

    private fun currentNumberHasDecimal(): Boolean {
        var i = cursor - 1
        while (i >= 0 && (isDigit(editor.tokens[i]) || editor.tokens[i] == ".")) {
            if (editor.tokens[i] == ".") return true
            i--
        }
        return false
    }

    companion object {
        private val BINARY_OPERATORS = setOf("+", "−", "×", "÷", "^", " mod ", "C", "P")
        private val POSTFIX = setOf("%", "!", "²", "³", "⁻¹")
        private val CONSTANTS = setOf("π", "e", "Ans")

        private fun isDigit(t: String?) = t != null && t.length == 1 && t[0] in '0'..'9'
        private fun isStoredAnswer(t: String?) = t != null && t.startsWith("#")
        private fun opensGroup(t: String?) = t != null && t.endsWith("(") // "(", "sin(", "10^(" …

        // Does this token finish a value, so an operator or ")" can come next?
        private fun endsValue(t: String?) = t != null &&
            (isDigit(t) || t == "." || t == ")" || isStoredAnswer(t) || t in POSTFIX || t in CONSTANTS)

        // Tidies pasted text: removes spaces and thousands separators, uses "." for decimals
        fun cleanPasted(text: String, decimalSeparator: Char, groupingSeparator: Char): String {
            var s = text.trim().removeSuffix("=").filterNot { it.isWhitespace() }
            if (groupingSeparator != decimalSeparator && !groupingSeparator.isWhitespace()) {
                // Remove a thousands separator only where it groups digits: "1,234" but not "mean(2,4)"
                val g = Regex.escape(groupingSeparator.toString())
                s = s.replace(Regex("(?<=\\d)$g(?=\\d{3}(\\D|$))"), "")
            }
            if (decimalSeparator == ',') s = s.replace(',', '.').replace(';', ',') // 1,5;2 → 1.5,2
            else if (decimalSeparator != '.') s = s.replace(decimalSeparator, '.')
            return s.map {
                when (it) {
                    '*' -> '×'
                    '/' -> '÷'
                    '-' -> '−'
                    else -> it
                }
            }.joinToString("")
        }

        // Cuts cleaned text into editor tokens: "12×sin(30)" → 1 2 × sin( 3 0 )
        fun splitIntoTokens(s: String): List<String> {
            val out = mutableListOf<String>()
            var i = 0
            while (i < s.length) {
                val c = s[i]
                when {
                    c == '#' -> { // a stored answer stays one token
                        val end = s.indexOf(';', i).let { if (it < 0) s.length - 1 else it }
                        out += s.substring(i, end + 1)
                        i = end + 1
                    }
                    s.startsWith(Tokenizer.INVERSE, i) -> { out += Tokenizer.INVERSE; i += Tokenizer.INVERSE.length }
                    c.isLetter() && c != 'π' -> {
                        val word = Tokenizer.WORDS.firstOrNull { s.startsWith(it, i) }
                        if (word == null) { out += c.toString(); i++; continue }
                        i += word.length
                        var token = when (word) {
                            "mod" -> " mod "
                            "pi" -> "π"
                            "ans" -> "Ans"
                            else -> word
                        }
                        if (word in Tokenizer.INVERTIBLE && s.startsWith(Tokenizer.INVERSE, i)) {
                            token += Tokenizer.INVERSE
                            i += Tokenizer.INVERSE.length
                        }
                        if (word in Tokenizer.FUNCTIONS && i < s.length && s[i] == '(') {
                            token += "("
                            i++
                        }
                        out += token
                    }
                    else -> { out += c.toString(); i++ }
                }
            }
            return out
        }
    }
}
