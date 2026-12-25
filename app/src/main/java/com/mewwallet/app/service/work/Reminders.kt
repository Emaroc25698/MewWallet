package com.mewwallet.app.service.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mewwallet.app.MainActivity
import com.mewwallet.app.R
import com.mewwallet.app.data.repository.PrefsStore
import com.mewwallet.app.data.repository.Wallet
import com.mewwallet.app.data.repository.WalletRepository
import com.mewwallet.app.domain.model.BANGKOK
import com.mewwallet.app.domain.model.Money
import com.mewwallet.app.graph
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

class Notifier(private val context: Context, private val repo: WalletRepository, private val prefs: PrefsStore) {

    /** Runs after money changes: budget thresholds and the "please review" nudge. Each alert is sent once. */
    suspend fun afterChange() {
        val p = prefs.flow.first()
        val w = repo.fresh.first()
        val month = YearMonth.now(BANGKOK)
        if (p.budgetAlerts) for (b in w.budgetStates(month)) {
            val hit = b.reached ?: continue
            val key = "alert_${b.budget.id}_${month}_${b.budget.limitSatang}"
            if ((w.settings[key]?.toIntOrNull() ?: 0) >= hit) continue
            repo.putSetting(key, hit.toString())
            val c = w.category(b.budget.categoryId)
            val name = if (p.english) c?.nameEn ?: "monthly" else c?.name ?: "รวมเดือนนี้"
            val body = if (p.privateNotifications) null else "${Money.formatBaht(b.spent)} / ${Money.formatBaht(b.budget.limitSatang)}"
            val title = if (p.english) "The $name budget has reached ${b.percent}% ♡" else if (b.percent >= 100) "งบ${name}เต็มแล้วนะ${w.nickname} ไม่เป็นไรนะ ♡" else "งบ${name}ใช้ไป ${b.percent}% แล้วนะ${w.nickname} ♡"
            show(1000 + b.budget.id.toInt(), CHANNEL_BUDGET, title, body, "budgets")
        }
        if (w.waiting.isNotEmpty()) show(2, CHANNEL_REVIEW, if (p.english) "${w.waiting.size} item(s) waiting for a quick look" else "มี ${w.waiting.size} รายการรอ${w.nickname}ตรวจนะ", null, "review")
        else NotificationManagerCompat.from(context).cancel(2)
    }

    suspend fun bills(today: LocalDate) {
        val p = prefs.flow.first(); if (!p.reminders) return
        for (r in repo.billsDue(today)) {
            val key = "bill_${r.id}_${r.nextDueDay}"; val days = r.nextDueDay - today.toEpochDay()
            val stage = when { days < 0 -> "late"; days == 0L -> "today"; else -> "soon" }
            if (repo.setting(key) == stage) continue
            repo.putSetting(key, stage)
            val title = if (p.english) when (stage) { "late" -> "${r.name}: did you already pay this one?"; "today" -> "${r.name} is due today ♡"; else -> "${r.name} is due in $days day(s)" }
            else when (stage) { "late" -> "${r.name} จ่ายไปหรือยังนะ"; "today" -> "วันนี้ครบกำหนด ${r.name} นะ ♡"; else -> "อีก $days วันครบกำหนด ${r.name} นะ" }
            show(3000 + r.id.toInt(), CHANNEL_BILL, title, if (p.privateNotifications) null else Money.formatBaht(r.amountSatang), "recurring")
        }
    }

    suspend fun dailySaving(today: LocalDate) {
        val w = repo.fresh.first(); if (w.settings[Wallet.SAVING_HOUR] == "off") return
        val open = w.goalStates.filter { !it.done }.mapNotNull { w.daily(it, today.toEpochDay()) }.filter { !it.savedToday }
        if (open.isEmpty()) return
        val en = prefs.flow.first().english
        show(4, CHANNEL_SAVING, if (en) "Time to feed the piggy bank ♡" else "วันนี้หยอดกระปุกกันไหม${w.nickname} ♡", if (en) "See what Mew Cat draws today" else "มาดูกันว่าน้องเหมียวสุ่มได้เท่าไหร่", "goals")
    }

    private fun show(id: Int, channel: String, title: String, body: String?, route: String) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, route).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val n = NotificationCompat.Builder(context, channel).setSmallIcon(R.drawable.ic_stat_mew).setColor(0xFF92536D.toInt()).setContentTitle(title).setContentText(body)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setAutoCancel(true).setOnlyAlertOnce(true)
            .setContentIntent(PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).build()
        try { NotificationManagerCompat.from(context).notify(id, n) } catch (_: SecurityException) { }
    }

    companion object {
        const val CHANNEL_BUDGET = "budget"; const val CHANNEL_BILL = "bill"; const val CHANNEL_REVIEW = "review"; const val CHANNEL_SAVING = "saving"
        fun createChannels(c: Context) {
            val m = c.getSystemService(NotificationManager::class.java)
            for ((id, name) in listOf(CHANNEL_BUDGET to R.string.channel_budget, CHANNEL_BILL to R.string.channel_bill, CHANNEL_REVIEW to R.string.channel_review, CHANNEL_SAVING to R.string.channel_saving))
                m.createNotificationChannel(NotificationChannel(id, c.getString(name), if (id == CHANNEL_REVIEW) NotificationManager.IMPORTANCE_LOW else NotificationManager.IMPORTANCE_DEFAULT))
        }
    }
}

/** Once a day around 9:00. Android may shift it to save battery, which is fine for a bill reminder. */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val g = applicationContext.graph ?: return Result.failure()
        return try { g.notifier.bills(LocalDate.now(BANGKOK)); g.notifier.afterChange(); Result.success() }
        catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { Result.retry() }
    }

    companion object {
        fun schedule(c: Context) {
            val now = LocalDateTime.now(BANGKOK); var at = now.toLocalDate().atTime(9, 0); if (!at.isAfter(now)) at = at.plusDays(1)
            val work = PeriodicWorkRequestBuilder<ReminderWorker>(24, TimeUnit.HOURS).setInitialDelay(ChronoUnit.MINUTES.between(now, at), TimeUnit.MINUTES).build()
            WorkManager.getInstance(c).enqueueUniquePeriodicWork("mew_daily", ExistingPeriodicWorkPolicy.KEEP, work)
        }
    }
}

/** Once a day at the hour Mew chose (20:00 to begin with). */
class SavingWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val g = applicationContext.graph ?: return Result.failure()
        return try { g.notifier.dailySaving(LocalDate.now(BANGKOK)); Result.success() }
        catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { Result.retry() }
    }

    companion object {
        const val DEFAULT_HOUR = 20
        fun schedule(c: Context, hour: Int = DEFAULT_HOUR, replace: Boolean = false) {
            val now = LocalDateTime.now(BANGKOK); var at = now.toLocalDate().atTime(hour, 0); if (!at.isAfter(now)) at = at.plusDays(1)
            val work = PeriodicWorkRequestBuilder<SavingWorker>(24, TimeUnit.HOURS).setInitialDelay(ChronoUnit.MINUTES.between(now, at), TimeUnit.MINUTES).build()
            WorkManager.getInstance(c).enqueueUniquePeriodicWork("mew_saving", if (replace) ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE else ExistingPeriodicWorkPolicy.KEEP, work)
        }
    }
}
