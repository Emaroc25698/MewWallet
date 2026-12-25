package com.mewwallet.app.data.repository

import androidx.room.withTransaction
import com.mewwallet.app.data.database.MewDatabase
import com.mewwallet.app.data.entity.*
import com.mewwallet.app.domain.model.*
import com.mewwallet.app.domain.usecase.*
import com.mewwallet.app.service.parser.ParsedBankEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.YearMonth

/** Everything the screens need, always straight from the database. */
data class Wallet(
    val loaded: Boolean = false,
    val transactions: List<TransactionEntity> = emptyList(),
    val accounts: List<AccountEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val budgets: List<BudgetEntity> = emptyList(),
    val goals: List<SavingsGoalEntity> = emptyList(),
    val contributions: List<SavingsContributionEntity> = emptyList(),
    val recurring: List<RecurringExpenseEntity> = emptyList(),
    val settings: Map<String, String> = emptyMap(),
) {
    val balances: Map<Long, Long> by lazy { Ledger.balances(accounts, transactions) }
    val netWorth: NetWorth by lazy { Ledger.netWorth(accounts, balances) }
    val goalStates: List<GoalState> by lazy { Savings.states(goals, contributions) }
    val waiting: List<TransactionEntity> by lazy { transactions.filter { it.status != TxStatus.CONFIRMED } }
    val transferPairs: List<TransferMatcher.Pair> by lazy { TransferMatcher.find(transactions).filter { "nopair_${it.out.id}_${it.into.id}" !in settings } }
    private val accountMap by lazy { accounts.associateBy { it.id } }
    private val categoryMap by lazy { categories.associateBy { it.id } }
    val nickname: String get() = settings[NICKNAME]?.takeIf { it.isNotBlank() } ?: "มิว"
    fun account(id: Long?) = accountMap[id]
    fun category(id: Long?) = categoryMap[id]
    fun daily(g: GoalState, today: Long): DailyState? = DailyPlan.parse(settings[DailyPlan.key(g.goal.id)])?.let { DailyState(g, it, today, DailyDraw.parse(settings[DailyDraw.key(g.goal.id)])?.takeIf { d -> d.day == today }) }
    fun budgetStates(month: YearMonth) = Budgets.states(budgets, transactions, month)

    companion object { /** "HH" in Bangkok time, or "off". */ const val SAVING_HOUR = "saving_hour"; const val NICKNAME = "nickname"; const val PROFILE = "profile_image" }
}

sealed interface SaveResult {
    data class Saved(val id: Long) : SaveResult
    data class Merged(val id: Long) : SaveResult
    data class NeedsCheck(val id: Long) : SaveResult
}

class WalletRepository(private val db: MewDatabase, scope: CoroutineScope, private val now: () -> Long = System::currentTimeMillis) {
    private val txs = db.transactions(); private val book = db.book(); private val plan = db.plan(); private val events = db.events()

    /** Cold: always reads the database. Background work must use this, because [wallet] may hold an old value while no screen is open. */
    val fresh: Flow<Wallet> = combine(
        combine(txs.observeAll(), book.observeAccounts(), book.observeCategories()) { t, a, c -> Triple(t, a, c) },
        combine(plan.observeBudgets(), plan.observeGoals(), plan.observeContributions(), plan.observeRecurring()) { b, g, c, r -> Wallet(budgets = b, goals = g, contributions = c, recurring = r) },
        book.observeSettings(),
    ) { (t, a, c), w, s -> w.copy(loaded = true, transactions = t, accounts = a, categories = c, settings = s.associate { it.key to it.value }) }

    val wallet: StateFlow<Wallet> = fresh.stateIn(scope, SharingStarted.WhileSubscribed(5_000), Wallet())

    private val drawing = Mutex()
    val recentEvents: Flow<List<NotificationEventEntity>> = events.observeRecent()
    fun sources(id: Long) = txs.observeSources(id)
    suspend fun transaction(id: Long) = txs.byId(id)
    suspend fun accounts() = book.accounts()

    suspend fun prepare() = book.seedCategories(CategoryCatalog.entities())

    // ---- transactions

