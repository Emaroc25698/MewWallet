package com.mewwallet.app.domain.usecase

import com.mewwallet.app.data.entity.AccountEntity
import com.mewwallet.app.data.entity.BudgetEntity
import com.mewwallet.app.data.entity.RecurringExpenseEntity
import com.mewwallet.app.data.entity.SavingsContributionEntity
import com.mewwallet.app.data.entity.SavingsGoalEntity
import com.mewwallet.app.data.entity.TransactionEntity
import com.mewwallet.app.domain.model.Frequency
import com.mewwallet.app.domain.model.TxSource
import com.mewwallet.app.domain.model.TxStatus
import com.mewwallet.app.domain.model.TxType
import com.mewwallet.app.domain.model.range
import com.mewwallet.app.domain.model.startMillis
import com.mewwallet.app.domain.model.toBangkok
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

data class Totals(val income: Long, val expense: Long) {
    val net get() = income - expense
    /** Percent of income kept. Null when there was no income. */
    val savingRate: Int? get() = if (income <= 0) null else ((net * 100) / income).toInt()
}

data class NetWorth(val assets: Long, val debt: Long) { val net get() = assets - debt }

object Ledger {
    fun counted(txs: List<TransactionEntity>) = txs.filter { it.status == TxStatus.CONFIRMED && it.type != null }

    /** Balance = opening + in - out. Transfers move money between two accounts and never change the total. */
    fun balances(accounts: List<AccountEntity>, txs: List<TransactionEntity>): Map<Long, Long> {
        val m = accounts.associate { it.id to it.openingSatang }.toMutableMap()
        fun add(id: Long?, v: Long) { if (id != null && id in m) m[id] = m.getValue(id) + v }
        for (t in counted(txs)) when (t.type) {
            TxType.INCOME -> add(t.accountId, t.amountSatang)
            TxType.EXPENSE -> add(t.accountId, -t.amountSatang)
            TxType.TRANSFER -> { add(t.accountId, -t.amountSatang); add(t.destinationAccountId, t.amountSatang) }
            null -> Unit
        }
        return m
    }

    /** Card balances below zero are debt. An overpaid card counts as an asset. */
    fun netWorth(accounts: List<AccountEntity>, balances: Map<Long, Long>): NetWorth {
        var assets = 0L; var debt = 0L
        for (a in accounts) {
            val b = balances[a.id] ?: 0
            if (a.type.isLiability && b < 0) debt += -b else assets += b
        }
        return NetWorth(assets, debt)
    }

    fun totals(txs: List<TransactionEntity>, range: LongRange): Totals {
        var i = 0L; var e = 0L
        for (t in counted(txs)) if (t.transactionTime in range) when (t.type) {
            TxType.INCOME -> i += t.amountSatang
            TxType.EXPENSE -> e += t.amountSatang
            else -> Unit
        }
        return Totals(i, e)
    }

    fun validate(t: TransactionEntity): String? = when {
        t.amountSatang <= 0 -> "amount"
        t.type == null -> "type"
        t.accountId == null -> "account"
        t.type == TxType.TRANSFER && (t.destinationAccountId == null || t.destinationAccountId == t.accountId) -> "destination"
        else -> null
    }
}

data class BudgetState(val budget: BudgetEntity, val spent: Long) {
    val remaining get() = budget.limitSatang - spent
    val percent: Int get() = if (budget.limitSatang <= 0) 0 else (spent * 100 / budget.limitSatang).coerceAtMost(9999).toInt()
    val thresholds: List<Int> get() = Budgets.parseThresholds(budget.thresholds)
    val reached: Int? get() = thresholds.lastOrNull { percent >= it }
}

object Budgets {
    fun parseThresholds(s: String): List<Int> = s.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..200 }.distinct().sorted()

    fun states(budgets: List<BudgetEntity>, txs: List<TransactionEntity>, month: YearMonth): List<BudgetState> {
        val r = month.range()
        val out = Ledger.counted(txs).filter { it.type == TxType.EXPENSE && it.transactionTime in r }
        val by = out.groupBy { it.categoryId }.mapValues { (_, v) -> v.sumOf { it.amountSatang } }
        val all = out.sumOf { it.amountSatang }
        return budgets.map { BudgetState(it, if (it.categoryId == null) all else by[it.categoryId] ?: 0) }
    }

    fun daysLeft(today: LocalDate): Int = today.lengthOfMonth() - today.dayOfMonth + 1
}

