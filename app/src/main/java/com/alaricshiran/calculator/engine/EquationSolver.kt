package com.alaricshiran.calculator.engine

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

// The answer to an equation
sealed interface Solution {
    data class Real(val values: List<BigDecimal>) : Solution                          // x (and y, z)
    data class ComplexPair(val real: BigDecimal, val imaginary: BigDecimal) : Solution // x = real ± imaginary·i
    data object NoUniqueSolution : Solution // no answer, or infinitely many (e.g. parallel lines)
}

// Solves the equations students meet most often:
//   quadratic      ax² + bx + c = 0
//   two unknowns   a₁x + b₁y = c₁ and a₂x + b₂y = c₂
//   three unknowns a₁x + b₁y + c₁z = d₁, … (Cramer's rule)
object EquationSolver {

    private val MC = MathContext(34, RoundingMode.HALF_EVEN)
    private val TWO = BigDecimal(2)
    private val FOUR = BigDecimal(4)

    fun quadratic(a: BigDecimal, b: BigDecimal, c: BigDecimal): Solution {
        if (a.signum() == 0) {
            // Not really quadratic: bx + c = 0
            if (b.signum() == 0) return Solution.NoUniqueSolution
            return Solution.Real(listOf(c.negate().divide(b, MC)))
        }
        val discriminant = b.multiply(b, MC).subtract(FOUR.multiply(a, MC).multiply(c, MC), MC) // b² − 4ac
        val twoA = TWO.multiply(a, MC)
        return when (discriminant.signum()) {
            0 -> Solution.Real(listOf(b.negate().divide(twoA, MC))) // one repeated root
            1 -> {
                val root = sqrt(discriminant)
                val x1 = b.negate().add(root, MC).divide(twoA, MC)
                val x2 = b.negate().subtract(root, MC).divide(twoA, MC)
                Solution.Real(listOf(x1, x2).sortedDescending())
            }
            else -> Solution.ComplexPair(
                real = b.negate().divide(twoA, MC),
                imaginary = sqrt(discriminant.negate()).divide(twoA.abs(), MC),
            )
        }
    }

    fun twoUnknowns(
        a1: BigDecimal, b1: BigDecimal, c1: BigDecimal,
        a2: BigDecimal, b2: BigDecimal, c2: BigDecimal,
    ): Solution {
        val det = a1.multiply(b2, MC).subtract(a2.multiply(b1, MC), MC)
        if (det.signum() == 0) return Solution.NoUniqueSolution
        val x = c1.multiply(b2, MC).subtract(c2.multiply(b1, MC), MC).divide(det, MC)
        val y = a1.multiply(c2, MC).subtract(a2.multiply(c1, MC), MC).divide(det, MC)
        return Solution.Real(listOf(x, y))
    }

    // rows: three lists of four numbers [a, b, c, d] for ax + by + cz = d
    fun threeUnknowns(rows: List<List<BigDecimal>>): Solution {
        require(rows.size == 3 && rows.all { it.size == 4 }) { "Need 3 rows of 4 numbers" }
        val m = rows.map { it.take(3) }
        val d = rows.map { it[3] }
        val det = det3(m)
        if (det.signum() == 0) return Solution.NoUniqueSolution
        // Cramer's rule: replace one column with the answers, divide determinants
        val answers = (0..2).map { column ->
            val replaced = m.mapIndexed { r, row -> row.mapIndexed { c, v -> if (c == column) d[r] else v } }
            det3(replaced).divide(det, MC)
        }
        return Solution.Real(answers)
    }

    private fun det3(m: List<List<BigDecimal>>): BigDecimal {
        fun p(a: BigDecimal, b: BigDecimal) = a.multiply(b, MC)
        val (a, b, c) = m[0]
        val (d, e, f) = m[1]
        val (g, h, i) = m[2]
        return p(a, p(e, i).subtract(p(f, h), MC))
            .subtract(p(b, p(d, i).subtract(p(f, g), MC)), MC)
            .add(p(c, p(d, h).subtract(p(e, g), MC)), MC)
    }

    // Square root to 34 digits (Newton's method), starting from the Double estimate
    private fun sqrt(x: BigDecimal): BigDecimal {
        if (x.signum() == 0) return BigDecimal.ZERO
        val estimate = Math.sqrt(x.toDouble())
        var guess = if (estimate.isFinite() && estimate > 0) BigDecimal(estimate) else BigDecimal.ONE
        repeat(60) {
            val next = guess.add(x.divide(guess, MC), MC).divide(TWO, MC)
            if (next.compareTo(guess) == 0) return next
            guess = next
        }
        return guess
    }
}
