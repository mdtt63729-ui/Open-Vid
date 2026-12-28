package com.andromotion.core

import kotlin.math.pow

object Easing {
    fun clamp(x: Float): Float = x.coerceIn(0f, 1f)
    fun lerp(a: Float, b: Float, u: Float): Float = a + (b - a) * u

    fun ease(name: String, x: Float): Float = when (name.lowercase()) {
        "linear" -> clamp(x)
        "outexpo" -> outExpo(x)
        "backout" -> backOut(x)
        else -> inOut(x)
    }

    fun inOut(x: Float): Float {
        val t = clamp(x)
        return t * t * (3f - 2f * t)
    }

    fun outExpo(x: Float): Float {
        val t = clamp(x)
        return if (t >= 1f) 1f else 1f - 2f.pow(-10f * t)
    }

    fun backOut(x: Float): Float {
        val t = clamp(x)
        val c1 = 1.70158f
        val c3 = c1 + 1f
        return 1f + c3 * (t - 1f).pow(3) + c1 * (t - 1f).pow(2)
    }
}
