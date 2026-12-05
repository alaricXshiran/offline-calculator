package com.alaricshiran.calculator.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.alaricshiran.calculator.R
import com.alaricshiran.calculator.editor.Calculator
import com.alaricshiran.calculator.engine.CalcResult
import com.alaricshiran.calculator.engine.EquationSolver
import com.alaricshiran.calculator.engine.Fractions
import com.alaricshiran.calculator.engine.MathEngine
import com.alaricshiran.calculator.engine.NumberFormatter
import com.alaricshiran.calculator.engine.Solution
import java.math.BigDecimal
import java.math.BigInteger
import java.text.DecimalFormatSymbols
import java.util.Locale

// The three kinds of equation, with how they're written and the labels of their boxes
private enum class EquationType(@StringRes val title: Int, val pattern: String, val labels: List<List<String>>) {
    Quadratic(R.string.eq_quadratic, "a x² + b x + c = 0", listOf(listOf("a", "b", "c"))),
    TwoUnknowns(R.string.eq_two, "a x + b y = c", listOf(listOf("a₁", "b₁", "c₁"), listOf("a₂", "b₂", "c₂"))),
    ThreeUnknowns(
        R.string.eq_three, "a x + b y + c z = d",
        listOf(listOf("a₁", "b₁", "c₁", "d₁"), listOf("a₂", "b₂", "c₂", "d₂"), listOf("a₃", "b₃", "c₃", "d₃")),
    ),
}

// Solve quadratic equations and simultaneous equations with 2 or 3 unknowns.
// Each box accepts a number or a small calculation, like -3, 1/2 or √2. An empty box counts as 0.
@Composable
fun EquationsScreen(onBack: () -> Unit) {
    var type by rememberSaveable { mutableStateOf(EquationType.Quadratic) }
    val fieldCount = type.labels.sumOf { it.size }
    var fields by rememberSaveable(type) { mutableStateOf(List(fieldCount) { "" }) }
    var badFields by remember(type) { mutableStateOf(emptySet<Int>()) }
    var answerLines by remember(type) { mutableStateOf<List<String>>(emptyList()) }
    val noSolutionText = stringResource(R.string.eq_no_solution)
    val checkText = stringResource(R.string.eq_check_boxes)

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
        ) {
            ScreenHeader(stringResource(R.string.equations), onBack)

            // Which kind of equation
            Row(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EquationType.entries.forEach { t ->
                    if (t == type) Button(onClick = {}) { Text(stringResource(t.title)) }
                    else OutlinedButton(onClick = { type = t }) { Text(stringResource(t.title)) }
                }
            }

            Text(
                type.pattern,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(16.dp),
            )

            // The boxes, one row per equation
            var index = 0
            type.labels.forEach { rowLabels ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    rowLabels.forEach { label ->
                        val i = index++
                        OutlinedTextField(
                            value = fields[i],
                            onValueChange = { new ->
                                fields = fields.toMutableList().also { it[i] = new }
                                badFields = badFields - i
                            },
                            label = { Text(label) },
                            singleLine = true,
                            isError = i in badFields,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val symbols = DecimalFormatSymbols.getInstance(Locale.getDefault())
                    val values = fields.map { parseBox(it, symbols) }
                    badFields = values.indices.filter { values[it] == null }.toSet()
                    answerLines = if (badFields.isNotEmpty()) {
                        listOf(checkText)
                    } else {
                        describe(solve(type, values.map { it!! }), type, symbols, noSolutionText)
                    }
                }) { Text(stringResource(R.string.eq_solve)) }
                TextButton(onClick = {
                    fields = List(fieldCount) { "" }
                    badFields = emptySet()
                    answerLines = emptyList()
                }) { Text(stringResource(R.string.eq_clear)) }
            }

            if (answerLines.isNotEmpty()) {
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        answerLines.forEach { Text(it, style = MaterialTheme.typography.titleLarge) }
                    }
                }
            }

            Text(
                stringResource(R.string.eq_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

private val engine = MathEngine()

// A box's number: empty = 0; otherwise worked out like a calculation (so "1/2" or "-3" work). null = not valid.
private fun parseBox(text: String, symbols: DecimalFormatSymbols): BigDecimal? {
    if (text.isBlank()) return BigDecimal.ZERO
    val cleaned = Calculator.cleanPasted(text, symbols.decimalSeparator, symbols.groupingSeparator)
    return (engine.evaluate(cleaned) as? CalcResult.Value)?.number
}

private fun solve(type: EquationType, v: List<BigDecimal>): Solution = when (type) {
    EquationType.Quadratic -> EquationSolver.quadratic(v[0], v[1], v[2])
    EquationType.TwoUnknowns -> EquationSolver.twoUnknowns(v[0], v[1], v[2], v[3], v[4], v[5])
    EquationType.ThreeUnknowns -> EquationSolver.threeUnknowns(v.chunked(4))
}

// Turns a solution into lines like "x₁ = 3" or "x = 0.5 (= 1/2)"
private fun describe(solution: Solution, type: EquationType, symbols: DecimalFormatSymbols, noSolution: String): List<String> {
    fun show(v: BigDecimal): String {
        val decimal = NumberFormatter.formatResult(v, symbols)
        val fraction = Fractions.toFraction(v)
        // Add the fraction when it's a "nice" one, e.g. 0.333333333333 (= 1/3)
        return if (fraction != null && fraction.denominator > BigInteger.ONE && fraction.denominator <= BigInteger.valueOf(10_000)) {
            "$decimal  (= ${NumberFormatter.formatFraction(fraction, symbols)})"
        } else {
            decimal
        }
    }
    return when (solution) {
        Solution.NoUniqueSolution -> listOf(noSolution)
        is Solution.ComplexPair -> {
            val re = NumberFormatter.formatResult(solution.real, symbols)
            val im = NumberFormatter.formatResult(solution.imaginary, symbols)
            listOf("x₁ = $re + ${im}i", "x₂ = $re ${NumberFormatter.MINUS} ${im}i")
        }
        is Solution.Real -> {
            val names = when {
                type == EquationType.Quadratic && solution.values.size == 2 -> listOf("x₁", "x₂")
                type == EquationType.Quadratic -> listOf("x")
                else -> listOf("x", "y", "z")
            }
            solution.values.mapIndexed { i, v -> "${names[i]} = ${show(v)}" }
        }
    }
}
