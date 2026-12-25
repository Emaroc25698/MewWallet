package com.mewwallet.app

import com.mewwallet.app.data.entity.*
import com.mewwallet.app.domain.model.*
import com.mewwallet.app.domain.usecase.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class FinanceTest {
    private val day = LocalDate.of(2026, 12, 25)
    private val t0 = day.atTime(12, 0).toMillis()
    private val min = 60_000L
    private val kbank = AccountEntity(1, "A", AccountType.BANK, "KBANK", "1234", 1_000_00)
    private val scb = AccountEntity(2, "B", AccountType.BANK, "SCB", "5678", 0)
    private val card = AccountEntity(3, "Card", AccountType.CREDIT_CARD, "KBANK", "9999", 0)
    private val accounts = listOf(kbank, scb, card)
    private fun tx(id: Long, type: TxType?, baht: Long, acc: Long? = 1, dest: Long? = null, at: Long = t0, src: TxSource = TxSource.MANUAL, ref: String? = null, cat: Long? = null, status: TxStatus = TxStatus.CONFIRMED) =
        TransactionEntity(id = id, type = type, amountSatang = baht * 100, accountId = acc, destinationAccountId = dest, categoryId = cat, transactionTime = at, source = src, referenceId = ref, status = status)
    private fun src(t: TransactionEntity, id: String? = null) = TransactionSourceEntity(transactionId = t.id, source = t.source, identifier = id, referenceId = t.referenceId, seenAt = 0)

    @Test fun balancesAndEditsAndDeletes() {
        val a = tx(1, TxType.INCOME, 500); val b = tx(2, TxType.EXPENSE, 200)
        assertEquals(1_300_00L, Ledger.balances(accounts, listOf(a, b))[1L])
        assertEquals(1_250_00L, Ledger.balances(accounts, listOf(a, b.copy(amountSatang = 250_00)))[1L])
        assertEquals(1_500_00L, Ledger.balances(accounts, listOf(a))[1L])
        assertEquals(1_000_00L, Ledger.balances(accounts, emptyList())[1L])
    }

    @Test fun pendingAndDuplicatesNeverCount() {
        val l = listOf(tx(1, TxType.EXPENSE, 5, status = TxStatus.PENDING_REVIEW), tx(2, TxType.EXPENSE, 5, status = TxStatus.POSSIBLE_DUPLICATE), tx(3, null, 5))
        assertEquals(1_000_00L, Ledger.balances(accounts, l)[1L]); assertEquals(Totals(0, 0), Ledger.totals(l, 0..Long.MAX_VALUE))
    }

    @Test fun transferIsNeitherIncomeNorExpense() {
        val l = listOf(tx(1, TxType.TRANSFER, 400, 1, 2)); val b = Ledger.balances(accounts, l)
        assertEquals(600_00L, b[1L]); assertEquals(400_00L, b[2L]); assertEquals(Totals(0, 0), Ledger.totals(l, 0..Long.MAX_VALUE))
        assertEquals(1_000_00L, Ledger.netWorth(accounts, b).net)
    }

    @Test fun creditCardPaymentIsNotCountedTwice() {
        val buy = tx(1, TxType.EXPENSE, 300, 3); val afterBuy = Ledger.balances(accounts, listOf(buy))
        assertEquals(NetWorth(1_000_00, 300_00), Ledger.netWorth(accounts, afterBuy))
        val l = listOf(buy, tx(2, TxType.TRANSFER, 300, 1, 3))
        assertEquals(NetWorth(700_00, 0), Ledger.netWorth(accounts, Ledger.balances(accounts, l))); assertEquals(300_00L, Ledger.totals(l, 0..Long.MAX_VALUE).expense)
    }

    @Test fun validation() {
        assertNull(Ledger.validate(tx(0, TxType.EXPENSE, 1))); assertEquals("amount", Ledger.validate(tx(0, TxType.EXPENSE, 0))); assertEquals("type", Ledger.validate(tx(0, null, 1)))
        assertEquals("account", Ledger.validate(tx(0, TxType.INCOME, 1, null))); assertEquals("destination", Ledger.validate(tx(0, TxType.TRANSFER, 1, 1, 1)))
    }

    @Test fun slipAndNotificationAreFlaggedNotMerged() {
        val n = tx(1, TxType.EXPENSE, 500, src = TxSource.BANK_NOTIFICATION); val s = tx(0, TxType.EXPENSE, 500, at = t0 - 2 * min, src = TxSource.SLIP)
        assertEquals(DuplicateResult.Possible(n), DuplicateDetector.check(s, "img", listOf(n), listOf(src(n, "n1"))))
        assertEquals(DuplicateResult.Distinct, DuplicateDetector.check(s.copy(transactionTime = t0 - 3 * 60 * min), "img", listOf(n), listOf(src(n))))
    }

    @Test fun sameReferenceMerges() {
        val n = tx(1, TxType.EXPENSE, 500, src = TxSource.BANK_NOTIFICATION, ref = "AB-12345678"); val s = tx(0, TxType.EXPENSE, 500, null, at = t0 + 60 * min, src = TxSource.SLIP, ref = "ab12345678").copy(receiverName = "ร้านทดสอบ")
        val r = DuplicateDetector.check(s, "img", listOf(n), listOf(src(n))); assertEquals(DuplicateResult.Same(n), r)
        val m = DuplicateDetector.merge(n, s, 9); assertEquals("ร้านทดสอบ", m.receiverName); assertEquals(1L, m.accountId); assertEquals(n.id, m.id)
        assertEquals("same ref but other amount", DuplicateResult.Distinct, DuplicateDetector.check(s.copy(amountSatang = 1), "img", listOf(n), listOf(src(n))))
    }

    @Test fun equalPaymentsOnOneDayStaySeparate() {
        val a = tx(1, TxType.EXPENSE, 100, src = TxSource.SLIP, ref = "REF00000001"); val b = tx(0, TxType.EXPENSE, 100, at = t0 + min, src = TxSource.SLIP, ref = "REF00000002")
        assertEquals(DuplicateResult.Distinct, DuplicateDetector.check(b, "img2", listOf(a), listOf(src(a, "img1"))))
        val n1 = tx(2, TxType.EXPENSE, 100, src = TxSource.BANK_NOTIFICATION); val n2 = tx(0, TxType.EXPENSE, 100, at = t0 + 5 * min, src = TxSource.BANK_NOTIFICATION)
        assertEquals(DuplicateResult.Distinct, DuplicateDetector.check(n2, "h2", listOf(n1), listOf(src(n1, "h1"))))
        assertEquals(DuplicateResult.Distinct, DuplicateDetector.check(tx(0, TxType.EXPENSE, 100), null, listOf(tx(5, TxType.EXPENSE, 100)), emptyList()))
    }

    @Test fun samePictureAndOppositeDirection() {
        val a = tx(1, TxType.EXPENSE, 100, src = TxSource.SLIP); assertEquals(DuplicateResult.Same(a), DuplicateDetector.check(tx(0, null, 100, src = TxSource.SLIP), "img", listOf(a), listOf(src(a, "img"))))
        assertEquals(DuplicateResult.Distinct, DuplicateDetector.check(tx(0, TxType.INCOME, 100, src = TxSource.BANK_NOTIFICATION), "z", listOf(a), listOf(src(a, "img"))))
    }

    @Test fun recordedTransferCoversBothAlerts() {
        val t = tx(1, TxType.TRANSFER, 100, 1, 2)
        for (n in listOf(tx(0, TxType.EXPENSE, 100, 1, src = TxSource.BANK_NOTIFICATION), tx(0, TxType.INCOME, 100, 2, src = TxSource.BANK_NOTIFICATION))) assertEquals(DuplicateResult.Possible(t), DuplicateDetector.check(n, "q", listOf(t), listOf(src(t))))
    }

    @Test fun transferPairs() {
        val o = tx(1, TxType.EXPENSE, 2000, 1); val i = tx(2, TxType.INCOME, 2000, 2, at = t0 + min)
        assertEquals(listOf(TransferMatcher.Pair(o, i)), TransferMatcher.find(listOf(o, i, tx(3, TxType.INCOME, 2000, 1, at = t0))))
        assertTrue(TransferMatcher.find(listOf(o, i.copy(transactionTime = t0 + 60 * min))).isEmpty())
    }

    @Test fun slipDirectionNeedsAKnownAccount() {
        assertEquals(TxType.EXPENSE, SlipDirection.resolve(accounts, Bank.KBANK, "xxx-x-x1234-x", Bank.BBL, "xxx-x-x0000-x").type)
        assertEquals(DirectionResult(TxType.INCOME, 2, null), SlipDirection.resolve(accounts, Bank.BBL, "xxx-x-x0000-x", Bank.SCB, "xxx-x-x5678-x"))
        assertEquals(DirectionResult(TxType.TRANSFER, 1, 2), SlipDirection.resolve(accounts, Bank.KBANK, "xx1234", Bank.SCB, "xx5678"))
        assertNull(SlipDirection.resolve(accounts, Bank.BBL, "xx0000", Bank.BBL, "xx1111").type); assertNull(SlipDirection.resolve(accounts, Bank.KBANK, null, Bank.SCB, null).type)
    }

    private val cats = CategoryCatalog.entities().mapIndexed { i, c -> c.copy(id = i + 1L) }
    private fun code(type: TxType, vararg s: String, rules: List<MerchantRuleEntity> = emptyList()) = CategoryEngine.suggest(type, s.toList(), rules, cats)?.code

    @Test fun categories() {
        assertEquals("cafe", code(TxType.EXPENSE, "STARBUCKS SIAM")); assertEquals("electric", code(TxType.EXPENSE, "ชำระค่าไฟ การไฟฟ้านครหลวง")); assertEquals("salary", code(TxType.INCOME, "เงินเดือน ธ.ค."))
        assertEquals("pets", code(TxType.EXPENSE, "อาหารแมว")); assertEquals(CategoryCatalog.UNCATEGORISED_EXPENSE, code(TxType.EXPENSE, "paisley store")); assertEquals(CategoryCatalog.UNCATEGORISED_INCOME, code(TxType.INCOME, ""))
        assertNull(code(TxType.TRANSFER, "กาแฟ"))
        val gift = cats.first { it.code == "gift" }.id
        assertEquals("learned rule wins", "gift", code(TxType.EXPENSE, "Starbucks Siam", rules = listOf(MerchantRuleEntity(1, "starbucks siam", TxType.EXPENSE, gift, 0))))
        assertEquals(cats.size, cats.map { it.code }.toSet().size)
    }

    private fun memo(s: String, other: String? = null, rules: List<MerchantRuleEntity> = emptyList(), c: List<CategoryEntity> = cats) = CategoryEngine.suggestWithMemo(TxType.EXPENSE, s, listOf(other), rules, c)?.code
    @Test fun memoDecidesTheCategory() {
        for ((m, c) in listOf("ค่าข้าว" to "food", "ค่าน้ำ" to "water", "ค่าน้ำมัน" to "fuel", "ค่าไฟ" to "electric", "ค่าเน็ต" to "internet", "ค่าห้อง ธ.ค." to "rent", "ค่ากาแฟ" to "cafe", "ค่ารถ" to "transport", "ค่าของขวัญ" to "gift", "ค่าอาหารแมว" to "pets",
            "ค่า ข้าว" to "food", "ค่าขาว" to "food", "ค่าเสื้อขาว" to "clothes", "ค่าโทรศัพท์" to "phone", "ความงาม" to "beauty", "ค่าทำเล็บ" to "beauty", "ค่าหมอ" to "health")) assertEquals(m, c, memo(m))
        assertEquals("memo beats the shop name", "gift", memo("ของขวัญ", "Starbucks")); assertEquals("cafe", memo("asdf", "Starbucks")); assertEquals(CategoryCatalog.UNCATEGORISED_EXPENSE, memo("ค่าอะไรสักอย่าง"))
        val own = cats + CategoryEntity(id = 900, name = "ค่าหวย", nameEn = "x", type = TxType.EXPENSE, icon = "star", color = 0)
        assertEquals(900L, CategoryEngine.suggestWithMemo(TxType.EXPENSE, "ค่าหวย", emptyList(), emptyList(), own)?.id)
        val health = cats.first { it.code == "health" }.id; assertEquals("health", memo("ค่าข้าว", rules = listOf(MerchantRuleEntity(1, "ค่าข้าว", TxType.EXPENSE, health, 0))))
        assertEquals("salary", CategoryEngine.suggestWithMemo(TxType.INCOME, "เงินเดือน", emptyList(), emptyList(), cats)?.code)
    }

    @Test fun budgets() {
        val m = YearMonth.of(2026, 12); val l = listOf(tx(1, TxType.EXPENSE, 80, cat = 7), tx(2, TxType.EXPENSE, 20, cat = 8), tx(3, TxType.EXPENSE, 999, cat = 7, at = LocalDate.of(2026, 11, 30).atTime(23, 59).toMillis()), tx(4, TxType.TRANSFER, 50, 1, 2))
        val s = Budgets.states(listOf(BudgetEntity(1, 7, 100_00), BudgetEntity(2, null, 200_00, "30, 60,abc")), l, m)
        assertEquals(80, s[0].percent); assertEquals(80, s[0].reached); assertEquals(20_00L, s[0].remaining); assertEquals(100_00L, s[1].spent); assertEquals(30, s[1].reached)
        assertEquals(7, Budgets.daysLeft(day)); assertEquals(0, BudgetState(BudgetEntity(limitSatang = 0), 5).percent)
    }

    @Test fun savingsDoNotCreateMoney() {
        val g = SavingsGoalEntity(1, "ทะเล", 1_000_00, day.toEpochDay(), day.plusMonths(3).toEpochDay(), 0, "x")
        val s = Savings.states(listOf(g), listOf(SavingsContributionEntity(1, 1, 400_00, 0), SavingsContributionEntity(2, 1, -100_00, 0)))
        assertEquals(300_00L, s[0].saved); assertEquals(30, s[0].percent); assertFalse(s[0].done); assertEquals(700_00L, Savings.unallocated(1_000_00, s)); assertEquals(233_34L, s[0].perMonth(day))
        assertTrue(GoalState(g, 1_000_00).done); assertNull(GoalState(g, 1_000_00).perMonth(day))
    }

    @Test fun dailyDrawsReachTheTargetExactly() {
        for (target in longArrayOf(5_000_00, 15_000_00, 36_500_00, 15_000_55)) for (seed in 1..200) {
            val r = kotlin.random.Random(seed); val usual = DailySaving.range(target, 365); var left = target; val seen = HashSet<Long>()
            for (d in 365L downTo 1L) { val x = DailySaving.draw(left, d, usual, r); assertTrue("$target day $d drew $x", x in usual.first - 200..usual.last + 200); left -= x; seen += x }
            assertEquals(0L, left); assertTrue(seen.size > 5)
        }
        assertEquals(20_00L..62_00L, DailySaving.range(15_000_00, 365)); assertEquals(50_00L..150_00L, DailySaving.range(36_500_00, 365))
    }

    @Test fun dailyDrawsAfterMissedDaysAndEdges() {
        for (seed in 1..200) { val r = kotlin.random.Random(seed); val usual = DailySaving.range(15_000_00, 365); var left = 15_000_00L
            for (d in 365L downTo 1L) if (d == 1L || r.nextInt(3) > 0) { val x = DailySaving.draw(left, d, usual, r); assertTrue(x in 1..left); left -= x }
            assertEquals(0L, left) }
        val u = DailySaving.range(100_00, 365); assertEquals(0L, DailySaving.draw(0, 10, u)); assertEquals(55L, DailySaving.draw(55, 10, u)); assertEquals(777L, DailySaving.draw(777, 1, u))
        assertNull(DailySaving.gentlerEnd(15_000_00, 0, 364, 41_00)); assertEquals(365L, DailySaving.gentlerEnd(15_000_00, 0, 99, 41_00))
        assertEquals(DailyDraw(5, 100, true), DailyDraw.parse("5|100|1")); assertNull(DailyDraw.parse("x")); assertNull(DailyPlan.parse("")); assertEquals(DailyPlan(9, 8), DailyPlan.parse(DailyPlan(9, 8).toString()))
        assertEquals(LocalDate.of(2027, 12, 24), DailySaving.oneYear(LocalDate.of(2026, 12, 25)))
    }

    @Test fun recurringDates() {
        val a = LocalDate.of(2026, 1, 31)
        assertEquals(LocalDate.of(2026, 2, 28), Recurring.next(a, a, Frequency.MONTHLY)); assertEquals(LocalDate.of(2026, 3, 31), Recurring.next(a, LocalDate.of(2026, 2, 28), Frequency.MONTHLY))
        assertEquals(LocalDate.of(2026, 2, 7), Recurring.next(a, a, Frequency.WEEKLY)); assertEquals(LocalDate.of(2027, 1, 31), Recurring.next(a, a, Frequency.YEARLY))
    }

    @Test fun billAlreadyPaidByBankIsFound() {
        val r = RecurringExpenseEntity(1, "เน็ต", 599_00, day.toEpochDay(), day.toEpochDay(), Frequency.MONTHLY, 1)
        val paid = tx(5, TxType.EXPENSE, 599, at = t0 - 24 * 60 * min, src = TxSource.BANK_NOTIFICATION)
        assertEquals(paid, Recurring.matchPayment(r, listOf(paid, tx(6, TxType.EXPENSE, 600)))); assertNull(Recurring.matchPayment(r.copy(lastTransactionId = 5), listOf(paid)))
        assertEquals(1, Recurring.dueSoon(listOf(r, r.copy(id = 2, nextDueDay = day.toEpochDay() + 9)), day).size)
    }

    @Test fun reports() {
        val r = YearMonth.of(2026, 12).range(); val l = listOf(tx(1, TxType.EXPENSE, 75, cat = 1).copy(merchantName = "ร้าน ก"), tx(2, TxType.EXPENSE, 25, cat = 2).copy(merchantName = "ร้าน ก"), tx(3, TxType.INCOME, 200))
        assertEquals(listOf(Slice(1, 75_00, 75), Slice(2, 25_00, 25)), Analytics.byCategory(l, r)); assertEquals(50, Ledger.totals(l, r).savingRate); assertNull(Totals(0, 5).savingRate)
        assertEquals(Triple("ร้าน ก", 2, 100_00L), Analytics.topMerchants(l, r).single())
        val b = Analytics.buckets(l, LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1)); assertEquals(31, b.size); assertEquals(Totals(200_00, 100_00), b[24].totals)
        assertEquals(12, Analytics.buckets(l, LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1)).size); assertTrue(Analytics.byCategory(emptyList(), r).isEmpty())
        assertEquals(Mood.SLEEPY, Analytics.message(emptyList(), emptyList(), emptyList(), day) { "" to "" }.mood)
    }
}
