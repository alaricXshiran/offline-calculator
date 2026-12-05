package com.alaricshiran.calculator.engine

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode

// Turns an answer like 0.5 into 1/2 (the S⇔D key). Uses continued fractions:
// 0.333… → 0 + 1/(3) → 1/3. Numbers that aren't simple fractions (π, √2) give null.
object Fractions {

    private val MC = MathContext(34, RoundingMode.HALF_EVEN)
    private val TOLERANCE = BigDecimal("1E-20")
    private const val MAX_DENOMINATOR = 1_000_000_000L

    data class Fraction(val numerator: BigInteger, val denominator: BigInteger) // denominator is always > 0

    fun toFraction(x: BigDecimal): Fraction? {
        if (x.signum() == 0) return Fraction(BigInteger.ZERO, BigInteger.ONE)
        val target = x.abs()
        val tolerance = target.max(BigDecimal.ONE).multiply(TOLERANCE)
        val maxDenominator = BigInteger.valueOf(MAX_DENOMINATOR)

        // Running numerators (h) and denominators (k) of the continued-fraction steps
        var h0 = BigInteger.ZERO
        var h1 = BigInteger.ONE
        var k0 = BigInteger.ONE
        var k1 = BigInteger.ZERO
        var value = target

        repeat(80) {
            val a = value.setScale(0, RoundingMode.FLOOR).toBigInteger() // whole-number part
            val h2 = a.multiply(h1).add(h0)
            val k2 = a.multiply(k1).add(k0)
            if (k2 > maxDenominator) return null // denominator too big: not a "simple" fraction
            h0 = h1; h1 = h2
            k0 = k1; k1 = k2

            val approximation = BigDecimal(h1).divide(BigDecimal(k1), MC)
            if (approximation.subtract(target).abs() <= tolerance) {
                return Fraction(if (x.signum() < 0) h1.negate() else h1, k1)
            }
            val remainder = value.subtract(BigDecimal(a))
            if (remainder.signum() == 0) return null
            value = BigDecimal.ONE.divide(remainder, MC)
        }
        return null
    }
}
