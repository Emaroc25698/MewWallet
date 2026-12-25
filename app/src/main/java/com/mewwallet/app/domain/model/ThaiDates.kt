package com.mewwallet.app.domain.model

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

val BANGKOK: ZoneId = ZoneId.of("Asia/Bangkok")

fun Long.toBangkok(): LocalDateTime = Instant.ofEpochMilli(this).atZone(BANGKOK).toLocalDateTime()
fun LocalDateTime.toMillis(): Long = atZone(BANGKOK).toInstant().toEpochMilli()
fun LocalDate.startMillis(): Long = atStartOfDay().toMillis()
fun YearMonth.range(): LongRange = atDay(1).startMillis() until plusMonths(1).atDay(1).startMillis()

object ThaiDates {
    private val full = listOf("มกราคม", "กุมภาพันธ์", "มีนาคม", "เมษายน", "พฤษภาคม", "มิถุนายน", "กรกฎาคม",
        "สิงหาคม", "กันยายน", "ตุลาคม", "พฤศจิกายน", "ธันวาคม")
    private val short = listOf("ม.ค.", "ก.พ.", "มี.ค.", "เม.ย.", "พ.ค.", "มิ.ย.", "ก.ค.", "ส.ค.", "ก.ย.", "ต.ค.", "พ.ย.", "ธ.ค.")
    private val eng = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val engFull = listOf("January", "February", "March", "April", "May", "June", "July", "August",
        "September", "October", "November", "December")

    fun monthName(m: Int, thai: Boolean = true) = if (thai) full[m - 1] else engFull[m - 1]
    fun shortMonth(m: Int, thai: Boolean = true) = if (thai) short[m - 1] else engFull[m - 1].take(3)

    fun format(d: LocalDate, thai: Boolean = true): String =
        "${d.dayOfMonth} ${shortMonth(d.monthValue, thai)} ${if (thai) d.year + 543 else d.year}"

    fun formatTime(t: LocalTime): String = "%02d:%02d".format(java.util.Locale.ROOT, t.hour, t.minute)

    /**
     * Converts a printed year to CE. Four digits above 2400 are Buddhist Era. For two digits the reading that
     * lands closest to [today] wins ("68" is 2568 BE = 2025, "25" is 2025 CE).
     */
    fun resolveYear(raw: Int, today: LocalDate): Int? = when {
        raw >= 2400 -> raw - 543
        raw >= 1900 -> raw
        raw in 0..99 -> listOf(2500 + raw - 543, 2000 + raw).minByOrNull { kotlin.math.abs(it - today.year) }
        else -> null
    }?.takeIf { it in 1990..2200 }

    /** First plausible date in [text], or null. Never guesses a missing part. */
    fun findDate(text: String, today: LocalDate = LocalDate.now(BANGKOK)): LocalDate? {
        // OCR reads the dots in "ธ.ค." as commas or middle dots.
        val s = thaiDigitsToArabic(text).replace(Regex("(?<=[ก-๙])[,·•]"), ".")
        Regex("(?<!\\d)(\\d{4})-(\\d{2})-(\\d{2})(?!\\d)").find(s)?.let { m ->
            val (y, mo, d) = m.destructured
            build(resolveYear(y.toInt(), today), mo.toInt(), d.toInt())?.let { return it }
        }
        for (m in Regex("(?<!\\d)(\\d{1,2})\\s*([ก-๙.\\s]{3,14}?|[A-Za-z]{3,9}\\.?)[\\s,]*(\\d{4}|\\d{2})(?!\\d)").findAll(s)) {
            val month = monthOf(m.groupValues[2]) ?: continue
            build(resolveYear(m.groupValues[3].toInt(), today), month, m.groupValues[1].toInt())?.let { return it }
        }
        for (m in Regex("(?<![\\d/.-])(\\d{1,2})[/-](\\d{1,2})[/-](\\d{4}|\\d{2})(?!\\d)").findAll(s)) {
            val (d, mo, y) = m.destructured
            build(resolveYear(y.toInt(), today), mo.toInt(), d.toInt())?.let { return it }
        }
        return null
    }

    fun findTime(text: String): LocalTime? {
        val s = thaiDigitsToArabic(text)
        val m = Regex("(?<![\\d:.,])([01]?\\d|2[0-3])\\s?:\\s?([0-5]\\d)(?:\\s?:\\s?([0-5]\\d))?(?![\\d:])").find(s)
            ?: Regex("(?<![\\d:.,])([01]?\\d|2[0-3])\\.([0-5]\\d)()\\s*น\\.").find(s) ?: return null
        var h = m.groupValues[1].toInt()
        val tail = s.substring(m.range.last + 1).trimStart().take(2).uppercase()
        if (tail == "PM" && h < 12) h += 12
        if (tail == "AM" && h == 12) h = 0
        return LocalTime.of(h, m.groupValues[2].toInt(), m.groupValues[3].toIntOrNull() ?: 0)
    }

    private fun monthOf(raw: String): Int? {
        val latin = raw.trim().lowercase()
        if (latin.firstOrNull() in 'a'..'z') return eng.indexOf(latin.take(3)).takeIf { it >= 0 }?.plus(1)
        // OCR often drops the dots or inserts spaces between Thai letters.
        val k = raw.replace(Regex("[.\\s]"), "")
        full.indexOfFirst { it == k }.let { if (it >= 0) return it + 1 }
        short.indexOfFirst { it.replace(".", "") == k }.let { if (it >= 0) return it + 1 }
        // A full month name with one or two misread letters is accepted only when a single month fits.
        // Short forms are not: "ม.ค." and "มี.ค." are too close to guess between.
        if (k.length >= 5) full.filter { distance(it, k) <= 2 }.singleOrNull()?.let { return full.indexOf(it) + 1 }
        return null
    }

    private fun distance(a: String, b: String): Int {
        var row = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val next = IntArray(b.length + 1); next[0] = i
            for (j in 1..b.length) next[j] = minOf(row[j] + 1, next[j - 1] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            row = next
        }
        return row[b.length]
    }

    /** Some references start with the day itself (20261224...). Used only when no date could be read. */
    fun fromReference(ref: String?, today: LocalDate = LocalDate.now(BANGKOK)): LocalDate? {
        val m = Regex("^(20\\d{2})(\\d{2})(\\d{2})\\d{4,}").find(ref ?: return null) ?: return null
        val (y, mo, d) = m.destructured
        return build(y.toInt(), mo.toInt(), d.toInt())?.takeIf { it <= today && it >= today.minusYears(2) }
    }

    private operator fun CharRange.contains(c: Char?): Boolean = c != null && c >= first && c <= last

    private fun build(y: Int?, m: Int, d: Int): LocalDate? =
        try { if (y == null) null else LocalDate.of(y, m, d) } catch (_: DateTimeException) { null }
}
