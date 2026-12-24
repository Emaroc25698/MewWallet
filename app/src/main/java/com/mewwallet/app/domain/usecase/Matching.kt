package com.mewwallet.app.domain.usecase

import com.mewwallet.app.data.entity.AccountEntity
import com.mewwallet.app.data.entity.TransactionEntity
import com.mewwallet.app.data.entity.TransactionSourceEntity
import com.mewwallet.app.domain.model.Bank
import com.mewwallet.app.domain.model.TxSource
import com.mewwallet.app.domain.model.TxStatus
import com.mewwallet.app.domain.model.TxType
import kotlin.math.abs

/** Finds Mew's own account from the few digits a bank shows. */
object AccountMatcher {
    fun match(accounts: List<AccountEntity>, bank: Bank?, hint: String?): AccountEntity? {
        val live = accounts.filter { !it.archived }
        if (hint != null) {
            // Slips mask different positions (xxx-x-x1234-x), so compare the longest visible run of digits.
            val run = Regex("\\d{3,}").findAll(hint.replace("-", "")).map { it.value }.maxByOrNull { it.length } ?: return null
            val hits = live.filter { a ->
                val own = a.last4?.filter(Char::isDigit).orEmpty()
                own.length >= 3 && (own.endsWith(run.takeLast(own.length)) || run.endsWith(own) || run.contains(own) || own.contains(run)) &&
                    (bank == null || a.bank == null || a.bank == bank.name)
            }
            return hits.singleOrNull()
        }
        // No digits: only safe when there is exactly one account at that bank.
        return if (bank == null) null else live.filter { it.bank == bank.name && it.type.isLiability.not() }.singleOrNull()
    }
}

data class DirectionResult(val type: TxType?, val accountId: Long?, val destinationId: Long?)

/** A slip only says who paid whom. Direction is known only once one side is recognised as Mew's own account. */
object SlipDirection {
    fun resolve(accounts: List<AccountEntity>, fromBank: Bank?, fromAcc: String?, toBank: Bank?, toAcc: String?): DirectionResult {
        val from = fromAcc?.let { AccountMatcher.match(accounts, fromBank, it) }
        val to = toAcc?.let { AccountMatcher.match(accounts, toBank, it) }
        return when {
            from != null && to != null && from.id != to.id -> DirectionResult(TxType.TRANSFER, from.id, to.id)
            from != null && to == null -> DirectionResult(TxType.EXPENSE, from.id, null)
            to != null && from == null -> DirectionResult(TxType.INCOME, to.id, null)
            else -> DirectionResult(null, null, null)
        }
    }
}

sealed interface DuplicateResult {
    data object Distinct : DuplicateResult
    /** Safe to merge: same evidence, or same reference plus matching key facts. */
    data class Same(val existing: TransactionEntity) : DuplicateResult
    /** Looks alike but only Mew can tell. */
    data class Possible(val existing: TransactionEntity) : DuplicateResult
}

object DuplicateDetector {
    private const val MINUTE = 60_000L
    const val SEARCH_WINDOW = 3 * 24 * 60 * MINUTE

