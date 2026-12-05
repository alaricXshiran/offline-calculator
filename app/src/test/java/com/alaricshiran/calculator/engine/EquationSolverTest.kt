package com.alaricshiran.calculator.engine

import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.util.Locale

// Checks the equation solver against answers worked out by hand
class EquationSolverTest {

    private val us = DecimalFormatSymbols.getInstance(Locale.US)
    private fun n(v: Int) = BigDecimal(v)

    // Shows a solution the way the Equations screen does, so the test reads naturally
    private fun show(s: Solution): String = when (s) {
        is Solution.Real -> s.values.joinToString(", ") { NumberFormatter.formatResult(it, us) }
        is Solution.ComplexPair ->
            "${NumberFormatter.formatResult(s.real, us)} ± ${NumberFormatter.formatResult(s.imaginary, us)}i"
        Solution.NoUniqueSolution -> "none"
    }

    @Test
    fun quadraticEquations() {
        assertEquals("3, 2", show(EquationSolver.quadratic(n(1), n(-5), n(6))))   // x² − 5x + 6 = 0
        assertEquals("2", show(EquationSolver.quadratic(n(1), n(-4), n(4))))      // repeated root
        assertEquals("−1 ± 2i", show(EquationSolver.quadratic(n(1), n(2), n(5)))) // complex roots
        assertEquals("0.5, −3", show(EquationSolver.quadratic(n(2), n(5), n(-3))))
        assertEquals("1.41421356237, −1.41421356237", show(EquationSolver.quadratic(n(1), n(0), n(-2))))
        assertEquals("2", show(EquationSolver.quadratic(n(0), n(2), n(-4))))      // really linear: 2x − 4 = 0
        assertEquals("none", show(EquationSolver.quadratic(n(0), n(0), n(3))))
    }

    @Test
    fun twoUnknowns() {
        // x + y = 10, x − y = 2 → x = 6, y = 4
        assertEquals("6, 4", show(EquationSolver.twoUnknowns(n(1), n(1), n(10), n(1), n(-1), n(2))))
        // parallel lines: x + y = 1, 2x + 2y = 5
        assertEquals("none", show(EquationSolver.twoUnknowns(n(1), n(1), n(1), n(2), n(2), n(5))))
    }

    @Test
    fun threeUnknowns() {
        // x + y + z = 6, 2y + 5z = −4, 2x + 5y − z = 27 → x = 5, y = 3, z = −2
        val rows = listOf(
            listOf(n(1), n(1), n(1), n(6)),
            listOf(n(0), n(2), n(5), n(-4)),
            listOf(n(2), n(5), n(-1), n(27)),
        )
        assertEquals("5, 3, −2", show(EquationSolver.threeUnknowns(rows)))
    }
}
