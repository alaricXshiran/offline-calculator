package com.alaricshiran.calculator.editor

import com.alaricshiran.calculator.engine.AngleMode
import com.alaricshiran.calculator.engine.CalcError
import com.alaricshiran.calculator.engine.NumberFormatter
import org.junit.Assert.assertEquals
import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.util.Locale
import org.junit.Test

// Checks Advanced mode: scientific keys, cursor editing, undo/redo, paste and history events
class AdvancedCalculatorTest {

    private val us = DecimalFormatSymbols.getInstance(Locale.US)
    private val Calculator.screen get() = NumberFormatter.formatExpression(editor.text, us)
    private val Calculator.previewText get() = preview()?.let { NumberFormatter.formatResult(it, us) } ?: ""

    // Presses digits/operators from a string, like the Simple-mode tests
    private fun Calculator.digits(keys: String) = keys.forEach { c ->
        press(
            when (c) {
                in '0'..'9' -> CalcKey.Digit(c)
                '.' -> CalcKey.Decimal
                '=' -> CalcKey.Equals
                else -> CalcKey.Operator(c.toString())
            }
        )
    }

    @Test
    fun functionsAndConstants() {
        val calc = Calculator()
        calc.press(CalcKey.Function("sin("))
        calc.digits("30")
        assertEquals("sin(30", calc.screen)
        assertEquals("0.5", calc.previewText) // the missing ")" is closed for you
        calc.digits("=")
        assertEquals("0.5", calc.screen)
        assertEquals("sin(30)", calc.previousExpression)
    }

    @Test
    fun secondFunctionInverseSine() {
        val calc = Calculator()
        calc.press(CalcKey.Function("sin⁻¹("))
        calc.digits("0.5=")
        assertEquals("30", calc.screen)
    }

    @Test
    fun radiansMode() {
        val calc = Calculator()
        calc.angleMode = AngleMode.RAD
        calc.press(CalcKey.Function("cos("))
        calc.press(CalcKey.Constant("π"))
        calc.digits("=")
        assertEquals("−1", calc.screen)
    }

    @Test
    fun powersRootsAndPostfix() {
        val calc = Calculator()
        calc.digits("2^10=")
        assertEquals("1,024", calc.screen)

        calc.press(CalcKey.Prefix("√"))
        calc.digits("16=")
        assertEquals("4", calc.screen)

        calc.digits("5=")
        calc.press(CalcKey.Postfix("²")) // continues from the answer: 5²
        calc.digits("=")
        assertEquals("25", calc.screen)

        calc.press(CalcKey.Clear)
        calc.digits("5")
        calc.press(CalcKey.Postfix("!"))
        calc.digits("=")
        assertEquals("120", calc.screen)
    }

    @Test
    fun postfixNeedsANumberBeforeIt() {
        val calc = Calculator()
        calc.press(CalcKey.Postfix("!"))
        assertEquals("", calc.screen)
    }

    @Test
    fun explicitBrackets() {
        val calc = Calculator()
        calc.press(CalcKey.CloseBracket) // nothing to close: ignored
        calc.press(CalcKey.OpenBracket)
        calc.digits("2+3")
        calc.press(CalcKey.CloseBracket)
        calc.digits("×2=")
        assertEquals("10", calc.screen)
    }

    @Test
    fun modOperator() {
        val calc = Calculator()
        calc.digits("17")
        calc.press(CalcKey.Operator(" mod "))
        calc.digits("5=")
        assertEquals("2", calc.screen)
    }

    @Test
    fun implicitMultiplicationWithConstantsAndTenToThePower() {
        val calc = Calculator()
        calc.digits("2")
        calc.press(CalcKey.Constant("π"))
        assertEquals("6.28318530718", calc.previewText)

        calc.press(CalcKey.Clear)
        calc.digits("3")
        calc.press(CalcKey.Function("10^("))
        calc.digits("2")
        assertEquals("3×10^(2", calc.screen) // not "310^(2"
        assertEquals("300", calc.previewText)
    }

    @Test
    fun editInTheMiddleWithTheCursor() {
        val calc = Calculator()
        calc.digits("2×3")
        calc.press(CalcKey.CursorLeft)
        calc.press(CalcKey.CursorLeft) // cursor now between 2 and ×
        calc.digits("0")
        assertEquals("20×3", calc.screen)
        assertEquals("60", calc.previewText)

        calc.press(CalcKey.MoveCursor(0)) // tap at the very start
        calc.press(CalcKey.Operator("−"))
        assertEquals("−20×3", calc.screen)
    }

    @Test
    fun undoAndRedo() {
        val calc = Calculator()
        calc.digits("12+3")
        calc.press(CalcKey.Undo)
        assertEquals("12+", calc.screen)
        calc.press(CalcKey.Redo)
        assertEquals("12+3", calc.screen)

        calc.digits("=")
        calc.press(CalcKey.Undo) // undo the "=": back to the calculation
        assertEquals("12+3", calc.screen)
    }

    @Test
    fun loadedAnswerIsNotGluedToNewDigits() {
        val calc = Calculator()
        calc.load(listOf("#84;"))
        calc.digits("5")
        assertEquals("84×5", calc.screen)
    }

    @Test
    fun restoredAnswerBehavesLikeAnAnswer() {
        val calc = Calculator()
        calc.restore(listOf("#84;"))
        calc.digits("5")
        assertEquals("5", calc.screen) // a digit after an answer starts fresh
    }

    @Test
    fun equalsHandsTheCalculationToHistoryOnce() {
        val calc = Calculator()
        calc.press(CalcKey.OpenBracket)
        calc.digits("2+3=")
        val done = calc.takeCompleted()
        assertEquals(listOf("(", "2", "+", "3", ")"), done!!.tokens)
        assertEquals(0, BigDecimal(5).compareTo(done.result))
        assertEquals(null, calc.takeCompleted())
    }

    @Test
    fun pasteCleansAndValidates() {
        val calc = Calculator()
        assertEquals(true, calc.paste(" 1,234.5 × 2 ", '.', ','))
        assertEquals("1,234.5×2", calc.screen)
        assertEquals("2,469", calc.previewText)

        calc.press(CalcKey.Clear)
        assertEquals(true, calc.paste("1.234,5", ',', '.')) // German format
        assertEquals("1,234.5", calc.screen)

        calc.press(CalcKey.Clear)
        assertEquals(false, calc.paste("hello", '.', ','))
        assertEquals(CalcError.SYNTAX, calc.error)
        assertEquals("", calc.screen)
    }

    @Test
    fun pastedFunctionsBecomeSingleTokens() {
        assertEquals(
            listOf("2", "×", "sin⁻¹(", "1", ")", " mod ", "π"),
            Calculator.splitIntoTokens("2×sin⁻¹(1)modπ"),
        )
    }
}