    fun check(new: TransactionEntity, identifier: String?, existing: List<TransactionEntity>, sources: List<TransactionSourceEntity>): DuplicateResult {
        val byTx = sources.groupBy { it.transactionId }
        if (identifier != null) {
            val hit = sources.firstOrNull { it.identifier == identifier }?.let { s -> existing.firstOrNull { it.id == s.transactionId } }
            if (hit != null) return DuplicateResult.Same(hit)
        }
        val near = existing.filter { it.id != new.id && it.amountSatang == new.amountSatang && abs(it.transactionTime - new.transactionTime) <= SEARCH_WINDOW && compatible(it, new) }

        fun refs(t: TransactionEntity) = (listOfNotNull(t.referenceId) + byTx[t.id].orEmpty().mapNotNull { it.referenceId }).map(::norm).toSet()
        val ref = new.referenceId?.let(::norm)
        if (ref != null) near.firstOrNull { ref in refs(it) }?.let { return DuplicateResult.Same(it) }

        val possible = near.filter { old ->
            val seenBy = (byTx[old.id].orEmpty().map { it.source } + old.source).toSet()
            // The same channel already produced its own record for each payment, and two different
            // references from one channel are two payments: equal transfers in one day stay separate.
            if (new.source in seenBy && new.source != TxSource.MANUAL) {
                val sameChannelNoProof = new.source == TxSource.BANK_NOTIFICATION && ref == null && refs(old).isEmpty()
                return@filter sameChannelNoProof && abs(old.transactionTime - new.transactionTime) <= MINUTE
            }
            if (new.source == TxSource.MANUAL && old.source == TxSource.MANUAL) return@filter false
            val window = if (TxSource.MANUAL in setOf(new.source, old.source) || TxSource.RECURRING in setOf(new.source, old.source)) 12 * 60 * MINUTE
            else if (new.source == TxSource.STATEMENT || old.source == TxSource.STATEMENT) 24 * 60 * MINUTE else 10 * MINUTE
            abs(old.transactionTime - new.transactionTime) <= window
        }
        return possible.minByOrNull { abs(it.transactionTime - new.transactionTime) }?.let { DuplicateResult.Possible(it) } ?: DuplicateResult.Distinct
    }

    private fun norm(s: String) = s.uppercase().filter { it.isLetterOrDigit() }

    private fun compatible(a: TransactionEntity, b: TransactionEntity): Boolean {
        if (a.type != null && b.type != null && a.type != b.type) {
            // A transfer already recorded covers both the "money out" and the "money in" alert.
            val transfer = if (a.type == TxType.TRANSFER) a else if (b.type == TxType.TRANSFER) b else return false
            val single = if (transfer === a) b else a
            val side = if (single.type == TxType.EXPENSE) transfer.accountId else transfer.destinationAccountId
            return single.accountId == null || side == single.accountId
        }
        return a.accountId == null || b.accountId == null || a.accountId == b.accountId
    }

    /** Keeps what the older record knows and only fills in its blanks. */
    fun merge(old: TransactionEntity, new: TransactionEntity, now: Long): TransactionEntity = old.copy(
        type = old.type ?: new.type,
        accountId = old.accountId ?: new.accountId.takeIf { it != old.destinationAccountId },
        categoryId = old.categoryId ?: new.categoryId.takeIf { old.type == null || old.type == new.type },
        merchantName = old.merchantName ?: new.merchantName, senderName = old.senderName ?: new.senderName,
        receiverName = old.receiverName ?: new.receiverName, description = old.description ?: new.description,
        referenceId = old.referenceId ?: new.referenceId, bank = old.bank ?: new.bank, accountHint = old.accountHint ?: new.accountHint,
        imageFile = old.imageFile ?: new.imageFile, confidenceScore = maxOf(old.confidenceScore, new.confidenceScore), updatedAt = now,
    )
}

/** Suggests that one "out" and one "in" are really Mew moving her own money. Always needs confirmation. */
object TransferMatcher {
    data class Pair(val out: TransactionEntity, val into: TransactionEntity)

    fun find(txs: List<TransactionEntity>, windowMillis: Long = 10 * 60_000L): List<Pair> {
        val usable = txs.filter { it.status == TxStatus.CONFIRMED && it.accountId != null && it.source != TxSource.RECURRING }
        val ins = usable.filter { it.type == TxType.INCOME }.groupBy { it.amountSatang }
        val used = HashSet<Long>()
        return usable.filter { it.type == TxType.EXPENSE }.sortedBy { it.transactionTime }.mapNotNull { out ->
            ins[out.amountSatang].orEmpty()
                .filter { it.id !in used && it.accountId != out.accountId && abs(it.transactionTime - out.transactionTime) <= windowMillis }
                .minByOrNull { abs(it.transactionTime - out.transactionTime) }
                ?.let { used += it.id; Pair(out, it) }
        }
    }
}
