package com.mewwallet.app

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mewwallet.app.backup.BackupCodec
import com.mewwallet.app.backup.BackupManager
import com.mewwallet.app.backup.FileProblem
import com.mewwallet.app.data.database.MewDatabase
import com.mewwallet.app.data.entity.AccountEntity
import com.mewwallet.app.data.entity.RecurringExpenseEntity
import com.mewwallet.app.data.entity.TransactionEntity
import com.mewwallet.app.data.repository.SaveResult
import com.mewwallet.app.data.repository.WalletRepository
import com.mewwallet.app.domain.model.*
import com.mewwallet.app.domain.usecase.Ledger
import com.mewwallet.app.service.parser.KPlusParser
import com.mewwallet.app.service.parser.RawNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Real Room + SQLite on a device or emulator. All data is invented. */
@RunWith(AndroidJUnit4::class)
class WalletRepositoryTest {
    private lateinit var db: MewDatabase
    private lateinit var repo: WalletRepository
    private val now = 1_800_000_000_000L

    @Before fun open() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, MewDatabase::class.java).build()
        repo = WalletRepository(db, CoroutineScope(Dispatchers.Default)) { now }
        repo.prepare()
        repo.saveAccount(AccountEntity(name = "A", type = AccountType.BANK, bank = "KBANK", last4 = "1234", openingSatang = 1_000_00))
        repo.saveAccount(AccountEntity(name = "B", type = AccountType.BANK, bank = "SCB", last4 = "5678"))
    }
    @After fun close() = db.close()

    private fun tx(type: TxType, baht: Long, acc: Long = 1, dest: Long? = null) = TransactionEntity(type = type, amountSatang = baht * 100, accountId = acc, destinationAccountId = dest, transactionTime = now)
    private suspend fun balance(id: Long) = repo.fresh.first().balances[id]

    @Test fun addEditDelete() = runBlocking {
        val id = repo.saveReviewed(tx(TxType.EXPENSE, 100), learn = false); assertEquals(900_00L, balance(1))
        repo.saveReviewed(repo.transaction(id)!!.copy(amountSatang = 50_00), learn = false); assertEquals(950_00L, balance(1))
        repo.delete(id); assertEquals(1_000_00L, balance(1))
    }

    @Test fun transferWithFee() = runBlocking {
        repo.saveReviewed(tx(TxType.TRANSFER, 200, 1, 2), learn = false, feeSatang = 10_00)
        assertEquals(790_00L, balance(1)); assertEquals(200_00L, balance(2))
        assertEquals(10_00L, Ledger.totals(repo.fresh.first().transactions, Long.MIN_VALUE..Long.MAX_VALUE).expense)
    }

    private suspend fun notify(text: String, hash: String, auto: Boolean) = KPlusParser().parse(RawNotification("x", "", text, postedAt = now))!!.let { repo.ingestNotification(it, "x", Bank.KBANK, hash, now, auto, null) }

    @Test fun notificationWaitsUnlessAutoSaveIsOn() = runBlocking {
        assertTrue(notify("โอนเงินออก 350.00 บาท จากบัญชี xxx1234", "h1", false) is SaveResult.NeedsCheck); assertEquals(1_000_00L, balance(1))
        assertTrue(notify("เงินเข้าบัญชี xxx1234 จำนวน 1,500.00 บาท", "h2", true) is SaveResult.Saved); assertEquals(2_500_00L, balance(1))
        assertNull("same notification twice", notify("เงินเข้าบัญชี xxx1234 จำนวน 1,500.00 บาท", "h2", true)); assertEquals(2_500_00L, balance(1))
    }

    @Test fun slipAfterNotificationIsHeldThenMerged() = runBlocking {
        notify("โอนเงินออก 500.00 บาท จากบัญชี xxx1234", "h1", true)
        val r = repo.ingest(tx(TxType.EXPENSE, 500).copy(source = TxSource.SLIP, receiverName = "ร้านทดสอบ"), "img", true) as SaveResult.NeedsCheck
        assertEquals(500_00L, balance(1)); repo.mergeDuplicate(r.id)
        val all = repo.fresh.first().transactions; assertEquals(1, all.size); assertEquals("ร้านทดสอบ", all[0].receiverName); assertEquals(2, repo.sources(all[0].id).first().size)
    }

    @Test fun billPaidByBankAddsNothing() = runBlocking {
        val id = repo.saveReviewed(tx(TxType.EXPENSE, 599), learn = false); val today = LocalDate.of(2027, 1, 15)
        repo.saveRecurring(RecurringExpenseEntity(name = "เน็ต", amountSatang = 599_00, anchorDay = today.toEpochDay(), nextDueDay = today.toEpochDay(), frequency = Frequency.MONTHLY, accountId = 1))
        repo.payBill(repo.fresh.first().recurring[0], repo.transaction(id), today)
        val w = repo.fresh.first(); assertEquals(1, w.transactions.size); assertEquals(LocalDate.of(2027, 2, 15).toEpochDay(), w.recurring[0].nextDueDay)
    }

    @Test fun backupRoundTripAndDamagedFileKeepsData() = runBlocking {
        val m = BackupManager(db); val pw = "mew-password"; repo.saveReviewed(tx(TxType.EXPENSE, 100), learn = false)
        val file = m.create(pw.toCharArray()); repo.saveReviewed(tx(TxType.EXPENSE, 200), learn = false); assertEquals(700_00L, balance(1))
        val broken = file.copyOf().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() }
        try { m.restore(broken, pw.toCharArray()); fail() } catch (_: FileProblem) { }
        assertEquals(700_00L, balance(1)); m.restore(file, pw.toCharArray()); assertEquals(900_00L, balance(1))
    }

    @Test fun dailySavingDrawsOnceSavesOnceAndLeavesBalancesAlone() = runBlocking {
        val day = 21_000L
        repo.createDailyGoal(com.mewwallet.app.data.entity.SavingsGoalEntity(name = "g", targetSatang = 15_000_00, startDay = day, targetDay = day + 364, color = 0, icon = "piggy"), day)
        val id = repo.fresh.first().goals[0].id; val a = repo.drawDaily(id, day)
        assertTrue(a in 20_00L..62_00L); repeat(5) { assertEquals(a, repo.drawDaily(id, day)) }
        assertTrue(repo.saveDaily(id, a, day)); assertFalse(repo.saveDaily(id, a, day))
        val w = repo.fresh.first(); assertEquals(a, w.goalStates[0].saved); assertTrue(w.daily(w.goalStates[0], day)!!.savedToday); assertNull(w.daily(w.goalStates[0], day + 1)!!.draw); assertEquals(1_000_00L, balance(1))
    }

    @Test fun incompleteBackupRollsBack() = runBlocking {
        val m = BackupManager(db); val pw = "mew-password".toCharArray(); repo.saveReviewed(tx(TxType.EXPENSE, 100), learn = false)
        val p = BackupCodec.decrypt(m.create(pw), pw); val bad = p.copy(tables = p.tables.map { if (it.name == "accounts") it.copy(rows = emptyList()) else it })
        try { m.restore(BackupCodec.encrypt(bad, pw), pw); fail() } catch (_: FileProblem) { }
        assertEquals(900_00L, balance(1))
    }
}

/** Opens the encrypted database the way the app does, closes it and opens it again. */
@RunWith(AndroidJUnit4::class)
class EncryptedDatabaseTest {
    private val c: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun survivesReopenAndIsNotPlainSqlite() = runBlocking {
        val name = "enc-test.db"; c.deleteDatabase(name); System.loadLibrary("sqlcipher"); val key = "0123456789abcdef".toByteArray()
        fun open() = Room.databaseBuilder(c, MewDatabase::class.java, name).openHelperFactory(net.zetetic.database.sqlcipher.SupportOpenHelperFactory(key.copyOf())).addMigrations(*MewDatabase.MIGRATIONS).build()
        open().run { book().putSetting(com.mewwallet.app.data.entity.AppSettingEntity("k", "v")); close() }
        val head = c.getDatabasePath(name).inputStream().use { i -> ByteArray(15).also { i.read(it) } }; assertNotEquals("SQLite format 3", String(head))
        open().run { assertEquals("v", book().setting("k")); close() }; c.deleteDatabase(name); Unit
    }
}