    /** Saves something typed or reviewed by Mew. Her own confirmation is final, so no duplicate block here. */
    suspend fun saveReviewed(t: TransactionEntity, learn: Boolean, feeSatang: Long = 0, identifier: String? = null): Long {
        require(Ledger.validate(t) == null) { "Incomplete transaction" }
        val at = now()
        return db.withTransaction {
            val clean = t.copy(status = TxStatus.CONFIRMED, duplicateOfId = null, updatedAt = at,
                categoryId = if (t.type == TxType.TRANSFER) null else t.categoryId, destinationAccountId = if (t.type == TxType.TRANSFER) t.destinationAccountId else null)
            val id = if (t.id == 0L) {
                txs.insert(clean.copy(createdAt = at)).also { txs.insertSource(TransactionSourceEntity(transactionId = it, source = t.source, identifier = identifier, referenceId = t.referenceId, seenAt = at)) }
            } else { txs.update(clean); t.id }
            if (feeSatang > 0) {
                val fee = book.categories().firstOrNull { it.code == CategoryCatalog.FEE }
                val feeId = txs.insert(TransactionEntity(type = TxType.EXPENSE, amountSatang = feeSatang, accountId = clean.accountId, categoryId = fee?.id, description = "ค่าธรรมเนียม",
                    transactionTime = clean.transactionTime, source = clean.source, createdAt = at, updatedAt = at))
                txs.insertSource(TransactionSourceEntity(transactionId = feeId, source = clean.source, seenAt = at))
            }
            val name = listOfNotNull(clean.merchantName, clean.receiverName.takeIf { clean.type == TxType.EXPENSE }, clean.senderName.takeIf { clean.type == TxType.INCOME }).firstOrNull()?.let(CategoryEngine::normalise)
            val cat = clean.categoryId
            val isUncategorised = book.categories().firstOrNull { it.id == cat }?.code in setOf(CategoryCatalog.UNCATEGORISED_EXPENSE, CategoryCatalog.UNCATEGORISED_INCOME)
            if (learn && name != null && name.length >= 2 && cat != null && clean.type != null && !isUncategorised)
                book.saveRule(MerchantRuleEntity(pattern = name, type = clean.type, categoryId = cat, updatedAt = at))
            // A short note is a label Mew will use again, so her choice for it is remembered as well.
            val memo = clean.description?.let(CategoryEngine::normalise)
            if (learn && memo != null && memo.length in 2..40 && cat != null && clean.type != null && !isUncategorised)
                book.saveRule(MerchantRuleEntity(pattern = memo, type = clean.type, categoryId = cat, updatedAt = at))
            id
        }
    }

    suspend fun suggestCategory(type: TxType, vararg texts: String?): CategoryEntity? = CategoryEngine.suggest(type, texts.toList(), book.rules(), book.categories())

    suspend fun suggestByMemo(type: TxType, memo: String?, vararg others: String?): CategoryEntity? = CategoryEngine.suggestWithMemo(type, memo, others.toList(), book.rules(), book.categories())

    suspend fun createCategory(name: String, type: TxType): Long =
        book.insertCategory(CategoryEntity(name = name.trim().take(30), nameEn = name.trim().take(30), type = type, icon = "star", color = 0xFFE9A0B9.toInt(), sortOrder = 500))

    suspend fun findDuplicate(t: TransactionEntity, identifier: String?): DuplicateResult {
        val near = (txs.sameAmount(t.amountSatang, t.transactionTime - DuplicateDetector.SEARCH_WINDOW, t.transactionTime + DuplicateDetector.SEARCH_WINDOW) + listOfNotNull(identifier?.let { txs.byIdentifier(it) })).distinctBy { it.id }
        return DuplicateDetector.check(t, identifier, near, if (near.isEmpty()) emptyList() else txs.sourcesFor(near.map { it.id }))
    }

    /** For records that arrive by themselves. [confirmed] = clear enough to count immediately. */
    suspend fun ingest(t: TransactionEntity, identifier: String?, confirmed: Boolean): SaveResult = db.withTransaction { ingestInside(t, identifier, confirmed) }

    private suspend fun ingestInside(t: TransactionEntity, identifier: String?, confirmed: Boolean): SaveResult {
        val at = now()
        fun source(id: Long) = TransactionSourceEntity(transactionId = id, source = t.source, identifier = identifier, referenceId = t.referenceId, seenAt = at)
        val row = t.copy(createdAt = at, updatedAt = at)
        return when (val d = findDuplicate(t, identifier)) {
            is DuplicateResult.Same -> { txs.update(DuplicateDetector.merge(d.existing, t, at)); txs.insertSource(source(d.existing.id)); SaveResult.Merged(d.existing.id) }
            is DuplicateResult.Possible -> SaveResult.NeedsCheck(txs.insert(row.copy(status = TxStatus.POSSIBLE_DUPLICATE, duplicateOfId = d.existing.id)).also { txs.insertSource(source(it)) })
            DuplicateResult.Distinct -> {
                val ok = confirmed && Ledger.validate(t) == null
                val id = txs.insert(row.copy(status = if (ok) TxStatus.CONFIRMED else TxStatus.PENDING_REVIEW)); txs.insertSource(source(id))
                if (ok) SaveResult.Saved(id) else SaveResult.NeedsCheck(id)
            }
        }
    }

