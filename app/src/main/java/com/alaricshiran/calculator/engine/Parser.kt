package com.alaricshiran.calculator.engine

import java.math.BigDecimal

// The expression tree. "2+3×4" becomes Binary(+, 2, Binary(×, 3, 4))
sealed interface Node {
    data class Number(val value: BigDecimal) : Node
    data class Constant(val name: String) : Node                       // pi, e, ans
    data class Negate(val operand: Node) : Node                        // −x
    data class Binary(val op: String, val left: Node, val right: Node) : Node
    data class Postfix(val kind: PostfixKind, val operand: Node) : Node
    data class Call(val name: String, val arguments: List<Node>) : Node // sin(x), √x, mean(2,4,6)
}

// Step 2 of 3: a recursive descent parser. Each function handles one level of
// "order of operations", from lowest to highest:
//   additive        + −
//   multiplicative  × ÷ mod, and implicit multiplication (2π, 3(4+1))
//   combination     nCr nPr       (tighter than × ÷, like scientific calculators: 10÷5C2 = 10÷10)
//   unary           −x            (so −2² = −4)
//   power           x^y           (right to left, so 2^3^2 = 2^9)
//   postfix         x! x% x² x³ x⁻¹
//   primary         numbers, constants, (…), functions, √x
class Parser(private val tokens: List<Token>) {
    private var pos = 0
    private var depth = 0 // how deeply brackets are nested; capped to keep the app safe

    fun parse(): Node {
        if (tokens.isEmpty()) throw CalcException(CalcError.SYNTAX)
        val tree = parseAdditive()
        if (pos < tokens.size) throw CalcException(CalcError.SYNTAX) // leftovers, e.g. an extra ")"
        return tree
    }

    private fun peek(): Token? = tokens.getOrNull(pos)

    private fun parseAdditive(): Node {
        var left = parseMultiplicative()
        while (true) {
            val t = peek()
            if (t is Token.Op && (t.symbol == "+" || t.symbol == "-")) {
                pos++
                left = Node.Binary(t.symbol, left, parseMultiplicative())
            } else {
                return left
            }
        }
    }

    private fun parseMultiplicative(): Node {
        var left = parseCombination()
        while (true) {
            val t = peek()
            left = when {
                t is Token.Op && (t.symbol == "*" || t.symbol == "/" || t.symbol == "mod") -> {
                    pos++
                    Node.Binary(t.symbol, left, parseCombination())
                }
                // Implicit multiplication: a value followed directly by another value, like 2π or 3(4+1)
                t != null && startsValue(t) -> Node.Binary("*", left, parseCombination())
                else -> return left
            }
        }
    }

    private fun parseCombination(): Node {
        var left = parseUnary()
        while (true) {
            val t = peek()
            if (t is Token.Op && (t.symbol == "C" || t.symbol == "P")) {
                pos++
                left = Node.Binary(t.symbol, left, parseUnary())
            } else {
                return left
            }
        }
    }

    private fun parseUnary(): Node {
        val t = peek()
        if (t is Token.Op && (t.symbol == "-" || t.symbol == "+")) {
            pos++
            val operand = parseUnary()
            return if (t.symbol == "-") Node.Negate(operand) else operand
        }
        return parsePower()
    }

    private fun parsePower(): Node {
        val base = parsePostfix()
        val t = peek()
        if (t is Token.Op && t.symbol == "^") {
            pos++
            return Node.Binary("^", base, parseUnary()) // parseUnary → parsePower makes ^ right-to-left
        }
        return base
    }

    private fun parsePostfix(): Node {
        var node = parsePrimary()
        while (true) {
            val t = peek()
            if (t is Token.Postfix) {
                pos++
                node = Node.Postfix(t.kind, node)
            } else {
                return node
            }
        }
    }

    private fun parsePrimary(): Node {
        val t = peek() ?: throw CalcException(CalcError.SYNTAX) // ended too early, e.g. "5+"
        pos++
        return when (t) {
            is Token.Num -> Node.Number(t.value)
            is Token.Const -> Node.Constant(t.name)
            is Token.LParen -> parseGroup()
            is Token.Func -> {
                if (peek() !is Token.LParen) throw CalcException(CalcError.SYNTAX) // "sin" needs "("
                pos++
                Node.Call(t.name, parseArguments())
            }
            is Token.Sqrt -> Node.Call("sqrt", listOf(parseUnary()))
            is Token.Cbrt -> Node.Call("cbrt", listOf(parseUnary()))
            else -> throw CalcException(CalcError.SYNTAX) // e.g. an operator where a number should be
        }
    }

    // Called just after "(" was read. A missing ")" at the very end is closed automatically.
    private fun parseGroup(): Node {
        if (++depth > MAX_DEPTH) throw CalcException(CalcError.SYNTAX)
        val inner = parseAdditive()
        closeGroup()
        depth--
        return inner
    }

    // A function's values after "(": one for sin(30), several for mean(2,4,6)
    private fun parseArguments(): List<Node> {
        if (++depth > MAX_DEPTH) throw CalcException(CalcError.SYNTAX)
        val arguments = mutableListOf(parseAdditive())
        while (peek() is Token.Comma) {
            pos++
            arguments += parseAdditive()
        }
        closeGroup()
        depth--
        return arguments
    }

    private fun closeGroup() {
        when (peek()) {
            is Token.RParen -> pos++
            null -> Unit // end of input: auto-close
            else -> throw CalcException(CalcError.SYNTAX) // e.g. a comma inside plain brackets
        }
    }

    // Tokens that can start a value — used to spot implicit multiplication
    private fun startsValue(t: Token): Boolean =
        t is Token.Num || t is Token.Const || t is Token.LParen ||
            t is Token.Func || t is Token.Sqrt || t is Token.Cbrt

    private companion object {
        const val MAX_DEPTH = 100
    }
}
