package com.pouya.povia.utils

import java.util.Calendar

/** Persian number words ("بیست و پنج") and digits found inside a token list. */
object NumberWords {
    data class Num(val value: Int, val start: Int, val end: Int)

    private val units = mapOf(
        "صفر" to 0, "یک" to 1, "یه" to 1, "دو" to 2, "سه" to 3, "چهار" to 4, "پنج" to 5,
        "شش" to 6, "شیش" to 6, "هفت" to 7, "هشت" to 8, "نه" to 9, "ده" to 10, "یازده" to 11,
        "دوازده" to 12, "سیزده" to 13, "چهارده" to 14, "پانزده" to 15, "شانزده" to 16,
        "هفده" to 17, "هجده" to 18, "نوزده" to 19
    )
    private val tens = mapOf(
        "بیست" to 20, "سی" to 30, "چهل" to 40, "پنجاه" to 50, "شصت" to 60,
        "هفتاد" to 70, "هشتاد" to 80, "نود" to 90
    )

    fun extract(tokens: List<String>): List<Num> {
        val out = mutableListOf<Num>()
        var i = 0
        while (i < tokens.size) {
            val t = tokens[i]
            val digits = t.toIntOrNull()
            val ten = tens[t]
            val unit = units[t]
            when {
                digits != null -> { out += Num(digits, i, i); i++ }
                ten != null -> {
                    val u = if (i + 2 < tokens.size && tokens[i + 1] == "و") units[tokens[i + 2]] else null
                    if (u != null && u in 1..9) { out += Num(ten + u, i, i + 2); i += 3 }
                    else { out += Num(ten, i, i); i++ }
                }
                unit != null -> { out += Num(unit, i, i); i++ }
                else -> i++
            }
        }
        return out
    }
}

object DateText {
    private val months = listOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
    )
    private val days = mapOf(
        Calendar.SATURDAY to "شنبه", Calendar.SUNDAY to "یکشنبه", Calendar.MONDAY to "دوشنبه",
        Calendar.TUESDAY to "سه‌شنبه", Calendar.WEDNESDAY to "چهارشنبه",
        Calendar.THURSDAY to "پنجشنبه", Calendar.FRIDAY to "جمعه"
    )

    fun jalali(gy0: Int, gm: Int, gd: Int): Triple<Int, Int, Int> {
        val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        var jy = if (gy0 <= 1600) 0 else 979
        val gy = gy0 - if (gy0 <= 1600) 621 else 1600
        val gy2 = if (gm > 2) gy + 1 else gy
        var d = 365 * gy + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400 - 80 + gd + gdm[gm - 1]
        jy += 33 * (d / 12053)
        d %= 12053
        jy += 4 * (d / 1461)
        d %= 1461
        if (d > 365) {
            jy += (d - 1) / 365
            d = (d - 1) % 365
        }
        val jm = if (d < 186) 1 + d / 31 else 7 + (d - 186) / 30
        val jd = 1 + if (d < 186) d % 31 else (d - 186) % 30
        return Triple(jy, jm, jd)
    }

    fun todayFa(): String {
        val c = Calendar.getInstance()
        val (jy, jm, jd) = jalali(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
        return "امروز ${days[c.get(Calendar.DAY_OF_WEEK)]} $jd ${months[jm - 1]} $jy است."
    }

    fun nowFa(): String {
        val c = Calendar.getInstance()
        val h = c.get(Calendar.HOUR_OF_DAY)
        val m = c.get(Calendar.MINUTE)
        return if (m == 0) "ساعت $h است." else "ساعت $h و $m دقیقه است."
    }
}

/** Tiny arithmetic evaluator: + - * / and parentheses. */
object Calc {
    fun eval(expr: String): Double? = try {
        val p = Parser(expr.replace(" ", ""))
        val v = p.expr()
        if (p.atEnd()) v else null
    } catch (e: Exception) {
        null
    }

    private class Parser(val s: String) {
        var i = 0
        fun atEnd() = i >= s.length
        fun expr(): Double {
            var v = term()
            while (i < s.length && (s[i] == '+' || s[i] == '-')) {
                val op = s[i++]
                val r = term()
                v = if (op == '+') v + r else v - r
            }
            return v
        }
        fun term(): Double {
            var v = factor()
            while (i < s.length && (s[i] == '*' || s[i] == '/')) {
                val op = s[i++]
                val r = factor()
                v = if (op == '*') v * r else v / r
            }
            return v
        }
        fun factor(): Double {
            if (i < s.length && s[i] == '-') { i++; return -factor() }
            if (i < s.length && s[i] == '(') {
                i++
                val v = expr()
                if (i < s.length && s[i] == ')') i++
                return v
            }
            val st = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            return s.substring(st, i).toDouble()
        }
    }
}
