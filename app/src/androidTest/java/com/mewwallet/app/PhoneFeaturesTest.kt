package com.mewwallet.app

import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mewwallet.app.domain.model.Bank
import com.mewwallet.app.domain.model.TxStatus
import com.mewwallet.app.domain.model.TxType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** The parts that need a real Android system. The slip and the alerts are invented. */
@RunWith(AndroidJUnit4::class)
class PhoneFeaturesTest {
    private val i = InstrumentationRegistry.getInstrumentation()
    private val g get() = i.targetContext.graph!!
    private fun shell(c: String) = ParcelFileDescriptor.AutoCloseInputStream(i.uiAutomation.executeShellCommand(c)).use { String(it.readBytes()) }

    @Test fun readsSlipTextAndQrOnTheDevice() = runBlocking {
        val d = g.slipReader.read(i.context.assets.open("slip-invented.png").readBytes(), useOcr = true, camera = false).data
        assertEquals(125050L, d.amountSatang); assertEquals(LocalDate.of(2026, 12, 24), d.date); assertEquals(Bank.KBANK, d.fromBank); assertEquals(Bank.SCB, d.toBank)
        assertNotNull("QR", d.qr); assertEquals("ค่าข้าว", d.memo); assertEquals("016358184502ABC01234", d.referenceId)
    }

    @Test fun findsBankFromHeadingWithoutQr() = runBlocking {
        val d = g.slipReader.read(i.context.assets.open("slip-heading.png").readBytes(), useOcr = true, camera = false).data
        assertEquals(Bank.SCB, d.issuer); assertEquals(LocalDate.of(2026, 12, 24), d.date); assertEquals(200000L, d.amountSatang); assertNull(d.qr)
    }

    @Test fun readsAllowedNotificationsAndSkipsOtp() = runBlocking {
        assumeTrue("posting from the shell needs Android 10", Build.VERSION.SDK_INT >= 29)
        g.prefs.update { it.copy(readNotifications = true, bankApps = mapOf("com.android.shell" to Bank.KBANK)) }
        shell("cmd notification allow_listener com.mewwallet.app/com.mewwallet.app.service.notification.BankNotificationListener"); delay(3_000)
        shell("cmd notification post otp OTP_123456_จำนวน_777.00_บาท")
        shell("cmd notification post pay เงินเข้าจำนวน1,500.25บาท")
        var t = g.repository.fresh.first().transactions
        repeat(30) { if (t.isEmpty()) { delay(500); t = g.repository.fresh.first().transactions } }
        delay(1_500); t = g.repository.fresh.first().transactions
        g.prefs.update { it.copy(readNotifications = false, bankApps = emptyMap()) }
        assertEquals(listOf(150025L), t.map { it.amountSatang }); assertEquals(TxType.INCOME, t[0].type); assertEquals(TxStatus.PENDING_REVIEW, t[0].status)
        g.repository.delete(t[0].id)
    }
}
