package com.alaricshiran.calculator.engine

import java.math.BigDecimal

// Step 1 of 3: turns text like "2×sin(30)+√16" into tokens: 2 × sin ( 30 ) + √ 16
object Tokenizer {

    // Functions the user can call, e.g. "sin(" (names are lowercase)
    val FUNCTIONS = setOf(
        "sin", "cos", "tan", "asin", "acos", "atan",
        "sinh", "cosh", "tanh", "asinh", "acosh", "atanh",
        "ln", "log", "sqrt", "cbrt", "abs", "exp",
        "mean", "sum", "sx", "σx", // statistics: mean, sum, sample and population standard deviation
    )

    // These can be followed by ⁻¹ to mean their inverse: sin⁻¹ → asin
    val INVERTIBLE = setOf("sin", "cos", "tan", "sinh", "cosh", "tanh")

    const val INVERSE = "⁻¹" // superscript minus + superscript one

    // Every word we understand, longest first, so "sinh" wins over "sin" and "exp" over "e"
    val WORDS = (FUNCTIONS + setOf("mod", "Ans", "ans", "pi", "e", "C", "P")).sortedByDescending { it.length }

    fun tokenize(text: String): List<Token> {
        val tokens = mutableListOf<Token>()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                c.isWhitespace() -> i++
                c == '#' -> i = readStoredAnswer(text, i, tokens)
                c in '0'..'9' || c == '.' -> i = readNumber(text, i, tokens)
                c == '+' -> { tokens += Token.Op("+"); i++ }
                c == '-' || c == '−' -> { tokens += Token.Op("-"); i++ }
                c == '*' || c == '×' || c == '·' -> { tokens += Token.Op("*"); i++ }
                c == '/' || c == '÷' -> { tokens += Token.Op("/"); i++ }
                c == '^' -> { tokens += Token.Op("^"); i++ }
                c == '(' -> { tokens += Token.LParen; i++ }
                c == ')' -> { tokens += Token.RParen; i++ }
                c == ',' -> { tokens += Token.Comma; i++ }
                c == '!' -> { tokens += Token.Postfix(PostfixKind.FACTORIAL); i++ }
                c == '%' -> { tokens += Token.Postfix(PostfixKind.PERCENT); i++ }
                c == '²' -> { tokens += Token.Postfix(PostfixKind.SQUARE); i++ }
                c == '³' -> { tokens += Token.Postfix(PostfixKind.CUBE); i++ }
                text.startsWith(INVERSE, i) -> { tokens += Token.Postfix(PostfixKind.RECIPROCAL); i += INVERSE.length }
                c == '√' -> { tokens += Token.Sqrt; i++ }
                c == '∛' -> { tokens += Token.Cbrt; i++ }
                c == 'π' -> { tokens += Token.Const("pi"); i++ }
                c.isLetter() -> i = readWord(text, i, tokens)
                else -> throw CalcException(CalcError.SYNTAX) // a character we don't understand
            }
        }
        return tokens
    }

    // Reads 12, 3.5, .5, 5. and scientific notation like 2E5 or 1.5E−3
    private fun readNumber(text: String, start: Int, tokens: MutableList<Token>): Int {
        var i = start
        while (i < text.length && (text[i] in '0'..'9' || text[i] == '.')) i++
        var literal = text.substring(start, i)
        if (literal == "." || literal.count { it == '.' } > 1) throw CalcException(CalcError.SYNTAX)

        if (i < text.length && text[i] == 'E') {
            var j = i + 1
            var sign = ""
            if (j < text.length && text[j] in "+-−") {
                if (text[j] != '+') sign = "-"
                j++
            }
            val digitsStart = j
            while (j < text.length && text[j] in '0'..'9') j++
            if (j == digitsStart) throw CalcException(CalcError.SYNTAX) // "2E" with no power after it
            literal += "E" + sign + text.substring(digitsStart, j)
            i = j
        }
        tokens += Token.Num(parseDecimal(literal))
        return i
    }

    // Reads a stored answer written as #<number>; — used after "=" so no precision is lost
    private fun readStoredAnswer(text: String, start: Int, tokens: MutableList<Token>): Int {
        val end = text.indexOf(';', start)
        if (end < 0) throw CalcException(CalcError.SYNTAX)
        tokens += Token.Num(parseDecimal(text.substring(start + 1, end)))
        return end + 1
    }

    // Reads names like sin, ln, mod, e, Ans (and sin⁻¹ → asin)
    private fun readWord(text: String, start: Int, tokens: MutableList<Token>): Int {
        val word = WORDS.firstOrNull { text.startsWith(it, start) }
            ?: throw CalcException(CalcError.SYNTAX)
        var i = start + word.length
        var name = word
        if (name in INVERTIBLE && text.startsWith(INVERSE, i)) {
            name = "a$name"
            i += INVERSE.length
        }
        tokens += when (name) {
            "e" -> Token.Const("e")
            "pi" -> Token.Const("pi")
            "Ans", "ans" -> Token.Const("ans")
            "mod" -> Token.Op("mod")
            "C", "P" -> Token.Op(name) // 5C2 = combinations, 5P2 = permutations
            else -> Token.Func(name)
        }
        return i
    }

    private fun parseDecimal(literal: String): BigDecimal =
        try {
            BigDecimal(literal)
        } catch (e: NumberFormatException) {
            throw CalcException(CalcError.SYNTAX)
        }
}
