package com.alaricshiran.calculator.engine

import java.math.BigDecimal

// Degrees or radians for sin, cos, tan
enum class AngleMode { DEG, RAD }

// Either an answer or a reason it failed — never an exception
sealed interface CalcResult {
    data class Value(val number: BigDecimal) : CalcResult
    data class Error(val error: CalcError) : CalcResult
}

// The one function the rest of the app calls: text in, answer out.
// Plain Kotlin with no Android code, so it can be unit tested on any computer.
class MathEngine {

    fun evaluate(
        expression: String,
        angleMode: AngleMode = AngleMode.DEG,
        ans: BigDecimal = BigDecimal.ZERO,
    ): CalcResult =
        try {
            if (expression.length > MAX_LENGTH) throw CalcException(CalcError.SYNTAX)
            val tokens = Tokenizer.tokenize(expression)   // step 1: text → tokens
            val tree = Parser(tokens).parse()             // step 2: tokens → tree
            CalcResult.Value(Evaluator(angleMode, ans).evaluate(tree)) // step 3: tree → answer
        } catch (e: CalcException) {
            CalcResult.Error(e.error)
        } catch (e: ArithmeticException) {
            CalcResult.Error(CalcError.TOO_LARGE) // safety net for BigDecimal's own limits
        }

    companion object {
        const val MAX_LENGTH = 1000 // longest expression we accept, in characters
    }
}
