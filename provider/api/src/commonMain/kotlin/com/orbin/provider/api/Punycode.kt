package com.orbin.provider.api

/**
 * RFC 3492 Punycode, encode only: turns an internationalised domain label into the ASCII form DNS
 * uses (`bücher` → `xn--bcher-kva`). Only what [SiteAddress] needs; it does not apply the full
 * IDNA mapping tables, so callers lowercase first and treat odd input as invalid elsewhere.
 */
internal object Punycode {
    /** The `xn--` form of [label], or [label] unchanged when it is already ASCII. Null if it cannot be encoded. */
    fun toAsciiLabel(label: String): String? {
        if (label.all { it.code < ASCII_LIMIT }) return label
        val codePoints = label.toCodePoints() ?: return null
        return encode(codePoints)?.let { "xn--$it" }
    }

    private fun String.toCodePoints(): IntArray? {
        val out = ArrayList<Int>(length)
        var i = 0
        while (i < length) {
            val c = this[i]
            if (c.isHighSurrogate()) {
                val low = getOrNull(i + 1)?.takeIf { it.isLowSurrogate() } ?: return null
                out +=
                    ((c.code - HIGH_SURROGATE_START) shl SURROGATE_SHIFT) + (low.code - LOW_SURROGATE_START) +
                    SUPPLEMENTARY_START
                i += 2
            } else {
                if (c.isLowSurrogate()) return null
                out += c.code
                i++
            }
        }
        return out.toIntArray()
    }

    @Suppress("LoopWithTooManyJumpStatements", "NestedBlockDepth", "CyclomaticComplexMethod")
    private fun encode(input: IntArray): String? {
        val output = StringBuilder()
        for (cp in input) if (cp < ASCII_LIMIT) output.append(cp.toChar())
        val basicCount = output.length
        var handled = basicCount
        if (basicCount > 0) output.append('-')
        var n = INITIAL_N
        var delta = 0L
        var bias = INITIAL_BIAS
        while (handled < input.size) {
            val m = input.filter { it >= n }.minOrNull() ?: return null
            delta += (m - n).toLong() * (handled + 1)
            if (delta > Int.MAX_VALUE) return null
            n = m
            for (cp in input) {
                if (cp < n) delta++
                if (cp == n) {
                    var q = delta
                    var k = BASE
                    while (true) {
                        val t = threshold(k, bias)
                        if (q < t) break
                        output.append(digit((t + (q - t) % (BASE - t)).toInt()))
                        q = (q - t) / (BASE - t)
                        k += BASE
                    }
                    output.append(digit(q.toInt()))
                    bias = adapt(delta, handled + 1, handled == basicCount)
                    delta = 0
                    handled++
                }
            }
            delta++
            n++
        }
        return output.toString()
    }

    private fun threshold(
        k: Int,
        bias: Int,
    ): Long =
        when {
            k <= bias -> T_MIN.toLong()
            k >= bias + T_MAX -> T_MAX.toLong()
            else -> (k - bias).toLong()
        }

    private fun adapt(
        delta: Long,
        points: Int,
        first: Boolean,
    ): Int {
        var d = if (first) delta / DAMP else delta / 2
        d += d / points
        var k = 0
        while (d > ((BASE - T_MIN) * T_MAX) / 2) {
            d /= BASE - T_MIN
            k += BASE
        }
        return (k + (BASE - T_MIN + 1) * d / (d + SKEW)).toInt()
    }

    private fun digit(d: Int): Char = if (d < LETTERS) 'a' + d else '0' + (d - LETTERS)

    private const val ASCII_LIMIT = 0x80
    private const val BASE = 36
    private const val T_MIN = 1
    private const val T_MAX = 26
    private const val SKEW = 38
    private const val DAMP = 700
    private const val INITIAL_BIAS = 72
    private const val INITIAL_N = 128
    private const val LETTERS = 26
    private const val HIGH_SURROGATE_START = 0xD800
    private const val LOW_SURROGATE_START = 0xDC00
    private const val SUPPLEMENTARY_START = 0x10000
    private const val SURROGATE_SHIFT = 10
}
