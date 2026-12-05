package com.alaricshiran.calculator.engine

import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.DecimalFormatSymbols
import java.util.Locale

// Checks the maths. Run in Android Studio: right-click this file → Run 'MathEngineTest'.
class MathEngineTest {

    private val engine = MathEngine()
    private val us = DecimalFormatSymbols.getInstance(Locale.US)

    // Calculates and formats the answer exactly as the screen shows it (or the error's name)
    private fun calc(expression: String, mode: AngleMode = AngleMode.DEG): String =
        when (val result = engine.evaluate(expression, mode)) {
            is CalcResult.Value -> NumberFormatter.formatResult(result.number, us)
            is CalcResult.Error -> result.error.name
        }

    @Test
    fun orderOfOperations() {
        assertEquals("14", calc("2+3×4"))
        assertEquals("20", calc("(2+3)×4"))
        assertEquals("512", calc("2^3^2"))   // powers go right to left
        assertEquals("−4", calc("−2²"))      // the square happens before the minus
        assertEquals("−4", calc("−2^2"))
        assertEquals("1", calc("10−4−5"))    // left to right
        assertEquals("2", calc("8÷2÷2"))
    }

    @Test
    fun exactDecimals() {
        assertEquals("0.3", calc("0.1+0.2"))
        assertEquals("1", calc("1÷3×3"))
        assertEquals("0.333333333333", calc("1÷3"))
    }

    @Test
    fun implicitMultiplication() {
        assertEquals("15", calc("3(4+1)"))
        assertEquals("21", calc("(1+2)(3+4)"))
        assertEquals("6.28318530718", calc("2π"))
        assertEquals("6", calc("2√9"))
    }

    @Test
    fun percent() {
        assertEquals("55", calc("50+10%"))   // 50 + 10% of 50
        assertEquals("45", calc("50−10%"))
        assertEquals("0.1", calc("10%"))
        assertEquals("5", calc("50×10%"))
    }

    @Test
    fun errorsNeverCrash() {
        assertEquals("DIVIDE_BY_ZERO", calc("8÷0"))
        assertEquals("INVALID_INPUT", calc("√(−1)"))
        assertEquals("INVALID_INPUT", calc("ln(0)"))
        assertEquals("INVALID_INPUT", calc("tan(90)"))
        assertEquals("INVALID_INPUT", calc("1.5!"))
        assertEquals("SYNTAX", calc("5+"))
        assertEquals("SYNTAX", calc("()"))
        assertEquals("SYNTAX", calc("2)"))
        assertEquals("SYNTAX", calc("1.2.3"))
        assertEquals("SYNTAX", calc("2E"))
        assertEquals("SYNTAX", calc("sin30"))
    }

    @Test
    fun missingBracketsCloseThemselves() {
        assertEquals("14", calc("2×(3+4"))
        assertEquals("2", calc("((2"))
    }

    @Test
    fun hugeNumbersDontFreezeTheApp() {
        assertEquals("9.99999998E17", calc("999999999×999999999"))
        assertEquals("TOO_LARGE", calc("9^9^9"))
        assertEquals("TOO_LARGE", calc("10000!"))
        assertEquals("TOO_LARGE", calc("10^99999"))
        assertEquals("0", calc("0.1^99999"))
        assertEquals("7.25741561531E306", calc("170!"))
    }

    @Test
    fun trigonometryInDegrees() {
        assertEquals("0.5", calc("sin(30)"))
        assertEquals("0", calc("sin(180)"))
        assertEquals("0", calc("cos(90)"))
        assertEquals("1", calc("tan(45)"))
        assertEquals("30", calc("sin⁻¹(0.5)"))
        assertEquals("5", calc("2×sin(30)+√16"))
    }

    @Test
    fun trigonometryInRadians() {
        assertEquals("1", calc("sin(π÷2)", AngleMode.RAD))
        assertEquals("−1", calc("cos(π)", AngleMode.RAD))
    }

    @Test
    fun logsPowersAndMore() {
        assertEquals("2", calc("log(100)"))
        assertEquals("1", calc("ln(e)"))
        assertEquals("0.125", calc("2^−3"))
        assertEquals("1.41421356237", calc("2^0.5"))
        assertEquals("120", calc("5!"))
        assertEquals("2", calc("−7 mod 3"))
        assertEquals("3", calc("∛27"))
        assertEquals("0.25", calc("4⁻¹"))
        assertEquals("27", calc("3³"))
        assertEquals("7.38905609893", calc("e^2"))
        assertEquals("7.38905609893", calc("exp(2)"))
        assertEquals("7.38905609893", calc("esin(90)×e")) // e × sin(90) × e
    }

    @Test
    fun scientificNotationInput() {
        assertEquals("200,000", calc("2E5"))
        assertEquals("0.0015", calc("1.5E−3"))
    }

    @Test
    fun storedAnswerKeepsFullPrecision() {
        assertEquals("1", calc("#0.3333333333333333333333333333333333;×3"))
        assertEquals("90", calc("#84;+6"))
    }
}
