package com.alaricshiran.calculator.engine

import com.alaricshiran.calculator.editor.CalcKey
import com.alaricshiran.calculator.editor.Calculator
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.util.Locale

// Checks the exam-style features: nCr/nPr, statistics, fractions (S⇔D) and fixed decimal places
class ExamFeaturesTest {

    private val engine = MathEngine()
    private val us = DecimalFormatSymbols.getInstance(Locale.US)
    private val german = DecimalFormatSymbols.getInstance(Locale.GERMANY)

    private fun calc(expression: String): String =
        when (val result = engine.evaluate(expression)) {
            is CalcResult.Value -> NumberFormatter.formatResult(result.number, us)
            is CalcResult.Error -> result.error.name
        }

    private fun fraction(expression: String): String {
        val value = (engine.evaluate(expression) as CalcResult.Value).number
        return Fractions.toFraction(value)?.let { NumberFormatter.formatFraction(it, us) } ?: "none"
    }

    @Test
    fun combinationsAndPermutations() {
        assertEquals("10", calc("5C2"))
        assertEquals("20", calc("5P2"))
        assertEquals("1", calc("10÷5C2"))  // nCr is worked out before ÷: 10 ÷ 10
        assertEquals("1", calc("7C0"))
        assertEquals("INVALID_INPUT", calc("2C5"))
        assertEquals("INVALID_INPUT", calc("5C1.5"))
        assertEquals("TOO_LARGE", calc("2000C3"))
        assertEquals("2.70288240945E299", calc("1000C500"))
    }

    @Test
    fun statistics() {
        assertEquals("5", calc("mean(2,4,4,4,5,5,7,9)"))
        assertEquals("2", calc("σx(2,4,4,4,5,5,7,9)"))          // population standard deviation
        assertEquals("2.1380899353", calc("sx(2,4,4,4,5,5,7,9)"))  // sample standard deviation
        assertEquals("40", calc("sum(2,4,4,4,5,5,7,9)"))
        assertEquals("INVALID_INPUT", calc("sx(5)"))
        assertEquals("SYNTAX", calc("sin(1,2)"))
        assertEquals("SYNTAX", calc("(1,2)"))
        assertEquals("12", calc("2mean(4,8)"))
    }

    @Test
    fun answersAsFractions() {
        assertEquals("1/2", fraction("1÷3+1÷6"))
        assertEquals("7/2", fraction("3.5"))
        assertEquals("−2/3", fraction("−4÷6"))
        assertEquals("5", fraction("10÷2"))
        assertEquals("none", fraction("π"))     // not a simple fraction
        assertEquals("none", fraction("√2"))
    }

    @Test
    fun fixedDecimalPlaces() {
        assertEquals("3.14", NumberFormatter.formatResult(BigDecimal("3.14159"), us, decimalPlaces = 2))
        assertEquals("3.00", NumberFormatter.formatResult(BigDecimal("3"), us, decimalPlaces = 2))
        assertEquals("1,234.6", NumberFormatter.formatResult(BigDecimal("1234.56"), us, decimalPlaces = 1))
        assertEquals("−0.50", NumberFormatter.formatResult(BigDecimal("-0.5"), us, decimalPlaces = 2))
        assertEquals("0", NumberFormatter.formatResult(BigDecimal("0.4"), us, decimalPlaces = 0))
    }

    @Test
    fun listSeparatorKeyAndRegions() {
        val calc = Calculator()
        calc.press(CalcKey.Function("mean("))
        calc.press(CalcKey.Digit('2'))
        calc.press(CalcKey.Comma)
        calc.press(CalcKey.Comma) // a second comma straight after is ignored
        calc.press(CalcKey.Digit('4'))
        assertEquals("mean(2,4", NumberFormatter.formatExpression(calc.editor.text, us))
        assertEquals("mean(2;4", NumberFormatter.formatExpression(calc.editor.text, german)) // comma-decimal regions
        assertEquals(0, BigDecimal(3).compareTo(calc.preview()))

        val outside = Calculator()
        outside.press(CalcKey.Digit('2'))
        outside.press(CalcKey.Comma) // not inside a function: ignored
        assertEquals("2", outside.editor.text)
    }

    @Test
    fun nCrKeyFromTheKeypad() {
        val calc = Calculator()
        calc.press(CalcKey.Digit('6'))
        calc.press(CalcKey.Operator("C"))
        calc.press(CalcKey.Digit('3'))
        calc.press(CalcKey.Equals)
        assertEquals("20", NumberFormatter.formatExpression(calc.editor.text, us))
    }

    @Test
    fun pasteKeepsListCommas() {
        val calc = Calculator()
        calc.paste("mean(2,4,6)", '.', ',')
        assertEquals("mean(2,4,6)", calc.editor.text)
        calc.press(CalcKey.Clear)
        calc.paste("1,234,567", '.', ',')
        assertEquals("1234567", calc.editor.text)
    }
}
