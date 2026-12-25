package com.mewwallet.app.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.mewwallet.app.data.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY transactionTime DESC, id DESC") fun observeAll(): Flow<List<TransactionEntity>>
    @Query("SELECT * FROM transactions WHERE id = :id") suspend fun byId(id: Long): TransactionEntity?
    @Query("SELECT * FROM transactions WHERE amountSatang = :amount AND transactionTime BETWEEN :from AND :to") suspend fun sameAmount(amount: Long, from: Long, to: Long): List<TransactionEntity>
    @Query("SELECT t.* FROM transactions t JOIN transaction_sources s ON s.transactionId = t.id WHERE s.identifier = :identifier LIMIT 1") suspend fun byIdentifier(identifier: String): TransactionEntity?
    @Insert suspend fun insert(t: TransactionEntity): Long
    @Update suspend fun update(t: TransactionEntity)
    @Query("DELETE FROM transactions WHERE id = :id") suspend fun delete(id: Long)
    @Query("UPDATE transactions SET duplicateOfId = NULL, status = 'PENDING_REVIEW' WHERE duplicateOfId = :id") suspend fun releaseDuplicatesOf(id: Long)
    @Query("SELECT COUNT(*) FROM transactions WHERE accountId = :accountId OR destinationAccountId = :accountId") suspend fun countForAccount(accountId: Long): Int
    @Query("SELECT * FROM transaction_sources WHERE transactionId IN (:ids)") suspend fun sourcesFor(ids: List<Long>): List<TransactionSourceEntity>
    @Query("SELECT * FROM transaction_sources WHERE transactionId = :id ORDER BY seenAt") fun observeSources(id: Long): Flow<List<TransactionSourceEntity>>
    @Insert suspend fun insertSource(s: TransactionSourceEntity)
    @Query("UPDATE transaction_sources SET transactionId = :to WHERE transactionId = :from") suspend fun moveSources(from: Long, to: Long)
    @Query("SELECT imageFile FROM transactions WHERE imageFile IS NOT NULL") suspend fun imageFiles(): List<String>
}

@Dao
interface BookDao {
    @Query("SELECT * FROM accounts ORDER BY archived, id") fun observeAccounts(): Flow<List<AccountEntity>>
    @Query("SELECT * FROM accounts") suspend fun accounts(): List<AccountEntity>
    @Upsert suspend fun upsertAccount(a: AccountEntity)
    @Delete suspend fun deleteAccount(a: AccountEntity)
    @Query("SELECT * FROM categories ORDER BY sortOrder, id") fun observeCategories(): Flow<List<CategoryEntity>>
    @Query("SELECT * FROM categories") suspend fun categories(): List<CategoryEntity>
    @Insert suspend fun insertCategory(c: CategoryEntity): Long
    @Upsert suspend fun upsertCategory(c: CategoryEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun seedCategories(c: List<CategoryEntity>)
    @Delete suspend fun deleteCategory(c: CategoryEntity)
    @Query("SELECT * FROM merchant_rules") suspend fun rules(): List<MerchantRuleEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveRule(r: MerchantRuleEntity)
    @Query("SELECT * FROM app_settings") fun observeSettings(): Flow<List<AppSettingEntity>>
    @Query("SELECT value FROM app_settings WHERE `key` = :key") suspend fun setting(key: String): String?
    @Upsert suspend fun putSetting(s: AppSettingEntity)
}

@Dao
interface PlanDao {
    @Query("SELECT * FROM budgets") fun observeBudgets(): Flow<List<BudgetEntity>>
    @Query("SELECT * FROM budgets") suspend fun budgets(): List<BudgetEntity>
    @Upsert suspend fun upsertBudget(b: BudgetEntity)
    @Delete suspend fun deleteBudget(b: BudgetEntity)
    @Query("SELECT * FROM savings_goals ORDER BY id") fun observeGoals(): Flow<List<SavingsGoalEntity>>
    @Query("SELECT imageFile FROM savings_goals WHERE imageFile IS NOT NULL") suspend fun goalImages(): List<String>
    @Insert suspend fun insertGoal(g: SavingsGoalEntity): Long
    @Upsert suspend fun upsertGoal(g: SavingsGoalEntity)
    @Delete suspend fun deleteGoal(g: SavingsGoalEntity)
    @Query("SELECT * FROM savings_contributions ORDER BY createdAt DESC") fun observeContributions(): Flow<List<SavingsContributionEntity>>
    @Insert suspend fun insertContribution(c: SavingsContributionEntity)
    @Query("SELECT * FROM recurring_expenses ORDER BY nextDueDay") fun observeRecurring(): Flow<List<RecurringExpenseEntity>>
    @Query("SELECT * FROM recurring_expenses") suspend fun recurring(): List<RecurringExpenseEntity>
    @Upsert suspend fun upsertRecurring(r: RecurringExpenseEntity)
    @Delete suspend fun deleteRecurring(r: RecurringExpenseEntity)
}

@Dao
interface NotificationEventDao {
    @Query("SELECT * FROM notification_events ORDER BY postedAt DESC LIMIT 200") fun observeRecent(): Flow<List<NotificationEventEntity>>
    /** Returns -1 when this exact notification was already handled. */
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(e: NotificationEventEntity): Long
    @Query("UPDATE notification_events SET outcome = :outcome, transactionId = :transactionId WHERE id = :id") suspend fun finish(id: Long, outcome: com.mewwallet.app.domain.model.EventOutcome, transactionId: Long?)
    @Query("DELETE FROM notification_events WHERE postedAt < :before") suspend fun prune(before: Long)
    @Query("UPDATE notification_events SET maskedSample = NULL") suspend fun clearSamples()
}
