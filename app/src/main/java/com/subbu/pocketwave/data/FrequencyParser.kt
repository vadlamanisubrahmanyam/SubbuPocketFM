package com.subbu.pocketwave.data

import kotlin.math.roundToInt

data class Tuned(val band: Band, val khz: Int)

/**
 * Finds a station's on-air band and frequency from its name and tags
 * ("Radio City 91.1 FM", "AIR 1017 kHz", "WRMI 9.955 MHz"), and parses what the
 * user types in search ("90.4", "1017 khz", "sw 9.41").
 */
object FrequencyParser {
    private val opts = setOf(RegexOption.IGNORE_CASE)
    private val fmDecimal = Regex("""(?<![\d.,])(8[7-9]|9\d|10[0-8])[.,](\d{1,2})(?![\d.,])""")
    private val fmWhole = Regex("""(?<![\d.,])(8[7-9]|9\d|10[0-8])\s?(?:fm|mhz)\b""", opts)
    private val khzWord = Regex("""(?<![\d.,])(\d{3,5})\s?(?:khz|am|mw|lw)\b""", opts)
    private val mhzWord = Regex("""(?<![\d.,])(\d{1,2}[.,]\d{1,3})\s?mhz\b""", opts)
    private val query = Regex("""^\s*(fm|am|mw|sw|lw)?\s*(\d{1,5}(?:[.,]\d{1,3})?)\s*(mhz|khz|fm|am)?\s*$""", opts)

    fun classifyKhz(khz: Int): Tuned? = when (khz) {
        in 148..283 -> Tuned(Band.LW, khz)
        in 520..1710 -> Tuned(Band.MW, khz)
        in 2300..26100 -> Tuned(Band.SW, khz)
        in 87500..108000 -> Tuned(Band.FM, khz)
        else -> null
    }

    private fun fmFrom(whole: String, frac: String): Int {
        val f = when (frac.length) {
            1 -> frac.toInt() * 100
            else -> frac.take(2).toInt() * 10
        }
        return whole.toInt() * 1000 + f
    }

    fun fromStation(name: String, tags: String): Tuned? {
        for (text in listOf(name, tags)) {
            khzWord.find(text)?.let { m -> classifyKhz(m.groupValues[1].toInt())?.let { return it } }
            mhzWord.find(text)?.let { m ->
                val khz = (m.groupValues[1].replace(',', '.').toDouble() * 1000).roundToInt()
                classifyKhz(khz)?.let { return it }
            }
            fmDecimal.find(text)?.let { m ->
                val khz = fmFrom(m.groupValues[1], m.groupValues[2])
                if (khz in 87500..108000) return Tuned(Band.FM, khz)
            }
            fmWhole.find(text)?.let { m ->
                val khz = m.groupValues[1].toInt() * 1000
                if (khz in 87500..108000) return Tuned(Band.FM, khz)
            }
        }
        return null
    }

    /** Returns null when the text is not a frequency, so it is treated as a name search. */
    fun fromQuery(text: String): Tuned? {
        val m = query.matchEntire(text) ?: return null
        val prefix = m.groupValues[1].lowercase()
        val numText = m.groupValues[2].replace(',', '.')
        val unit = m.groupValues[3].lowercase()
        val num = numText.toDoubleOrNull() ?: return null
        val hasDecimal = numText.contains('.')

        if (unit == "khz") return classifyKhz(num.roundToInt())
        if (unit == "mhz" || unit == "fm") {
            val khz = (num * 1000).roundToInt()
            return classifyKhz(khz)
        }
        when (prefix) {
            "fm" -> return (num * 1000).roundToInt().takeIf { it in 87500..108000 }?.let { Tuned(Band.FM, it) }
            "am", "mw" -> return num.roundToInt().takeIf { it in 520..1710 }?.let { Tuned(Band.MW, it) }
            "lw" -> return num.roundToInt().takeIf { it in 148..283 }?.let { Tuned(Band.LW, it) }
            "sw" -> {
                val khz = if (num < 30) (num * 1000).roundToInt() else num.roundToInt()
                return khz.takeIf { it in 2300..26100 }?.let { Tuned(Band.SW, it) }
            }
        }
        if (unit == "am") return num.roundToInt().takeIf { it in 520..1710 }?.let { Tuned(Band.MW, it) }
        if (hasDecimal) {
            if (num in 87.5..108.0) return Tuned(Band.FM, (num * 1000).roundToInt())
            if (num in 2.3..26.1) return Tuned(Band.SW, (num * 1000).roundToInt())
            return null
        }
        val whole = num.roundToInt()
        return when (whole) {
            in 87..108 -> Tuned(Band.FM, whole * 1000)
            else -> classifyKhz(whole)
        }
    }
}
