package com.alaricshiran.calculator.engine

import java.math.BigDecimal

// Operators written AFTER a number, like 5! or 50%
enum class PostfixKind { FACTORIAL, PERCENT, SQUARE, CUBE, RECIPROCAL }

// The small pieces the Tokenizer cuts an expression into
sealed interface Token {
    data class Num(val value: BigDecimal) : Token     // 12.5
    data class Op(val symbol: String) : Token         // + - * / ^ mod C P (ASCII form; C = nCr, P = nPr)
    data class Postfix(val kind: PostfixKind) : Token // ! % ² ³ ⁻¹
    data class Func(val name: String) : Token         // sin, ln, sqrt, …
    data class Const(val name: String) : Token        // pi, e, ans
    data object LParen : Token                        // (
    data object RParen : Token                        // )
    data object Sqrt : Token                          // √ written before a number
    data object Cbrt : Token                          // ∛ written before a number
    data object Comma : Token                         // , between values in mean(2,4,6)
}