data class GoalState(val goal: SavingsGoalEntity, val saved: Long) {
    val percent: Int get() = if (goal.targetSatang <= 0) 0 else (saved * 100 / goal.targetSatang).coerceIn(0, 100).toInt()
    val done get() = saved >= goal.targetSatang
    /** What to put aside each month to arrive on time. Null without a future target date. */
    fun perMonth(today: LocalDate): Long? {
        val end = goal.targetDay?.let(LocalDate::ofEpochDay) ?: return null
        if (done || !end.isAfter(today)) return null
        val months = maxOf(1L, ChronoUnit.MONTHS.between(today, end) + if (today.plusMonths(ChronoUnit.MONTHS.between(today, end)).isBefore(end)) 1 else 0)
        return (goal.targetSatang - saved + months - 1) / months
    }
}

object Savings {
    fun states(goals: List<SavingsGoalEntity>, c: List<SavingsContributionEntity>): List<GoalState> {
        val sum = c.groupBy { it.goalId }.mapValues { (_, v) -> v.sumOf { it.amountSatang } }
        return goals.map { GoalState(it, sum[it.id] ?: 0) }
    }
    /** Money that is not promised to any goal. Goals only label existing money. */
    fun unallocated(assets: Long, states: List<GoalState>) = assets - states.sumOf { it.saved }
}

object Recurring {
    /** Next date after [from], always computed from the anchor so 31 Jan -> 28 Feb -> 31 Mar. */
    fun next(anchor: LocalDate, from: LocalDate, f: Frequency): LocalDate {
        var n = when (f) {
            Frequency.WEEKLY -> ChronoUnit.WEEKS.between(anchor, from)
            Frequency.MONTHLY -> ChronoUnit.MONTHS.between(anchor, from)
            Frequency.YEARLY -> ChronoUnit.YEARS.between(anchor, from)
        }.coerceAtLeast(0)
        while (true) {
            val d = when (f) { Frequency.WEEKLY -> anchor.plusWeeks(n); Frequency.MONTHLY -> anchor.plusMonths(n); Frequency.YEARLY -> anchor.plusYears(n) }
            if (d.isAfter(from)) return d
            n++
        }
    }

    fun dueSoon(items: List<RecurringExpenseEntity>, today: LocalDate, withinDays: Int? = null) =
        items.filter { it.active && it.nextDueDay - today.toEpochDay() <= (withinDays ?: it.remindDaysBefore) }.sortedBy { it.nextDueDay }

    /** A bank record that already paid this bill, so marking it paid does not count the money twice. */
    fun matchPayment(r: RecurringExpenseEntity, txs: List<TransactionEntity>): TransactionEntity? {
        val due = LocalDate.ofEpochDay(r.nextDueDay)
        val span = due.minusDays(if (r.frequency == Frequency.WEEKLY) 3 else 10).startMillis() until due.plusDays(if (r.frequency == Frequency.WEEKLY) 4 else 16).startMillis()
        return Ledger.counted(txs).filter {
            it.type == TxType.EXPENSE && it.amountSatang == r.amountSatang && it.transactionTime in span && it.id != r.lastTransactionId &&
                it.source != TxSource.RECURRING && (r.accountId == null || it.accountId == r.accountId)
        }.minByOrNull { kotlin.math.abs(it.transactionTime - due.startMillis()) }
    }
}

enum class Mood { HAPPY, SHOPPING, SAVING, THINKING, SLEEPY, CELEBRATION, ENCOURAGING, ERROR }

data class Slice(val categoryId: Long?, val amount: Long, val percent: Int)
data class Bucket(val start: LocalDate, val totals: Totals)
data class SmartMessage(val mood: Mood, val thai: String, val english: String)

object Analytics {
    fun byCategory(txs: List<TransactionEntity>, range: LongRange, type: TxType = TxType.EXPENSE): List<Slice> {
        val rows = Ledger.counted(txs).filter { it.type == type && it.transactionTime in range }
        val sum = rows.sumOf { it.amountSatang }
        if (sum == 0L) return emptyList()
        return rows.groupBy { it.categoryId }.map { (k, v) -> v.sumOf { it.amountSatang }.let { Slice(k, it, ((it * 100 + sum / 2) / sum).toInt()) } }
            .sortedByDescending { it.amount }
    }

