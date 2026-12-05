package com.alaricshiran.calculator.engine

// Every way a calculation can fail. The screen turns each one into a friendly message.
enum class CalcError {
    DIVIDE_BY_ZERO, // e.g. 8 ÷ 0
    INVALID_INPUT,  // e.g. √(−1), ln(0), tan(90°), 1.5!
    TOO_LARGE,      // the answer would have more than 10,000 digits
    SYNTAX,         // unfinished or badly formed, e.g. "5+" or "()"
}

// Thrown inside the engine and caught in MathEngine.evaluate(), so it never crashes the app
class CalcException(val error: CalcError) : Exception(error.name)
