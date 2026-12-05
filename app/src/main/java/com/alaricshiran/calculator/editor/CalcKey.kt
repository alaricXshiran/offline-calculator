package com.alaricshiran.calculator.editor

// Every key and edit action. The screen sends one of these when something is tapped.
sealed interface CalcKey {
    // Number pad (Simple and Advanced mode)
    data class Digit(val digit: Char) : CalcKey          // 0–9
    data object Decimal : CalcKey                        // .
    data class Operator(val symbol: String) : CalcKey    // + − × ÷ ^ " mod " C (nCr) P (nPr)
    data object Percent : CalcKey                        // %
    data object Brackets : CalcKey                       // smart ( ) key
    data object Backspace : CalcKey                      // ⌫
    data object Clear : CalcKey                          // AC
    data object Equals : CalcKey                         // =

    // Scientific panel (Advanced mode)
    data object OpenBracket : CalcKey                    // (
    data object CloseBracket : CalcKey                   // )
    data class Function(val token: String) : CalcKey     // "sin(", "sin⁻¹(", "ln(", "e^(", "10^(", "abs(" …
    data class Prefix(val symbol: String) : CalcKey      // √ ∛ (written before a number)
    data class Constant(val symbol: String) : CalcKey    // π e Ans
    data class Postfix(val symbol: String) : CalcKey     // ² ³ ! ⁻¹ (written after a number)
    data object Comma : CalcKey                          // , between values: mean(2,4,6)

    // Editing (Advanced mode)
    data object Undo : CalcKey
    data object Redo : CalcKey
    data object CursorLeft : CalcKey
    data object CursorRight : CalcKey
    data class MoveCursor(val position: Int) : CalcKey   // tap on the display: gap between tokens
}