    suspend fun ingestNotification(e: ParsedBankEvent?, packageName: String, bank: Bank, hash: String, postedAt: Long, autoSave: Boolean, sample: String?): SaveResult? = db.withTransaction {
        val eventId = events.insert(NotificationEventEntity(packageName = packageName, bank = bank.name, contentHash = hash, postedAt = postedAt, outcome = EventOutcome.UNREADABLE, maskedSample = sample))
        if (eventId == -1L || e == null) return@withTransaction null
        val account = AccountMatcher.match(book.accounts(), bank, e.accountHint)
        val category = e.type?.let { suggestCategory(it, e.receiverName, e.senderName) }
        val t = TransactionEntity(type = e.type, amountSatang = e.amountSatang, accountId = account?.id, categoryId = category?.id, senderName = e.senderName, receiverName = e.receiverName,
            transactionTime = e.time, referenceId = e.referenceId, source = TxSource.BANK_NOTIFICATION, confidenceScore = e.confidence, bank = bank.name, accountHint = e.accountHint)
        val r = ingestInside(t, hash, confirmed = autoSave && e.confidence >= AUTO_SAVE_CONFIDENCE && account != null)
        val (outcome, id) = when (r) { is SaveResult.Saved -> EventOutcome.SAVED to r.id; is SaveResult.Merged -> EventOutcome.DUPLICATE to r.id; is SaveResult.NeedsCheck -> EventOutcome.PENDING to r.id }
        events.finish(eventId, outcome, id)
        r
    }

    suspend fun mergeSlip(existingId: Long, slip: TransactionEntity, identifier: String) = db.withTransaction {
        val old = txs.byId(existingId) ?: return@withTransaction
        txs.update(DuplicateDetector.merge(old, slip, now()))
        txs.insertSource(TransactionSourceEntity(transactionId = old.id, source = TxSource.SLIP, identifier = identifier, referenceId = slip.referenceId, seenAt = now()))
    }

    suspend fun mergeDuplicate(id: Long) = db.withTransaction {
        val dup = txs.byId(id) ?: return@withTransaction
        val old = dup.duplicateOfId?.let { txs.byId(it) } ?: return@withTransaction
        txs.update(DuplicateDetector.merge(old, dup, now())); txs.moveSources(dup.id, old.id); txs.delete(dup.id)
    }

    /** "These are two different payments." Confirms it when complete, otherwise it waits for review. */
    suspend fun keepBoth(id: Long): Boolean {
        val t = txs.byId(id) ?: return true
        val ok = Ledger.validate(t) == null
        txs.update(t.copy(status = if (ok) TxStatus.CONFIRMED else TxStatus.PENDING_REVIEW, duplicateOfId = null, updatedAt = now()))
        return ok
    }

    suspend fun delete(id: Long) = db.withTransaction { txs.releaseDuplicatesOf(id); txs.delete(id) }

    /** Turns a matched "out" and "in" into one transfer. Both source histories are kept. */
    suspend fun joinTransfer(outId: Long, inId: Long) = db.withTransaction {
        val o = txs.byId(outId) ?: return@withTransaction; val i = txs.byId(inId) ?: return@withTransaction
        txs.update(o.copy(type = TxType.TRANSFER, destinationAccountId = i.accountId, categoryId = null, referenceId = o.referenceId ?: i.referenceId, updatedAt = now()))
        txs.moveSources(i.id, o.id); txs.releaseDuplicatesOf(i.id); txs.delete(i.id)
    }

    suspend fun importStatement(items: List<TransactionEntity>, identifiers: List<String>): Triple<Int, Int, Int> = db.withTransaction {
        var saved = 0; var merged = 0; var check = 0
        items.forEachIndexed { n, t ->
            when (ingestInside(t, identifiers[n], confirmed = true)) { is SaveResult.Saved -> saved++; is SaveResult.Merged -> merged++; is SaveResult.NeedsCheck -> check++ }
        }
        Triple(saved, merged, check)
    }

    // ---- book

