package com.mewwallet.app.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.mewwallet.app.domain.model.AccountType
import com.mewwallet.app.domain.model.EventOutcome
import com.mewwallet.app.domain.model.Frequency
import com.mewwallet.app.domain.model.TxSource
import com.mewwallet.app.domain.model.TxStatus
import com.mewwallet.app.domain.model.TxType

/** [openingSatang] is negative for credit card debt. [last4] is the visible tail of the account number. */
@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: AccountType,
    val bank: String? = null,
    val last4: String? = null,
    val openingSatang: Long = 0,
    val color: Int = 0,
    val icon: String = "wallet",
    val archived: Boolean = false,
    val createdAt: Long = 0,
)

@Entity(tableName = "categories", indices = [Index(value = ["code"], unique = true)])
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Stable key for built-in categories, null for the ones Mew creates. */
    val code: String? = null,
    val name: String,
    val nameEn: String,
    val type: TxType,
    val icon: String,
    val color: Int,
    val sortOrder: Int = 0,
    val hidden: Boolean = false,
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["destinationAccountId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [
        Index("transactionTime"), Index("accountId"), Index("destinationAccountId"), Index("categoryId"),
        Index("status"), Index("referenceId"), Index(value = ["amountSatang", "transactionTime"]),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Null while the direction is still unknown; such rows can never be CONFIRMED. */
    val type: TxType?,
    val amountSatang: Long,
    val currency: String = "THB",
    val accountId: Long? = null,
    val destinationAccountId: Long? = null,
    val categoryId: Long? = null,
    val merchantName: String? = null,
    val senderName: String? = null,
    val receiverName: String? = null,
    val description: String? = null,
    val transactionTime: Long,
    val referenceId: String? = null,
    val source: TxSource = TxSource.MANUAL,
    val confidenceScore: Int = 100,
    val status: TxStatus = TxStatus.CONFIRMED,
    val duplicateOfId: Long? = null,
    val bank: String? = null,
    val accountHint: String? = null,
    /** File name inside the encrypted image vault. Only set when Mew chose to keep the picture. */
    val imageFile: String? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

/** One row per place a transaction was seen, so merged records keep their full history. */
@Entity(
    tableName = "transaction_sources",
    foreignKeys = [ForeignKey(entity = TransactionEntity::class, parentColumns = ["id"], childColumns = ["transactionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("transactionId"), Index("identifier")],
)
data class TransactionSourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionId: Long,
    val source: TxSource,
    /** Image SHA-256, notification hash or statement row hash. */
    val identifier: String? = null,
    val referenceId: String? = null,
    val seenAt: Long,
)

/** categoryId null = overall monthly budget. [thresholds] is e.g. "50,80,100". */
@Entity(
    tableName = "budgets",
    foreignKeys = [ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["categoryId"], unique = true)],
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val categoryId: Long? = null,
    val limitSatang: Long,
    val thresholds: String = "50,80,100",
)

@Entity(tableName = "savings_goals")
data class SavingsGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val targetSatang: Long,
    val startDay: Long,
    val targetDay: Long? = null,
    val color: Int,
    val icon: String,
    val imageFile: String? = null,
)

/** Money set aside inside existing accounts. Negative = taken back out. Never touches balances. */
@Entity(
    tableName = "savings_contributions",
    foreignKeys = [ForeignKey(entity = SavingsGoalEntity::class, parentColumns = ["id"], childColumns = ["goalId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("goalId")],
)
data class SavingsContributionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goalId: Long,
    val amountSatang: Long,
    val createdAt: Long,
)

@Entity(
    tableName = "recurring_expenses",
    foreignKeys = [
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("accountId"), Index("categoryId")],
)
data class RecurringExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val amountSatang: Long,
    /** Epoch day of the first due date; keeps "the 31st" stable across short months. */
    val anchorDay: Long,
    val nextDueDay: Long,
    val frequency: Frequency,
    val accountId: Long? = null,
    val categoryId: Long? = null,
    val remindDaysBefore: Int = 2,
    val lastPaidDay: Long? = null,
    val lastTransactionId: Long? = null,
    val active: Boolean = true,
)

/** What the listener saw. Raw notification text is not stored unless sample mode is on, and then only masked. */
@Entity(tableName = "notification_events", indices = [Index(value = ["contentHash"], unique = true), Index("postedAt")])
data class NotificationEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val bank: String,
    val contentHash: String,
    val postedAt: Long,
    val outcome: EventOutcome,
    val transactionId: Long? = null,
    val maskedSample: String? = null,
)

/** Remembers which category Mew picked for a merchant. */
@Entity(
    tableName = "merchant_rules",
    foreignKeys = [ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["pattern", "type"], unique = true), Index("categoryId")],
)
data class MerchantRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pattern: String,
    val type: TxType,
    val categoryId: Long,
    val updatedAt: Long,
)

/** Settings that travel with a backup. Device-only settings live in DataStore. */
@Entity(tableName = "app_settings")
data class AppSettingEntity(@PrimaryKey val key: String, val value: String)