    /** Daily buckets up to 31 days, monthly beyond that. */
    fun buckets(txs: List<TransactionEntity>, from: LocalDate, toExclusive: LocalDate): List<Bucket> {
        val days = ChronoUnit.DAYS.between(from, toExclusive)
        val starts = if (days <= 31) generateSequence(from) { it.plusDays(1) }.takeWhile { it < toExclusive }.toList()
        else generateSequence(from) { YearMonth.from(it).plusMonths(1).atDay(1) }.takeWhile { it < toExclusive }.toList()
        val sums = Array(starts.size) { longArrayOf(0, 0) }
        for (t in Ledger.counted(txs)) {
            if (t.type == TxType.TRANSFER) continue
            val d = t.transactionTime.toBangkok().toLocalDate()
            if (d < from || d >= toExclusive) continue
            val i = starts.binarySearch(d).let { if (it >= 0) it else -it - 2 }
            sums[i][if (t.type == TxType.INCOME) 0 else 1] += t.amountSatang
        }
        return starts.mapIndexed { i, s -> Bucket(s, Totals(sums[i][0], sums[i][1])) }
    }

    fun topMerchants(txs: List<TransactionEntity>, range: LongRange, n: Int = 5): List<Triple<String, Int, Long>> =
        Ledger.counted(txs).filter { it.type == TxType.EXPENSE && it.transactionTime in range }
            .mapNotNull { t -> (t.merchantName ?: t.receiverName)?.takeIf { it.isNotBlank() }?.let { it.trim() to t.amountSatang } }
            .groupBy({ it.first }, { it.second }).map { Triple(it.key, it.value.size, it.value.sum()) }
            .sortedWith(compareByDescending<Triple<String, Int, Long>> { it.second }.thenByDescending { it.third }).take(n)

    /** Compares the same number of days, so the 5th is not compared with a full month. */
    fun sameDaysLastMonth(today: LocalDate): LongRange {
        val prev = YearMonth.from(today).minusMonths(1)
        val end = prev.atDay(minOf(today.dayOfMonth, prev.lengthOfMonth())).plusDays(1)
        return prev.atDay(1).startMillis() until end.startMillis()
    }

    fun changePercent(now: Long, before: Long): Int? = if (before <= 0) null else ((now - before) * 100 / before).toInt()

    /** Kind, factual, never scolding. [nameOf] returns (Thai, English) for a category id. */
    fun message(txs: List<TransactionEntity>, budgets: List<BudgetState>, goals: List<GoalState>, today: LocalDate, nameOf: (Long?) -> Pair<String, String>): SmartMessage {
        goals.firstOrNull { it.done && it.goal.targetSatang > 0 }?.let { g ->
            if (Ledger.counted(txs).none { it.transactionTime >= today.startMillis() })
                return SmartMessage(Mood.CELEBRATION, "เป้าหมาย “${g.goal.name}” สำเร็จแล้วนะ ♡", "You reached “${g.goal.name}” ♡")
        }
        budgets.filter { it.percent >= 80 }.maxByOrNull { it.percent }?.let { b ->
            val (th, en) = nameOf(b.budget.categoryId)
            return if (b.percent < 100) SmartMessage(Mood.ENCOURAGING, "งบ${th}ใกล้เต็มแล้วนะ ลองวางแผนอีกนิด ♡", "The $en budget is nearly full. A little planning will do ♡")
            else SmartMessage(Mood.ENCOURAGING, "งบ${th}เต็มแล้ว ไม่เป็นไรนะ เดือนหน้าเริ่มใหม่ด้วยกัน ♡", "The $en budget is full. It's okay, next month is a fresh start ♡")
        }
        if (txs.isEmpty()) return SmartMessage(Mood.SLEEPY, "ยังไม่มีรายการเลย เริ่มจดรายการแรกกันนะ ♡", "Nothing here yet. Let's add the first one ♡")
        val now = Ledger.totals(txs, YearMonth.from(today).range())
        val before = Ledger.totals(txs, sameDaysLastMonth(today))
        if (now.expense in 1 until before.expense) return SmartMessage(Mood.HAPPY, "เดือนนี้ใช้เงินน้อยกว่าช่วงเดียวกันของเดือนที่แล้ว เก่งมากเลย ♡", "Spending is lower than this time last month. Well done ♡")
        val todayOut = Ledger.totals(txs, today.startMillis() until today.plusDays(1).startMillis()).expense
        if (todayOut == 0L) return SmartMessage(Mood.SLEEPY, "วันนี้ยังไม่มีรายการใช้จ่ายเลย", "No spending yet today")
        if (now.net > 0) return SmartMessage(Mood.SAVING, "เดือนนี้รายรับยังมากกว่ารายจ่ายอยู่นะ ดีเลย ♡", "Income is still ahead of spending this month ♡")
        return SmartMessage(Mood.ENCOURAGING, "จดครบทุกวันแบบนี้ก็เก่งมากแล้ว ♡", "Keeping track every day is already great ♡")
    }
}
