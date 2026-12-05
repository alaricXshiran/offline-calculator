package com.alaricshiran.calculator.engine

import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.util.Locale

// Checks how numbers look on screen in different regions
class NumberFormatterTest {

    private val us = DecimalFormatSymbols.getInstance(Locale.US)
    private val german = DecimalFormatSymbols.getInstance(Locale.GERMANY) // uses a decimal comma

    private fun result(text: String, symbols: DecimalFormatSymbols = us) =
        NumberFormatter.formatResult(BigDecimal(text), symbols)

    @Test
    fun groupsThousandsByRegion() {
        assertEquals("1,234,567.5", result("1234567.5"))
        assertEquals("1.234.567,5", result("1234567.5", german))
    }

    @Test
    fun usesENotationForVeryBigOrSmall() {
        assertEquals("1E15", result("1000000000000000"))
        assertEquals("1.5E−7", result("0.00000015"))
        assertEquals("0.000001", result("0.000001"))
        assertEquals("999,999,999,999", result("999999999999"))
    }

    @Test
    fun negativeNumbersUseARealMinusSign() {
        assertEquals("−5", result("-5"))
        assertEquals("0", result("0.000"))
    }

    @Test
    fun formatsTypedExpressions() {
        assertEquals("1,234.5×2", NumberFormatter.formatExpression("1234.5×2", us))
        assertEquals("1.234,5×2", NumberFormatter.formatExpression("1234.5×2", german))
        assertEquals("2.50+", NumberFormatter.formatExpression("2.50+", us)) // keeps what you typed
        assertEquals("84+6", NumberFormatter.formatExpression("#84;+6", us))
        assertEquals("0.333333333333×3", NumberFormatter.formatExpression("#0.3333333333333333;×3", us))
    }

    @Test
    fun mapsTypedPositionsToScreenPositions() {
        // "1234+5" shows as "1,234+5": the gap after "1" is after the comma on screen
        val f = NumberFormatter.formatExpressionWithOffsets("1234+5", us)
        assertEquals("1,234+5", f.text)
        assertEquals(0, f.offsets[0])
        assertEquals(2, f.offsets[1])
        assertEquals(5, f.offsets[4]) // just before "+"
        assertEquals(7, f.offsets[6]) // the very end

        // A stored answer is one block: its start and end map to the edges of "84"
        val g = NumberFormatter.formatExpressionWithOffsets("#84;+1", us)
        assertEquals("84+1", g.text)
        assertEquals(0, g.offsets[0])
        assertEquals(2, g.offsets[4])
    }
}
