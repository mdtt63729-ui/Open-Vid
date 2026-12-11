package com.openvid.ai.tools

import com.openvid.ai.core.ActivityType
import com.openvid.ai.provider.ToolSpec
import org.json.JSONObject
import kotlin.math.*

class CalculatorTool : Tool {
    override val spec = ToolSpec("calculator", "Evaluate an arithmetic expression exactly. Supports + - * / % ^, parentheses, pi, e, sqrt, sin, cos, tan (radians), ln, log (base 10), abs, exp, floor, ceil, round.",
        """{"type":"object","properties":{"expression":{"type":"string","description":"The expression, e.g. (12.5*4)^2/3"}},"required":["expression"]}""")
    override val activityType = ActivityType.CALCULATING
    override val title = "Calculating"
    override fun isAvailable(ctx: ToolContext) = true
    override fun describe(args: JSONObject) = args.optString("expression").take(120)
    override suspend fun execute(args: JSONObject, ctx: ToolContext): ToolResult {
        val expr = args.optString("expression")
        if (expr.isBlank()) throw ToolException("Missing expression")
        val v = try { evaluate(expr) } catch (e: IllegalStateException) { throw ToolException(e.message ?: "Invalid expression") }
        if (!v.isFinite()) throw ToolException("The result is not a finite number")
        val s = if (v == floor(v) && abs(v) < 1e15) v.toLong().toString() else v.toString()
        return ToolResult("$expr = $s", s)
    }

    companion object { fun evaluate(expr: String): Double = Parser(expr).parse() }

    private class Parser(private val s: String) {
        private var i = 0
        fun parse(): Double { val v = expr(); skip(); if (i < s.length) error("Unexpected '${s[i]}'"); return v }
        private fun skip() { while (i < s.length && s[i].isWhitespace()) i++ }
        private fun eat(c: Char): Boolean { skip(); if (i < s.length && s[i] == c) { i++; return true }; return false }
        private fun expr(): Double { var v = term(); while (true) v = if (eat('+')) v + term() else if (eat('-')) v - term() else return v }
        private fun term(): Double { var v = unary(); while (true) v = if (eat('*')) v * unary() else if (eat('/')) v / unary() else if (eat('%')) v % unary() else return v }
        private fun unary(): Double = if (eat('-')) -unary() else if (eat('+')) unary() else power()
        private fun power(): Double { val b = atom(); return if (eat('^')) b.pow(unary()) else b }
        private fun atom(): Double {
            skip()
            if (eat('(')) { val v = expr(); if (!eat(')')) error("Missing )"); return v }
            val st = i
            if (i < s.length && (s[i].isDigit() || s[i] == '.')) {
                while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
                return s.substring(st, i).toDoubleOrNull() ?: error("Bad number")
            }
            if (i < s.length && s[i].isLetter()) {
                while (i < s.length && s[i].isLetter()) i++
                val n = s.substring(st, i).lowercase()
                if (n == "pi") return PI
                if (n == "e") return E
                if (!eat('(')) error("Unknown name '$n'")
                val a = expr(); if (!eat(')')) error("Missing )")
                return when (n) {
                    "sqrt" -> sqrt(a); "sin" -> sin(a); "cos" -> cos(a); "tan" -> tan(a); "ln" -> ln(a); "log" -> log10(a)
                    "abs" -> abs(a); "exp" -> exp(a); "floor" -> floor(a); "ceil" -> ceil(a); "round" -> round(a)
                    else -> error("Unknown function '$n'")
                }
            }
            error("Unexpected input")
        }
    }
}
