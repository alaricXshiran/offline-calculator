package com.alaricshiran.calculator.editor

import com.alaricshiran.calculator.engine.CalcError
import com.alaricshiran.calculator.engine.NumberFormatter
import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.DecimalFormatSymbols
import java.util.Locale

// Checks what each key press does, like a person tapping the keypad
class CalculatorTest {

    private val us = DecimalFormatSymbols.getInstance(Locale.US)

    // Types a sequence of keys. ( or ) = the smart bracket key, C = AC, < = backspace
    private fun Calculator.type(keys: String) {
        for (c in keys) {
            press(
                when (c) {
                    in '0'..'9' -> CalcKey.Digit(c)
                    '.' -> CalcKey.Decimal
                    '+', '−', '×', '÷' -> CalcKey.Operator(c.toString())
                    '%' -> CalcKey.Percent
                    '(', ')' -> CalcKey.Brackets
                    '=' -> CalcKey.Equals
                    'C' -> CalcKey.Clear
                    '<' -> CalcKey.Backspace
                    else -> error("No key for '$c'")
                }
            )
        }
    }

    // What the big line on the screen shows
    private val Calculator.screen get() = NumberFormatter.formatExpression(editor.text, us)
    private val Calculator.previewText get() = preview()?.let { NumberFormatter.formatResult(it, us) } ?: ""

    @Test
    fun typingShowsALivePreview() {
        val calc = Calculator()
        calc.type("12+7×3")
        assertEquals("12+7×3", calc.screen)
        assertEquals("33", calc.previewText)
    }

    @Test
    fun equalsShowsTheAnswerAndTheCalculationAbove() {
        val calc = Calculator()
        calc.type("12+7×3=")
        assertEquals("33", calc.screen)
        assertEquals("12+7×3", calc.previousExpression)
        assertEquals("", calc.previewText)
    }

    @Test
    fun afterEqualsADigitStartsFreshButAnOperatorContinues() {
        val calc = Calculator()
        calc.type("2+3=")
        calc.type("4")
        assertEquals("4", calc.screen)

        calc.type("C2+3=+6")
        assertEquals("5+6", calc.screen)
        assertEquals("11", calc.previewText)
    }

    @Test
    fun answersKeepFullPrecision() {
        val calc = Calculator()
        calc.type("1÷3=×3=")
        assertEquals("1", calc.screen)
    }

    @Test
    fun pressingAnotherOperatorReplacesTheLastOne() {
        val calc = Calculator()
        calc.type("5+×")
        assertEquals("5×", calc.screen)
    }

    @Test
    fun negativeNumbersAfterTimes() {
        val calc = Calculator()
        calc.type("5×−2=")
        assertEquals("−10", calc.screen)
    }

    @Test
    fun onlyMinusIsAllowedAtTheStart() {
        val calc = Calculator()
        calc.type("×+")
        assertEquals("", calc.screen)
        calc.type("−5")
        assertEquals("−5", calc.screen)
    }

    @Test
    fun decimalPointRules() {
        val calc = Calculator()
        calc.type(".")
        assertEquals("0.", calc.screen)
        calc.type("C1..5")
        assertEquals("1.5", calc.screen)
        calc.type(".") // a second point in the same number is ignored
        assertEquals("1.5", calc.screen)
    }

    @Test
    fun smartBracketKey() {
        val calc = Calculator()
        calc.type("2(3+4)=")
        assertEquals("14", calc.screen)
        assertEquals("2(3+4)", calc.previousExpression)
    }

    @Test
    fun missingBracketIsClosedOnEquals() {
        val calc = Calculator()
        calc.type("2×(3+4=")
        assertEquals("14", calc.screen)
        assertEquals("2×(3+4)", calc.previousExpression)
    }

    @Test
    fun phoneStylePercent() {
        val calc = Calculator()
        calc.type("50+10%=")
        assertEquals("55", calc.screen)
    }

    @Test
    fun errorsAreShownAndTheExpressionIsKept() {
        val calc = Calculator()
        calc.type("8÷0=")
        assertEquals(CalcError.DIVIDE_BY_ZERO, calc.error)
        assertEquals("8÷0", calc.screen)
        calc.type("<2") // fix it
        assertEquals(null, calc.error)
        assertEquals("4", calc.previewText)
    }

    @Test
    fun backspaceAndClear() {
        val calc = Calculator()
        calc.type("123<")
        assertEquals("12", calc.screen)
        calc.type("C")
        assertEquals("", calc.screen)
    }

    @Test
    fun restoredDraftCanBeContinued() {
        val calc = Calculator()
        calc.restore(listOf("1", "2", "+"))
        calc.type("3=")
        assertEquals("15", calc.screen)
    }

    @Test
    fun veryLongInputIsCapped() {
        val calc = Calculator()
        repeat(1200) { calc.press(CalcKey.Digit('9')) }
        assertEquals(1000, calc.editor.text.length)
    }
}
