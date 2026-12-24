package com.mewwallet.app.domain.model

import java.math.BigDecimal
import java.math.RoundingMode

/** All money in the app is a [Long] number of satang. Never Float or Double. */
object Money {
    const val MAX_SATANG = 99_999_999_999_99L

    /** Parses "1,500.00", "฿350", "20" ... Returns null for anything that is not exactly an amount. */
    fun parse(raw: String): Long? {
        val s = thaiDigitsToArabic(raw).replace(Regex("[฿\\s]|บาท|THB|Baht", RegexOption.IGNORE_CASE), "")
        if (!Regex("[+-]?(\\d{1,3}(,\\d{3})+|\\d+)(\\.\\d{1,2})?").matches(s)) return null
        val v = BigDecimal(s.replace(",", "").removePrefix("+")).movePointRight(2).setScale(0, RoundingMode.UNNECESSARY)
        if (v.abs() > BigDecimal(MAX_SATANG)) return null
        return v.toLong()
    }

    /** 150000 -> "1,500.00" */
    fun format(satang: Long): String {
        val sign = if (satang < 0) "-" else ""
        val abs = kotlin.math.abs(satang)
        val baht = (abs / 100).toString().reversed().chunked(3).joinToString(",").reversed()
        return "$sign$baht.${(abs % 100).toString().padStart(2, '0')}"
    }

    fun formatBaht(satang: Long): String = if (satang < 0) "-฿" + format(-satang) else "฿" + format(satang)

    /** Plain value for CSV and spreadsheets: "1500.00" */
    fun plain(satang: Long): String = BigDecimal(satang).movePointLeft(2).setScale(2).toPlainString()
}

fun thaiDigitsToArabic(s: String): String =
    buildString(s.length) { s.forEach { append(if (it in '๐'..'๙') '0' + (it - '๐') else it) } }
