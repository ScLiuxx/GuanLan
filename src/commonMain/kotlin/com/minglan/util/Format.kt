package com.minglan.util

import kotlin.math.abs

private fun pow10Long(n: Int): Long {
    var r = 1L
    repeat(n.coerceIn(0, 8)) { r *= 10L }
    return r
}

private fun groupThousands(digits: String): String {
    val sb = StringBuilder()
    val len = digits.length
    for (i in 0 until len) {
        if (i > 0 && (len - i) % 3 == 0) sb.append(',')
        sb.append(digits[i])
    }
    return sb.toString()
}

fun Double.fixed(decimals: Int = 2, grouping: Boolean = true): String {
    if (isNaN() || isInfinite()) return "--"
    val d = decimals.coerceIn(0, 6)
    val neg = this < -1e-12
    val absV = if (this < 0) -this else this
    val factor = pow10Long(d)
    val scaled = (absV * factor + 0.5).toLong()
    val intPart = scaled / factor
    val fracPart = scaled % factor
    val intStr = if (grouping) groupThousands(intPart.toString()) else intPart.toString()
    val prefix = if (neg && (intPart != 0L || fracPart != 0L)) "-" else ""
    if (d == 0) return prefix + intStr
    val fracStr = fracPart.toString().padStart(d, '0')
    return "$prefix$intStr.$fracStr"
}

fun Double.roundTo(decimals: Int = 2): Double {
    if (isNaN() || isInfinite()) return this
    val factor = pow10Long(decimals)
    return ((this * factor + if (this >= 0) 0.5 else -0.5).toLong()) / factor.toDouble()
}

fun formatPct(v: Double, decimals: Int = 2, plus: Boolean = true): String {
    val sign = if (v > 0.0001 && plus) "+" else ""
    return "$sign${v.fixed(decimals, grouping = false)}%"
}

fun formatSignedNum(v: Double, decimals: Int = 2): String {
    val sign = if (v > 0.000001) "+" else ""
    return "$sign${v.fixed(decimals)}"
}

fun formatCny(v: Double, plus: Boolean = false): String {
    val sign = if (v > 0.005 && plus) "+¥" else if (v < -0.005) "-¥" else "¥"
    return sign + abs(v).fixed(2)
}

fun formatLocalMoney(v: Double, symbol: String, plus: Boolean = false): String {
    val sign = if (v > 0.0001 && plus) "+$symbol" else if (v < -0.0001) "-$symbol" else symbol
    return sign + abs(v).fixed(2)
}

fun formatCompactCn(v: Double, decimals: Int = 2): String {
    val neg = v < 0
    val a = abs(v)
    val body = when {
        a >= 1e12 -> (a / 1e12).fixed(decimals, false) + "万亿"
        a >= 1e8 -> (a / 1e8).fixed(decimals, false) + "亿"
        a >= 1e4 -> (a / 1e4).fixed(decimals, false) + "万"
        else -> a.fixed(0, true)
    }
    return (if (neg) "-" else "") + body
}

fun formatQty(qty: Double, isAshare: Boolean): String {
    val unitValue = if (isAshare) qty / 100.0 else qty
    val a = abs(unitValue)
    val unit = if (isAshare) "手" else ""
    return when {
        a >= 1e8 -> (unitValue / 1e8).fixed(2, false) + "亿$unit"
        a >= 1e4 -> (unitValue / 1e4).fixed(1, false) + "万$unit"
        else -> unitValue.fixed(0) + (if (isAshare) "手" else "股")
    }
}

fun tradingTimeLabel(minuteIndex: Int): String {
    val idx = minuteIndex.coerceIn(0, 241)
    val minutes = if (idx <= 120) {
        9 * 60 + 30 + idx
    } else {
        13 * 60 + (idx - 121)
    }
    val h = minutes / 60
    val m = minutes % 60
    return "${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}"
}

private val monthDays = listOf(0, 31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)

private fun isLeap(year: Int): Boolean = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0

fun formatTradeDate(year: Int, month: Int, day: Int): String =
    "${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"

fun formatTradeDate(month: Int, day: Int): String =
    "${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"

fun nextCalendarDate(year: Int, month: Int, day: Int): Triple<Int, Int, Int> {
    var y = year
    var m = month
    var d = day + 1
    val maxD = monthDays[m] + if (m == 2 && isLeap(y)) 1 else 0
    if (d > maxD) {
        d = 1
        m += 1
        if (m > 12) {
            m = 1
            y += 1
        }
    }
    return Triple(y, m, d)
}
