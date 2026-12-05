package com.alaricshiran.calculator.engine

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh

// Step 3 of 3: walks the expression tree and calculates the answer.
// + − × ÷ and whole-number powers use BigDecimal (exact decimals: 0.1 + 0.2 = 0.3).
// sin, ln, √ and friends use Kotlin's Double maths (about 15 digits — more than the screen shows).
class Evaluator(
    private val angleMode: AngleMode,
    private val ans: BigDecimal, // the previous answer, for the Ans key
) {

    fun evaluate(node: Node): BigDecimal = checkRange(
        when (node) {
            is Node.Number -> node.value
            is Node.Constant -> constant(node.name)
            is Node.Negate -> evaluate(node.operand).negate()
            is Node.Binary -> binary(node)
            is Node.Postfix -> postfix(node.kind, evaluate(node.operand))
            is Node.Call -> call(node.name, node.arguments.map { evaluate(it) })
        }
    )

    private fun constant(name: String): BigDecimal = when (name) {
        "pi" -> PI
        "e" -> E
        "ans" -> ans
        else -> throw CalcException(CalcError.SYNTAX)
    }

    private fun binary(node: Node.Binary): BigDecimal {
        // Phone-style percent: 50 + 10% means 50 + (10% of 50) = 55
        val right = node.right
        if ((node.op == "+" || node.op == "-") && right is Node.Postfix && right.kind == PostfixKind.PERCENT) {
            val base = evaluate(node.left)
            val share = base.multiply(evaluate(right.operand), MC).divide(HUNDRED, MC)
            return if (node.op == "+") base.add(share, MC) else base.subtract(share, MC)
        }

        val a = evaluate(node.left)
        val b = evaluate(right)
        return when (node.op) {
            "+" -> a.add(b, MC)
            "-" -> a.subtract(b, MC)
            "*" -> a.multiply(b, MC)
            "/" -> {
                if (b.signum() == 0) throw CalcException(CalcError.DIVIDE_BY_ZERO)
                a.divide(b, MC)
            }
            "mod" -> mod(a, b)
            "^" -> power(a, b)
            "C", "P" -> combinations(node.op, a, b)
            else -> throw CalcException(CalcError.SYNTAX)
        }
    }

    // The answer takes the sign of the divisor, like most calculators: −7 mod 3 = 2
    private fun mod(a: BigDecimal, b: BigDecimal): BigDecimal {
        if (b.signum() == 0) throw CalcException(CalcError.DIVIDE_BY_ZERO)
        val r = a.remainder(b)
        return if (r.signum() != 0 && r.signum() != b.signum()) r.add(b, MC) else r
    }

    private fun power(base: BigDecimal, exponent: BigDecimal): BigDecimal {
        val n = exponent.toIntOrNull()
        if (n != null && n in -MAX_EXACT_POWER..MAX_EXACT_POWER) {
            if (base.signum() == 0) {
                if (n < 0) throw CalcException(CalcError.DIVIDE_BY_ZERO)
                return if (n == 0) BigDecimal.ONE else BigDecimal.ZERO
            }
            // Check how big the answer will be BEFORE computing it, so 9^999999 can't freeze the app
            val digits = log10Abs(base) * n
            if (digits > MAX_EXPONENT) throw CalcException(CalcError.TOO_LARGE)
            if (digits < -MAX_EXPONENT) return BigDecimal.ZERO
            return if (n >= 0) base.pow(n, MC) else BigDecimal.ONE.divide(base.pow(-n, MC), MC)
        }
        // Fractional or enormous powers: use Double maths
        if (base.signum() < 0 && !isWholeNumber(exponent)) {
            throw CalcException(CalcError.INVALID_INPUT) // e.g. (−8)^0.5 has no real answer
        }
        if (base.signum() == 0 && exponent.signum() < 0) throw CalcException(CalcError.DIVIDE_BY_ZERO)
        return fromDouble(Math.pow(base.toDouble(), exponent.toDouble()))
    }

    private fun postfix(kind: PostfixKind, x: BigDecimal): BigDecimal = when (kind) {
        PostfixKind.PERCENT -> x.divide(HUNDRED, MC)
        PostfixKind.SQUARE -> power(x, BigDecimal(2))
        PostfixKind.CUBE -> power(x, BigDecimal(3))
        PostfixKind.RECIPROCAL -> {
            if (x.signum() == 0) throw CalcException(CalcError.DIVIDE_BY_ZERO)
            BigDecimal.ONE.divide(x, MC)
        }
        PostfixKind.FACTORIAL -> factorial(x)
    }

    private fun factorial(x: BigDecimal): BigDecimal {
        if (x.signum() < 0 || !isWholeNumber(x)) throw CalcException(CalcError.INVALID_INPUT) // only 0, 1, 2, …
        if (x > MAX_FACTORIAL) throw CalcException(CalcError.TOO_LARGE)
        var result = BigInteger.ONE
        for (i in 2..x.intValueExact()) result = result.multiply(BigInteger.valueOf(i.toLong()))
        return BigDecimal(result).round(MC)
    }

    // nCr = ways to choose r of n; nPr = ways to arrange r of n. Whole numbers only, n up to 1000.
    private fun combinations(op: String, n: BigDecimal, r: BigDecimal): BigDecimal {
        if (!isWholeNumber(n) || !isWholeNumber(r) || n.signum() < 0 || r.signum() < 0 || r > n) {
            throw CalcException(CalcError.INVALID_INPUT)
        }
        if (n > MAX_FACTORIAL) throw CalcException(CalcError.TOO_LARGE)
        val total = n.intValueExact()
        val chosen = r.intValueExact()
        var result = BigInteger.ONE
        if (op == "P") {
            for (i in total - chosen + 1..total) result = result.multiply(BigInteger.valueOf(i.toLong()))
        } else {
            val k = minOf(chosen, total - chosen)
            // Multiply and divide step by step; every step divides exactly
            for (i in 1..k) {
                result = result.multiply(BigInteger.valueOf((total - k + i).toLong())).divide(BigInteger.valueOf(i.toLong()))
            }
        }
        return BigDecimal(result).round(MC)
    }

    // mean(…), sum(…), sx(…) sample standard deviation, σx(…) population standard deviation
    private fun statistics(name: String, values: List<BigDecimal>): BigDecimal {
        val sum = values.fold(BigDecimal.ZERO) { total, v -> total.add(v, MC) }
        if (name == "sum") return sum
        val mean = sum.divide(BigDecimal(values.size), MC)
        if (name == "mean") return mean
        if (name == "sx" && values.size < 2) throw CalcException(CalcError.INVALID_INPUT) // needs 2+ values
        val squares = values.fold(BigDecimal.ZERO) { total, v ->
            val diff = v.subtract(mean, MC)
            total.add(diff.multiply(diff, MC), MC)
        }
        val divisor = BigDecimal(if (name == "sx") values.size - 1 else values.size)
        return fromDouble(sqrt(squares.divide(divisor, MC).toDouble()))
    }

    private fun call(name: String, arguments: List<BigDecimal>): BigDecimal {
        if (name in STATISTICS) return statistics(name, arguments)
        if (arguments.size != 1) throw CalcException(CalcError.SYNTAX) // e.g. sin(1,2)
        val x = arguments[0]
        val d = x.toDouble()
        return when (name) {
            "sqrt" -> {
                if (x.signum() < 0) throw CalcException(CalcError.INVALID_INPUT)
                fromDouble(sqrt(d))
            }
            "cbrt" -> fromDouble(cbrt(d))
            "abs" -> x.abs()
            "sin" -> trig(sin(toRadians(x)))
            "cos" -> trig(cos(toRadians(x)))
            "tan" -> tangent(x)
            "asin" -> {
                if (abs(d) > 1) throw CalcException(CalcError.INVALID_INPUT)
                fromAngle(asin(d))
            }
            "acos" -> {
                if (abs(d) > 1) throw CalcException(CalcError.INVALID_INPUT)
                fromAngle(acos(d))
            }
            "atan" -> fromAngle(atan(d))
            "sinh" -> fromDouble(sinh(d))
            "cosh" -> fromDouble(cosh(d))
            "tanh" -> fromDouble(tanh(d))
            "asinh" -> fromDouble(Math.signum(d) * ln(abs(d) + sqrt(d * d + 1)))
            "acosh" -> {
                if (d < 1) throw CalcException(CalcError.INVALID_INPUT)
                fromDouble(ln(d + sqrt(d * d - 1)))
            }
            "atanh" -> {
                if (abs(d) >= 1) throw CalcException(CalcError.INVALID_INPUT)
                fromDouble(0.5 * ln((1 + d) / (1 - d)))
            }
            "ln" -> {
                if (x.signum() <= 0) throw CalcException(CalcError.INVALID_INPUT)
                fromDouble(ln(d))
            }
            "log" -> {
                if (x.signum() <= 0) throw CalcException(CalcError.INVALID_INPUT)
                fromDouble(log10(d))
            }
            "exp" -> fromDouble(exp(d))
            else -> throw CalcException(CalcError.SYNTAX)
        }
    }

    private fun tangent(x: BigDecimal): BigDecimal {
        // tan(90°), tan(270°), … don't exist
        if (angleMode == AngleMode.DEG && x.subtract(NINETY).remainder(HALF_TURN).signum() == 0) {
            throw CalcException(CalcError.INVALID_INPUT)
        }
        val t = tan(toRadians(x))
        if (abs(t) > 1e15) throw CalcException(CalcError.INVALID_INPUT) // so close to 90° it's meaningless
        return trig(t)
    }

    // In DEG mode, reduce the angle to 0–360 first (keeps big angles accurate), then convert
    private fun toRadians(x: BigDecimal): Double =
        if (angleMode == AngleMode.DEG) Math.toRadians(x.remainder(FULL_TURN).toDouble()) else x.toDouble()

    // Inverse trig answers come back in radians; show them in degrees when DEG is on
    private fun fromAngle(radians: Double): BigDecimal =
        fromDouble(if (angleMode == AngleMode.DEG) Math.toDegrees(radians) else radians)

    // sin(180°) gives 0.00000000000000012 in Double maths; show it as a clean 0
    private fun trig(value: Double): BigDecimal =
        if (abs(value) < 1e-15) BigDecimal.ZERO else fromDouble(value)

    private fun fromDouble(d: Double): BigDecimal {
        if (d.isNaN()) throw CalcException(CalcError.INVALID_INPUT)
        if (d.isInfinite()) throw CalcException(CalcError.TOO_LARGE)
        return BigDecimal(d).round(DOUBLE_MC) // keep only the ~15 digits a Double really has
    }

    // Rough size of a number in digits (log10 of its size), without overflowing
    private fun log10Abs(x: BigDecimal): Double {
        val d = abs(x.toDouble())
        return if (d.isFinite() && d > 0) log10(d) else (x.precision().toLong() - x.scale() - 1).toDouble()
    }

    // Stops answers with more than 10,000 digits; treats unimaginably tiny answers as 0
    private fun checkRange(x: BigDecimal): BigDecimal {
        if (x.signum() == 0) return x
        val exponent = x.precision().toLong() - x.scale() - 1 // roughly log10(|x|)
        if (exponent > MAX_EXPONENT) throw CalcException(CalcError.TOO_LARGE)
        if (exponent < -MAX_EXPONENT) return BigDecimal.ZERO
        return x
    }

    private fun isWholeNumber(x: BigDecimal): Boolean =
        x.signum() == 0 || x.stripTrailingZeros().scale() <= 0

    private fun BigDecimal.toIntOrNull(): Int? =
        try {
            intValueExact() // fails if there's a fractional part or it's too big for an Int
        } catch (e: ArithmeticException) {
            null
        }

    private companion object {
        val MC = MathContext(34, RoundingMode.HALF_EVEN)       // 34 significant digits
        val DOUBLE_MC = MathContext(15, RoundingMode.HALF_EVEN)
        val PI = BigDecimal("3.141592653589793238462643383279503")
        val E = BigDecimal("2.718281828459045235360287471352662")
        val HUNDRED = BigDecimal(100)
        val NINETY = BigDecimal(90)
        val HALF_TURN = BigDecimal(180)
        val FULL_TURN = BigDecimal(360)
        val MAX_FACTORIAL = BigDecimal(1000)
        val STATISTICS = setOf("mean", "sum", "sx", "σx")
        const val MAX_EXACT_POWER = 999_999
        const val MAX_EXPONENT = 9_999L // answers up to about 10^9999
    }
}
