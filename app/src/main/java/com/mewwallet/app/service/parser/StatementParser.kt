package com.mewwallet.app.service.parser

import com.mewwallet.app.domain.model.BANGKOK
import com.mewwallet.app.domain.model.Money
import com.mewwallet.app.domain.model.ThaiDates
import com.mewwallet.app.domain.model.TxType
import com.mewwallet.app.domain.model.thaiDigitsToArabic
import com.mewwallet.app.domain.model.toMillis
import java.time.LocalDate
import java.time.LocalTime

enum class Field { DATE, TIME, DESCRIPTION, MONEY_IN, MONEY_OUT, SIGNED_AMOUNT, BALANCE }

data class StatementRow(val line: Int, val type: TxType, val amountSatang: Long, val time: Long, val hasTime: Boolean, val description: String, val balance: Long?)
data class StatementResult(val rows: List<StatementRow>, val unreadable: List<Int>)

object StatementParser {
    private val words = mapOf(
        Field.DATE to listOf("วันที่", "วัน/เดือน", "date"),
        Field.TIME to listOf("เวลา", "time"),
        Field.DESCRIPTION to listOf("รายละเอียด", "รายการ", "คำอธิบาย", "description", "detail", "particular", "transaction"),
        Field.MONEY_IN to listOf("เงินเข้า", "ฝาก", "รับ", "deposit", "credit", "money in"),
        Field.MONEY_OUT to listOf("เงินออก", "ถอน", "จ่าย", "withdraw", "debit", "money out"),
        Field.BALANCE to listOf("คงเหลือ", "balance"),
        Field.SIGNED_AMOUNT to listOf("จำนวนเงิน", "amount"),
    )

    /** Looks for the header line; bank files often start with several address lines. */
    fun guess(rows: List<List<String>>): Pair<Int, Map<Field, Int>> {
        var best = 0 to emptyMap<Field, Int>()
        rows.take(40).forEachIndexed { i, row ->
            val m = linkedMapOf<Field, Int>()
            for ((f, ks) in words) row.indices.firstOrNull { c -> c !in m.values && ks.any { row[c].contains(it, true) } }?.let { m[f] = it }
            if (Field.MONEY_IN in m && Field.MONEY_OUT in m) m.remove(Field.SIGNED_AMOUNT)
            if (Field.DATE in m && m.size > best.second.size) best = i to m
        }
        return best
    }

    fun read(rows: List<List<String>>, headerIndex: Int, map: Map<Field, Int>, today: LocalDate = LocalDate.now(BANGKOK)): StatementResult {
        val ok = mutableListOf<StatementRow>(); val bad = mutableListOf<Int>()
        for (i in headerIndex + 1 until rows.size) {
            val row = rows[i]
            fun cell(f: Field) = map[f]?.let { row.getOrNull(it) }?.trim().orEmpty()
            val money = listOf(Field.MONEY_IN, Field.MONEY_OUT, Field.SIGNED_AMOUNT).associateWith { amount(cell(it)) }
            if (cell(Field.DATE).isEmpty() && money.values.all { it == null || it == 0L }) continue
            val date = date(cell(Field.DATE), today)
            val inn = money[Field.MONEY_IN]?.takeIf { it != 0L }; val out = money[Field.MONEY_OUT]?.takeIf { it != 0L }; val signed = money[Field.SIGNED_AMOUNT]?.takeIf { it != 0L }
            val balance = amount(cell(Field.BALANCE))
            val pick: Pair<TxType, Long>? = when {
                inn != null && out == null -> TxType.INCOME to kotlin.math.abs(inn)
                out != null && inn == null -> TxType.EXPENSE to kotlin.math.abs(out)
                inn == null && out == null && signed != null -> (if (signed > 0) TxType.INCOME else TxType.EXPENSE) to kotlin.math.abs(signed)
                else -> null
            }
            if (date == null || pick == null) {
                // "Balance brought forward" has a balance but no movement; that is not an error.
                if (!(money.values.all { it == null || it == 0L } && balance != null)) bad += i + 1
                continue
            }
            val time = time(cell(Field.TIME)) ?: ThaiDates.findTime(cell(Field.DATE))
            ok += StatementRow(i + 1, pick.first, pick.second, date.atTime(time ?: LocalTime.NOON).toMillis(), time != null, cell(Field.DESCRIPTION), balance)
        }
        return StatementResult(ok, bad)
    }

