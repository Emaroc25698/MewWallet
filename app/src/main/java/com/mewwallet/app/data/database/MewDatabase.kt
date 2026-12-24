package com.mewwallet.app.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import com.mewwallet.app.data.dao.*
import com.mewwallet.app.data.entity.*
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        TransactionEntity::class, AccountEntity::class, CategoryEntity::class, BudgetEntity::class, SavingsGoalEntity::class,
        SavingsContributionEntity::class, RecurringExpenseEntity::class, NotificationEventEntity::class, MerchantRuleEntity::class,
        TransactionSourceEntity::class, AppSettingEntity::class,
    ],
    version = MewDatabase.VERSION,
    exportSchema = true,
)
abstract class MewDatabase : RoomDatabase() {
    abstract fun transactions(): TransactionDao
    abstract fun book(): BookDao
    abstract fun plan(): PlanDao
    abstract fun events(): NotificationEventDao

    companion object {
        const val VERSION = 1
        const val NAME = "mewwallet.db"

        /**
         * Add a Migration here for every version bump. fallbackToDestructiveMigration is never used: a missing
         * migration must crash in testing rather than erase Mew's data.
         */
        val MIGRATIONS: Array<Migration> = emptyArray()

        /** Parents before children, so restores satisfy foreign keys. */
        val TABLES = listOf(
            "accounts", "categories", "transactions", "transaction_sources", "budgets", "savings_goals", "savings_contributions",
            "recurring_expenses", "notification_events", "merchant_rules", "app_settings",
        )

        fun open(context: Context, passphrase: ByteArray): MewDatabase {
            System.loadLibrary("sqlcipher")
            return Room.databaseBuilder(context, MewDatabase::class.java, NAME)
                .openHelperFactory(SupportOpenHelperFactory(passphrase))
                .addMigrations(*MIGRATIONS)
                .build()
        }
    }
}
