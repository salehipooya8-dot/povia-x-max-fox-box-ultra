package com.pouya.povia.utils

object TextUtils {
    /** Normalizes Persian/Arabic variants, digits, punctuation and half-spaces. */
    fun normalize(input: String): String {
        val sb = StringBuilder()
        for (ch in input.lowercase()) {
            when (ch) {
                'ي', 'ى' -> sb.append('ی')
                'ك' -> sb.append('ک')
                'آ' -> sb.append('ا')
                'ة' -> sb.append('ه')
                '\u200c', '\u200f', '\u200e', '\u200d' -> sb.append(' ')
                '\u0640' -> {}
                in '\u064B'..'\u065F' -> {}
                '،', '؛', '؟', '.', ',', '!', '?', '"', '\'', '«', '»', '(', ')', '…', '-', '_', ':', ';' -> sb.append(' ')
                in '۰'..'۹' -> sb.append('0' + (ch - '۰'))
                in '٠'..'٩' -> sb.append('0' + (ch - '٠'))
                else -> sb.append(ch)
            }
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    private val cache = HashMap<String, String>()

    /** Normalized keyword without spaces (for matching against compact text). */
    fun key(word: String): String = cache.getOrPut(word) { normalize(word).replace(" ", "") }

    fun containsWord(text: String, word: String): Boolean = " $text ".contains(" $word ")

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            prev = cur
        }
        return prev[b.length]
    }
}