    suspend fun saveAccount(a: AccountEntity) = book.upsertAccount(if (a.createdAt == 0L) a.copy(createdAt = now()) else a)
    /** Accounts with history are archived so past balances stay correct. */
    suspend fun removeAccount(a: AccountEntity) = db.withTransaction { if (txs.countForAccount(a.id) > 0) book.upsertAccount(a.copy(archived = true)) else book.deleteAccount(a) }
    suspend fun saveCategory(c: CategoryEntity) = book.upsertCategory(c)
    suspend fun removeCategory(c: CategoryEntity) = if (c.code != null) book.upsertCategory(c.copy(hidden = true)) else book.deleteCategory(c)
    suspend fun setting(key: String) = book.setting(key)
    suspend fun putSetting(key: String, value: String) = book.putSetting(AppSettingEntity(key, value))
    suspend fun clearSamples() = events.clearSamples()
    suspend fun usedImages(): Set<String> = (txs.imageFiles() + plan.goalImages() + listOfNotNull(book.setting(Wallet.PROFILE))).toSet()

    // ---- plans

    suspend fun saveBudget(b: BudgetEntity) = db.withTransaction {
        // SQLite treats NULLs as different, so the single overall budget is enforced here.
        val same = plan.budgets().firstOrNull { it.categoryId == b.categoryId }
        plan.upsertBudget(if (same != null) b.copy(id = same.id) else b)
    }
    suspend fun deleteBudget(b: BudgetEntity) = plan.deleteBudget(b)
    suspend fun saveGoal(g: SavingsGoalEntity) = plan.upsertGoal(g)
    suspend fun deleteGoal(g: SavingsGoalEntity) = plan.deleteGoal(g)
    suspend fun contribute(goalId: Long, satang: Long) = plan.insertContribution(SavingsContributionEntity(goalId = goalId, amountSatang = satang, createdAt = now()))
    suspend fun createDailyGoal(g: SavingsGoalEntity, today: Long) = db.withTransaction { putSetting(DailyPlan.key(plan.insertGoal(g)), DailyPlan(today, 0).toString()) }
    suspend fun setDaily(g: GoalState, on: Boolean, today: Long) = putSetting(DailyPlan.key(g.goal.id), if (on) DailyPlan(today, g.saved).toString() else "")

    /** Returns today's amount, drawing it only if that has not happened yet. */
    suspend fun drawDaily(goalId: Long, today: Long): Long = drawing.withLock {
        DailyDraw.parse(book.setting(DailyDraw.key(goalId)))?.takeIf { it.day == today }?.let { return@withLock it.amount }
        val w = fresh.first(); val s = w.goalStates.first { it.goal.id == goalId }.let { requireNotNull(w.daily(it, today)) }
        DailySaving.draw(s.remaining, s.daysLeft, s.usual).also { putSetting(DailyDraw.key(goalId), DailyDraw(today, it, false).toString()) }
    }

    /** Ignores a second press on the same day. */
    suspend fun saveDaily(goalId: Long, satang: Long, today: Long): Boolean = db.withTransaction {
        val d = DailyDraw.parse(book.setting(DailyDraw.key(goalId)))
        if (satang <= 0 || (d?.day == today && d.saved)) return@withTransaction false
        contribute(goalId, satang); putSetting(DailyDraw.key(goalId), DailyDraw(today, satang, true).toString()); true
    }
    suspend fun saveRecurring(r: RecurringExpenseEntity) = plan.upsertRecurring(r)
    suspend fun deleteRecurring(r: RecurringExpenseEntity) = plan.deleteRecurring(r)

    /** [existing] is a bank record that already paid the bill; without it a new expense is written. */
    suspend fun payBill(r: RecurringExpenseEntity, existing: TransactionEntity?, today: LocalDate) = db.withTransaction {
        val at = now()
        val id = existing?.id ?: run {
            val t = TransactionEntity(type = TxType.EXPENSE, amountSatang = r.amountSatang, accountId = requireNotNull(r.accountId), categoryId = r.categoryId, description = r.name, transactionTime = at, source = TxSource.RECURRING, createdAt = at, updatedAt = at)
            txs.insert(t).also { txs.insertSource(TransactionSourceEntity(transactionId = it, source = TxSource.RECURRING, seenAt = at)) }
        }
        val due = LocalDate.ofEpochDay(r.nextDueDay)
        plan.upsertRecurring(r.copy(nextDueDay = Recurring.next(LocalDate.ofEpochDay(r.anchorDay), due, r.frequency).toEpochDay(), lastPaidDay = today.toEpochDay(), lastTransactionId = id))
    }

    suspend fun billsDue(today: LocalDate) = Recurring.dueSoon(plan.recurring(), today)

    suspend fun pruneEvents() = events.prune(now() - 180L * 86_400_000L)
    suspend fun wipe() = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { db.clearAllTables(); prepare() }

    companion object { const val AUTO_SAVE_CONFIDENCE = 85 }
}
