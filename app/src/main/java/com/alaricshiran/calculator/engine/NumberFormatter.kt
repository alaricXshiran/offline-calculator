package com.alaricshiran.calculator.engine

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormatSymbols

// Turns numbers and typed expressions into text for the screen, using the phone's region:
// 1234567.5 → "1,234,567.5" in English, "1.234.567,5" in German.
object NumberFormatter {

    private const val DISPLAY_DIGITS = 12 // significant digits shown on screen
    const val MINUS = '−'                 // proper minus sign, not a hyphen

    // An answer, rounded to 12 digits; very big or very small numbers use E notation (1.5E15).
    // decimalPlaces (from Settings) shows a fixed number of decimals instead, e.g. 2 → "3.14".
    fun formatResult(value: BigDecimal, symbols: DecimalFormatSymbols, decimalPlaces: Int? = null): String {
        if (decimalPlaces != null) {
            val magnitude = if (value.signum() == 0) 0 else value.precision() - value.scale() - 1
            if (magnitude < 15) { // huge numbers still use E notation
                val fixed = value.setScale(decimalPlaces, RoundingMode.HALF_UP)
                val text = plain(fixed.abs(), symbols, group = true)
                return if (fixed.signum() < 0) "$MINUS$text" else text
            }
        }
        if (value.signum() == 0) return "0"
        val rounded = value.round(MathContext(DISPLAY_DIGITS, RoundingMode.HALF_UP))
        val exponent = rounded.precision() - rounded.scale() - 1 // roughly log10(|x|)
        val text = if (exponent >= DISPLAY_DIGITS || exponent < -6) {
            val mantissa = rounded.abs().movePointLeft(exponent).stripTrailingZeros()
            val power = if (exponent < 0) "$MINUS${-exponent}" else "$exponent"
            plain(mantissa, symbols, group = false) + "E" + power
        } else {
            plain(rounded.abs().stripTrailingZeros(), symbols, group = true)
        }
        return if (value.signum() < 0) "$MINUS$text" else text
    }

    // A fraction from the S⇔D key: "7/2", "−1/3", or just "5" when the denominator is 1
    fun formatFraction(fraction: Fractions.Fraction, symbols: DecimalFormatSymbols): String {
        val sign = if (fraction.numerator.signum() < 0) MINUS.toString() else ""
        val top = groupThousands(fraction.numerator.abs().toString(), symbols.groupingSeparator)
        if (fraction.denominator == java.math.BigInteger.ONE) return sign + top
        return sign + top + "/" + groupThousands(fraction.denominator.toString(), symbols.groupingSeparator)
    }

    // What the user typed, made readable: "1234.5×#84;" → "1,234.5×84"
    fun formatExpression(raw: String, symbols: DecimalFormatSymbols): String =
        formatExpressionWithOffsets(raw, symbols).text

    // The display text plus, for every position in the raw text, where it lands on screen.
    // The cursor and "tap to move the cursor" use this, because "1234" shows as "1,234".
    class FormattedExpression(val text: String, val offsets: IntArray) // offsets.size = raw.length + 1

    fun formatExpressionWithOffsets(raw: String, symbols: DecimalFormatSymbols): FormattedExpression {
        val out = StringBuilder()
        val offsets = IntArray(raw.length + 1)
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            when {
                c == '#' -> { // a stored answer from "=": show it rounded, like the answer line
                    val end = raw.indexOf(';', i)
                    val stop = if (end >= 0) end + 1 else raw.length
                    val value = raw.substring(i + 1, if (end >= 0) end else raw.length).toBigDecimalOrNull()
                    for (k in i until stop) offsets[k] = out.length
                    out.append(if (value != null) formatResult(value, symbols) else "?")
                    i = stop
                }
                c in '0'..'9' || c == '.' -> { // a typed number: add thousands separators
                    var j = i
                    while (j < raw.length && (raw[j] in '0'..'9' || raw[j] == '.')) j++
                    appendTypedNumber(raw, i, j, symbols, out, offsets)
                    i = j
                }
                else -> {
                    offsets[i] = out.length
                    out.append(
                        when (c) {
                            '-' -> MINUS
                            '*' -> '×'
                            '/' -> '÷'
                            // In regions that write decimals with a comma, show the list separator as ";"
                            ',' -> if (symbols.decimalSeparator == ',') ';' else ','
                            else -> c
                        }
                    )
                    i++
                }
            }
        }
        offsets[raw.length] = out.length
        return FormattedExpression(out.toString(), offsets)
    }

    // Keeps exactly what was typed (including trailing zeros like "2.50"), just grouped
    private fun appendTypedNumber(
        raw: String, start: Int, end: Int, symbols: DecimalFormatSymbols,
        out: StringBuilder, offsets: IntArray,
    ) {
        val dot = raw.indexOf('.', start).takeIf { it in start until end } ?: end
        val intLength = dot - start
        for (k in start until end) {
            val pos = k - start
            if (pos < intLength && pos > 0 && (intLength - pos) % 3 == 0) out.append(symbols.groupingSeparator)
            offsets[k] = out.length // the gap before this character sits after any separator
            out.append(if (raw[k] == '.') symbols.decimalSeparator else raw[k])
        }
    }

    private fun plain(x: BigDecimal, symbols: DecimalFormatSymbols, group: Boolean): String {
        val s = x.toPlainString()
        val dot = s.indexOf('.')
        val intPart = if (dot < 0) s else s.substring(0, dot)
        val fracPart = if (dot < 0) "" else s.substring(dot + 1)
        val groupedInt = if (group) groupThousands(intPart, symbols.groupingSeparator) else intPart
        return if (fracPart.isEmpty()) groupedInt else groupedInt + symbols.decimalSeparator + fracPart
    }

    // "1234567" → "1,234,567"
    fun groupThousands(digits: String, separator: Char): String {
        if (digits.length <= 3) return digits
        val sb = StringBuilder()
        digits.forEachIndexed { index, ch ->
            if (index > 0 && (digits.length - index) % 3 == 0) sb.append(separator)
            sb.append(ch)
        }
        return sb.toString()
    }
}