    private fun amount(s: String): Long? {
        if (s.isBlank() || s == "-") return null
        val t = s.replace(" ", "").replace('−', '-')
        val neg = (t.startsWith("(") && t.endsWith(")")) || t.endsWith("-")
        val v = Money.parse(t.trim('(', ')').removeSuffix("-")) ?: spreadsheetNumber(t) ?: return null
        return if (neg) -kotlin.math.abs(v) else v
    }

    /** Spreadsheets store 350.1 as 350.10000000000002; round only when it is really that artefact. */
    private fun spreadsheetNumber(s: String): Long? {
        if (!Regex("-?\\d+(\\.\\d+)?([Ee][+-]?\\d+)?").matches(s)) return null
        val v = s.toBigDecimalOrNull()?.movePointRight(2) ?: return null
        val r = v.setScale(0, java.math.RoundingMode.HALF_UP)
        return if ((v - r).abs() < "0.0001".toBigDecimal() && r.abs() < Money.MAX_SATANG.toBigDecimal()) r.toLong() else null
    }

    private fun date(s: String, today: LocalDate): LocalDate? {
        s.toDoubleOrNull()?.let { if (it >= 20000 && it < 80000) return LocalDate.of(1899, 12, 30).plusDays(it.toLong()) }
        return ThaiDates.findDate(s, today)
    }

    private fun time(s: String): LocalTime? {
        s.toDoubleOrNull()?.let { if (it >= 0 && it < 1 && '.' in s) return LocalTime.ofSecondOfDay((it * 86400).toLong().coerceAtMost(86399)) }
        return ThaiDates.findTime(s)
    }

    /**
     * Text PDFs lose their columns. A line counts only if it starts with a date and ends with amount + balance,
     * and the direction is taken from how the balance moved. Lines that do not add up are reported, not guessed.
     */
    fun readPdfText(text: String, today: LocalDate = LocalDate.now(BANGKOK)): StatementResult {
        val money = Regex("(?<![\\d,.])-?(?:\\d{1,3}(?:,\\d{3})+|\\d+)\\.\\d{2}(?!\\d)")
        val start = Regex("^\\s*(\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}|\\d{4}-\\d{2}-\\d{2}|\\d{1,2}\\s+[A-Za-zก-๙.]{3,10}\\s+\\d{2,4})")
        val ok = mutableListOf<StatementRow>(); val bad = mutableListOf<Int>(); var last: Long? = null
        thaiDigitsToArabic(text).lines().forEachIndexed { i, line ->
            val nums = money.findAll(line).toList()
            val head = start.find(line)
            if (nums.isEmpty()) return@forEachIndexed
            val balance = Money.parse(nums.last().value)
            val before = last
            if (head == null) { if (nums.size == 1 && Regex("ยกมา|brought forward|opening", RegexOption.IGNORE_CASE).containsMatchIn(line)) last = balance; return@forEachIndexed }
            if (nums.size == 1) { if (Regex("ยกมา|brought forward|opening", RegexOption.IGNORE_CASE).containsMatchIn(line)) last = balance else bad += i + 1; return@forEachIndexed }
            val amt = Money.parse(nums[nums.size - 2].value)?.let { kotlin.math.abs(it) }
            val date = ThaiDates.findDate(head.value, today)
            val type = if (before == null || balance == null || amt == null) null else when (balance - before) { amt -> TxType.INCOME; -amt -> TxType.EXPENSE; else -> null }
            last = balance
            if (amt == null || amt == 0L || date == null || type == null) { bad += i + 1; return@forEachIndexed }
            val rest = line.substring(head.range.last + 1)
            val time = ThaiDates.findTime(rest)
            val desc = money.replace(rest, " ").replace(Regex("\\b\\d{1,2}:\\d{2}(:\\d{2})?\\b"), " ").replace(Regex("\\s+"), " ").trim()
            ok += StatementRow(i + 1, type, amt, date.atTime(time ?: LocalTime.NOON).toMillis(), time != null, desc, balance)
        }
        return StatementResult(ok, bad)
    }
}
